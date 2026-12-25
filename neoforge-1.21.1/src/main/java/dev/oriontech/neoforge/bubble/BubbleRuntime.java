package dev.oriontech.neoforge.bubble;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.oriontech.neoforge.registry.ModBubbles;
import net.minecraft.commands.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import java.util.*;

public final class BubbleRuntime {
    public static final ResourceKey<Level> DIMENSION=ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("orionstech:void_bubbles"));
    private static final String STATE="orionstech_void_state",ACTIVE="Active",FRAMES="Frames";
    private BubbleRuntime(){}
    private static CompoundTag state(Entity entity) {
        CompoundTag data=entity.getPersistentData();
        if(!data.contains(STATE,Tag.TAG_COMPOUND))data.put(STATE,new CompoundTag());
        return data.getCompound(STATE);
    }
    private static UUID active(Entity entity) {CompoundTag t=state(entity);return t.hasUUID(ACTIVE)?t.getUUID(ACTIVE):null;}
    private static BubbleSavedData.Entry entry(Entity entity) {
        if(!(entity.level() instanceof ServerLevel level)||!level.dimension().equals(DIMENSION))return null;
        UUID id=active(entity);return id==null?null:BubbleSavedData.get(level).get(id);
    }
    public static AABB bounds(BubbleSavedData.Entry entry) {
        int h=entry.size/2;return new AABB(entry.x-h,-h,entry.z-h,entry.x+h+1,h+1,entry.z+h+1);
    }
    private static boolean contains(AABB region,AABB box) {
        return box.minX>=region.minX&&box.maxX<=region.maxX&&box.minY>=region.minY&&box.maxY<=region.maxY&&box.minZ>=region.minZ&&box.maxZ<=region.maxZ;
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var level=event.getLevel();var player=event.getEntity();var pos=event.getPos();
        if(level.isClientSide) {
            if((level.getBlockState(pos).is(ModBubbles.BUBBLE.get())||level.getBlockState(pos).is(ModBubbles.RETURN.get()))
                    &&dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
                event.setCanceled(true);event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            }
            return;
        }
        if(level.dimension().equals(DIMENSION)) {
            var own=entry(player);
            if(own==null||!own.ownedBlock(pos)) {event.setCanceled(true);return;}
        }
        if(level.getBlockState(pos).is(ModBubbles.RETURN.get())) {
            if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(TriState.FALSE);return;}
            event.setCanceled(true);event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            if(player instanceof ServerPlayer server)exit(server);return;
        }
        if(player.isSpectator() || !(level.getBlockEntity(pos) instanceof VoidBubbleBlockEntity bubble))return;
        if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(TriState.FALSE);return;}
        event.setCanceled(true);event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if(player instanceof ServerPlayer server)enter(server,bubble);
    }
    public static void enter(ServerPlayer player,VoidBubbleBlockEntity bubble) {
        ServerLevel outside=player.serverLevel();
        if(outside.dimension().equals(DIMENSION)){message(player,"nested");return;}
        ServerLevel inside=outside.getServer().getLevel(DIMENSION);
        if(inside==null){message(player,"dimension_missing");return;}
        BubbleSavedData data=BubbleSavedData.get(outside);
        BubbleSavedData.Entry entry;
        try{entry=data.bind(bubble.id(),outside.dimension().location(),bubble.getBlockPos());
            if(!entry.id.equals(bubble.id()))bubble.bind(entry.id);}
        catch(IllegalArgumentException full){message(player,"limit");return;}
        if(!entry.initialized) {
            for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)inside.setBlock(new BlockPos(entry.x+x,-4,entry.z+z),Blocks.SMOOTH_STONE.defaultBlockState(),3);
            inside.setBlock(new BlockPos(entry.x+2,-3,entry.z),ModBubbles.RETURN.get().defaultBlockState(),3);
            entry.initialized=true;data.setDirty();
        }
        Vec3 destination=safeSpot(inside,entry,new Vec3(entry.x+.5,-3,entry.z+.5),player);
        if(destination==null){message(player,"no_space");return;}
        CompoundTag own=state(player),frame=new CompoundTag();
        frame.putUUID("Bubble",entry.id);
        UUID parent=active(player);if(parent!=null)frame.putUUID("Parent",parent); // 추후 중첩 귀환 스택
        frame.putString("Dimension",outside.dimension().location().toString());
        frame.putDouble("X",player.getX());frame.putDouble("Y",player.getY());frame.putDouble("Z",player.getZ());
        frame.putFloat("Yaw",player.getYRot());frame.putFloat("Pitch",player.getXRot());
        ListTag frames=own.getList(FRAMES,Tag.TAG_COMPOUND);frames.add(frame);own.put(FRAMES,frames);own.putUUID(ACTIVE,entry.id);
        player.stopRiding();player.teleportTo(inside,destination.x,destination.y,destination.z,player.getYRot(),player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;
    }
    public static boolean exit(ServerPlayer player) {
        if(!player.level().dimension().equals(DIMENSION)){message(player,"not_inside");return false;}
        CompoundTag own=state(player);ListTag frames=own.getList(FRAMES,Tag.TAG_COMPOUND);
        CompoundTag frame=frames.isEmpty()?new CompoundTag():frames.getCompound(frames.size()-1);
        var id=ResourceLocation.tryParse(frame.getString("Dimension"));
        ServerLevel outside=id==null?null:player.server.getLevel(ResourceKey.create(Registries.DIMENSION,id));
        if(outside==null||outside.dimension().equals(DIMENSION))outside=player.server.overworld();
        Vec3 requested=frame.contains("X")?new Vec3(frame.getDouble("X"),frame.getDouble("Y"),frame.getDouble("Z")):Vec3.atBottomCenterOf(outside.getSharedSpawnPos());
        Vec3 safe=safeSpot(outside,null,requested,player);
        if(safe==null) {
            outside=player.server.overworld();requested=Vec3.atBottomCenterOf(outside.getSharedSpawnPos());
            safe=safeSpawn(outside,requested,player);
        }
        own.remove(ACTIVE);if(!frames.isEmpty())frames.remove(frames.size()-1);own.put(FRAMES,frames);
        player.stopRiding();player.teleportTo(outside,safe.x,safe.y,safe.z,frame.getFloat("Yaw"),frame.getFloat("Pitch"));
        player.setDeltaMovement(Vec3.ZERO);player.fallDistance=0;return true;
    }
    public static boolean allowsWormholeArrival(ServerLevel target,Entity entity,Vec3 point) {
        if(!target.dimension().equals(DIMENSION))return true;
        var own=BubbleSavedData.get(target).at(point.x,point.z);
        if(own==null||!own.contains(BlockPos.containing(point)))return false;
        AABB box=entity.getBoundingBox().move(point.subtract(entity.position()));
        return contains(bounds(own),box);
    }
    public static void wormholeArrival(ServerPlayer player,ResourceLocation sourceDimension,Vec3 sourcePosition,
                                       float sourceYaw,float sourcePitch,ServerLevel target,Vec3 destination) {
        if(!target.dimension().equals(DIMENSION))return;
        var own=BubbleSavedData.get(target).at(destination.x,destination.z);
        if(own==null||!own.contains(BlockPos.containing(destination)))return;
        CompoundTag data=state(player);ListTag frames=data.getList(FRAMES,Tag.TAG_COMPOUND);
        if(!sourceDimension.equals(DIMENSION.location())) {
            // 웜홀로 공허 거품 차원에 처음 들어온 플레이어도 해당 공간에 소속시키고 귀환 위치를 저장한다.
            frames=new ListTag();CompoundTag frame=new CompoundTag();frame.putUUID("Bubble",own.id);
            frame.putString("Dimension",sourceDimension.toString());frame.putDouble("X",sourcePosition.x);frame.putDouble("Y",sourcePosition.y);frame.putDouble("Z",sourcePosition.z);
            frame.putFloat("Yaw",sourceYaw);frame.putFloat("Pitch",sourcePitch);frames.add(frame);
        } else if(frames.isEmpty()) {
            // 기존 귀환 기록이 없는 상태로 같은 차원 안의 거품 영역에 도착한 경우 앵커를 귀환점으로 쓴다.
            CompoundTag frame=new CompoundTag();frame.putUUID("Bubble",own.id);
            var dimension=own.anchorDimension==null?Level.OVERWORLD.location():own.anchorDimension;
            BlockPos anchor=own.anchor==null?target.getServer().overworld().getSharedSpawnPos():own.anchor.above();
            frame.putString("Dimension",dimension.toString());frame.putDouble("X",anchor.getX()+.5);frame.putDouble("Y",anchor.getY());frame.putDouble("Z",anchor.getZ()+.5);frames.add(frame);
        }
        data.putUUID(ACTIVE,own.id);data.put(FRAMES,frames);
    }
    private static Vec3 safeSpawn(ServerLevel level,Vec3 requested,Entity entity) {
        // 보통 스폰 주변을 먼저 검사한다. 바닥을 만들거나 기존 건축물을 지우지 않는다.
        for(int offset=0;offset<level.getHeight();offset++) {
            int y=Math.clamp((int)requested.y+offset,level.getMinBuildHeight()+1,level.getMaxBuildHeight()-3);
            Vec3 result=safeSpot(level,null,new Vec3(requested.x,y,requested.z),entity);
            if(result!=null)return result;
            if(y>=level.getMaxBuildHeight()-3)break;
        }
        return new Vec3(requested.x,level.getMaxBuildHeight()-3,requested.z);
    }
    private static Vec3 safeSpot(ServerLevel level,BubbleSavedData.Entry own,Vec3 wanted,Entity entity) {
        BlockPos origin=BlockPos.containing(wanted);
        level.getChunk(origin);
        for(int radius=0;radius<=4;radius++)for(int y=-radius;y<=radius;y++)for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++) {
            if(Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z)))!=radius)continue;
            BlockPos pos=origin.offset(x,y,z);
            Vec3 point=new Vec3(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
            AABB box=entity.getBoundingBox().move(point.subtract(entity.position()));
            if(own!=null&&!contains(bounds(own),box))continue;
            if(!level.getWorldBorder().isWithinBounds(pos)||pos.getY()<level.getMinBuildHeight()||pos.getY()+2>=level.getMaxBuildHeight())continue;
            if(!level.getFluidState(pos).isEmpty()||!level.getFluidState(pos.above()).isEmpty())continue;
            if(own==null&&!level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP))continue;
            if(level.noCollision(entity,box))return point;
        }
        return null;
    }
    public static void entityTick(EntityTickEvent.Post event) {
        Entity entity=event.getEntity();
        if(entity instanceof ServerPlayer||!(entity.level() instanceof ServerLevel level)||!level.dimension().equals(DIMENSION))return;
        enforceBoundary(entity);
        // 순정 tickPassenger는 EntityTickEvent를 발행하지 않는다.
        for(Entity passenger:entity.getIndirectPassengers())if(!(passenger instanceof ServerPlayer))enforceBoundary(passenger);
    }
    public static void playerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player)enforceBoundary(player);
    }
    private static void enforceBoundary(Entity entity) {
        if(!(entity.level() instanceof ServerLevel level)||!level.dimension().equals(DIMENSION))return;
        BubbleSavedData.Entry own=entry(entity);
        if(own==null&&!(entity instanceof ServerPlayer)) {
            own=BubbleSavedData.get(level).at(entity.getX(),entity.getZ());
            if(own!=null)state(entity).putUUID(ACTIVE,own.id);
        }
        if(own==null){if(entity instanceof ServerPlayer player)exit(player);else entity.discard();return;}
        AABB region=bounds(own),body=entity.getBoundingBox();
        double dx=excess(body.minX,body.maxX,region.minX,region.maxX);
        double dy=excess(body.minY,body.maxY,region.minY,region.maxY);
        double dz=excess(body.minZ,body.maxZ,region.minZ,region.maxZ);
        double distance=Math.max(Math.abs(dx),Math.max(Math.abs(dy),Math.abs(dz)));
        if(distance<=.0001)return;
        entity.fallDistance=0;
        if(distance>=4) {
            Vec3 point=safeSpot(level,own,new Vec3(own.x+.5,0,own.z+.5),entity);
            if(point==null&&entity instanceof ServerPlayer player){exit(player);return;}
            if(point==null){returnEntity(entity,own,level);return;}
            if(entity instanceof ServerPlayer player){player.stopRiding();player.connection.teleport(point.x,point.y,point.z,player.getYRot(),player.getXRot());}
            else entity.teleportTo(point.x,point.y,point.z);
            entity.setDeltaMovement(Vec3.ZERO);return;
        }
        Entity mover=entity.isPassenger()?entity.getRootVehicle():entity;
        mover.setDeltaMovement(mover.getDeltaMovement().add(Math.copySign(BubbleSpace.force(Math.abs(dx)),dx),
                Math.copySign(BubbleSpace.force(Math.abs(dy)),dy),Math.copySign(BubbleSpace.force(Math.abs(dz)),dz)));
        mover.hurtMarked=true;
        if(entity instanceof ServerPlayer player)player.connection.send(new ClientboundSetEntityMotionPacket(mover));
    }
    private static double excess(double min,double max,double lower,double upper) {return min<lower?lower-min:max>upper?upper-max:0;}
    private static void returnEntity(Entity entity,BubbleSavedData.Entry own,ServerLevel level) {
        ServerLevel outside=own.anchorDimension==null?null:level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,own.anchorDimension));
        if(outside==null||outside.dimension().equals(DIMENSION))outside=level.getServer().overworld();
        Vec3 point=own.anchor==null?Vec3.atBottomCenterOf(outside.getSharedSpawnPos()):Vec3.atBottomCenterOf(own.anchor.above());
        Vec3 safe=safeSpawn(outside,point,entity);state(entity).remove(ACTIVE);
        entity.changeDimension(new DimensionTransition(outside,safe,Vec3.ZERO,entity.getYRot(),entity.getXRot(),DimensionTransition.DO_NOTHING));
    }
    public static void teleport(EntityTeleportEvent event) {
        var own=entry(event.getEntity());
        if(own!=null&&!BubbleSpace.contains(own.x,own.z,own.size,event.getTargetX(),event.getTargetY(),event.getTargetZ()))event.setCanceled(true);
    }
    public static void place(BlockEvent.EntityPlaceEvent event) {
        if(!(event.getLevel() instanceof ServerLevel level)||!level.dimension().equals(DIMENSION))return;
        Entity actor=event.getEntity();
        var own=actor==null?BubbleSavedData.get(level).at(event.getPos().getX(),event.getPos().getZ()):entry(actor);
        if(event.getPlacedBlock().is(ModBubbles.BUBBLE.get())||own==null||!own.ownedBlock(event.getPos())) {
            event.setCanceled(true);if(actor instanceof ServerPlayer player)message(player,"nested_or_boundary");
        }
        if(!event.isCanceled()&&event instanceof BlockEvent.EntityMultiPlaceEvent multi)
            for(var snapshot:multi.getReplacedBlockSnapshots())if(!own.ownedBlock(snapshot.getPos())){event.setCanceled(true);break;}
    }
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if(!(event.getLevel() instanceof ServerLevel level)||!level.dimension().equals(DIMENSION))return;
        var own=entry(event.getPlayer());if(own==null||!own.ownedBlock(event.getPos()))event.setCanceled(true);
    }
    public static void piston(net.neoforged.neoforge.event.level.PistonEvent.Pre event) {
        if(!(event.getLevel() instanceof ServerLevel level)||!level.dimension().equals(DIMENSION))return;
        var own=BubbleSavedData.get(level).at(event.getPos().getX(),event.getPos().getZ());
        if(own==null||!own.ownedBlock(event.getFaceOffsetPos())){event.setCanceled(true);return;}
        var resolver=event.getStructureHelper();
        if(resolver==null||!resolver.resolve())return;
        Direction movement=event.getPistonMoveType().isExtend?event.getDirection():event.getDirection().getOpposite();
        for(BlockPos pos:resolver.getToPush())if(!own.ownedBlock(pos)||!own.ownedBlock(pos.relative(movement))){event.setCanceled(true);return;}
        for(BlockPos pos:resolver.getToDestroy())if(!own.ownedBlock(pos)){event.setCanceled(true);return;}
    }
    public static void explosion(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        if(!(event.getLevel() instanceof ServerLevel level)||!level.dimension().equals(DIMENSION))return;
        Vec3 center=event.getExplosion().center();
        var own=BubbleSavedData.get(level).at(center.x,center.z);
        event.getAffectedBlocks().removeIf(pos->own==null||!own.ownedBlock(pos));
        event.getAffectedEntities().removeIf(entity->own==null||!contains(bounds(own),entity.getBoundingBox()));
    }
    public static void clonePlayer(PlayerEvent.Clone event) {
        if(event.getOriginal().getPersistentData().contains(STATE))event.getEntity().getPersistentData().put(STATE,event.getOriginal().getPersistentData().getCompound(STATE).copy());
    }
    public static void login(PlayerEvent.PlayerLoggedInEvent event){if(event.getEntity() instanceof ServerPlayer p)restoreMembership(p);}
    public static void respawn(PlayerEvent.PlayerRespawnEvent event){if(event.getEntity() instanceof ServerPlayer p)restoreMembership(p);}
    public static void dimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        // 외부 모드 포탈 등으로 나온 경우 오래된 귀환 프레임을 다음 거품에 섞지 않는다.
        if(event.getFrom().equals(DIMENSION)&&!event.getTo().equals(DIMENSION)&&state(event.getEntity()).hasUUID(ACTIVE)) {
            state(event.getEntity()).remove(ACTIVE);state(event.getEntity()).remove(FRAMES);
        }
    }
    private static void restoreMembership(ServerPlayer player) {
        if(!player.level().dimension().equals(DIMENSION)){state(player).remove(ACTIVE);state(player).remove(FRAMES);return;}
        if(entry(player)!=null)return;
        var own=BubbleSavedData.get(player.serverLevel()).at(player.getX(),player.getZ());
        if(own==null||!own.contains(player.blockPosition())){exit(player);return;}
        state(player).putUUID(ACTIVE,own.id);
        if(state(player).getList(FRAMES,Tag.TAG_COMPOUND).isEmpty()&&own.anchor!=null) {
            CompoundTag frame=new CompoundTag();frame.putUUID("Bubble",own.id);frame.putString("Dimension",own.anchorDimension.toString());
            frame.putDouble("X",own.anchor.getX()+.5);frame.putDouble("Y",own.anchor.getY()+1);frame.putDouble("Z",own.anchor.getZ()+.5);
            ListTag list=new ListTag();list.add(frame);state(player).put(FRAMES,list);
        }
    }
    public static LiteralArgumentBuilder<CommandSourceStack> commands() {
        return Commands.literal("bubble")
                .then(Commands.literal("exit").executes(c->exit(c.getSource().getPlayerOrException())?1:0))
                .then(Commands.literal("expand").requires(s->s.hasPermission(2))
                        .then(Commands.argument("size",IntegerArgumentType.integer(7,2047)).executes(c->{
                            ServerPlayer player=c.getSource().getPlayerOrException();
                            var own=entry(player);
                            if(own==null&&player.pick(6,0,false) instanceof BlockHitResult hit
                                    &&player.level().getBlockEntity(hit.getBlockPos()) instanceof VoidBubbleBlockEntity be&&be.id()!=null)
                                own=BubbleSavedData.get(player.serverLevel()).get(be.id());
                            int size=IntegerArgumentType.getInteger(c,"size");
                            if(own==null){message(player,"no_target");return 0;}
                            if(!BubbleSpace.validSize(size)||size<own.size){message(player,"size");return 0;}
                            own.size=size;BubbleSavedData.get(player.serverLevel()).setDirty();
                            player.sendSystemMessage(Component.translatable("message.orionstech.bubble.expanded",size,own.id.toString()));return 1;
                        })));
    }
    private static void message(ServerPlayer player,String key){player.sendSystemMessage(Component.translatable("message.orionstech.bubble."+key));}
}
