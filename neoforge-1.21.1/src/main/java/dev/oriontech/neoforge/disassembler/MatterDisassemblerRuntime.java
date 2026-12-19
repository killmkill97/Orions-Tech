package dev.oriontech.neoforge.disassembler;

import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.damagesource.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

@EventBusSubscriber(modid="orionstech")
public final class MatterDisassemblerRuntime {
    public static final ResourceKey<DamageType> DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("orionstech:matter_disassembly"));
    private static final ThreadLocal<Mining> MINING=new ThreadLocal<>();
    private static final class Mining {
        final ServerPlayer player;final BlockPos pos;final Item blockItem;boolean lootHandled,nativeBoxDrop;
        Mining(ServerPlayer player,BlockPos pos,Item blockItem){this.player=player;this.pos=pos.immutable();this.blockItem=blockItem;}
    }
    private MatterDisassemblerRuntime(){}
    public static boolean isTool(ItemStack stack){return stack.is(ModItems.PERSONAL_MATTER_DISASSEMBLER.get());}
    public static boolean hasDevice(Player player){
        return player.getInventory().contains(MatterDisassemblerRuntime::isTool)
                || (player.containerMenu!=null && isTool(player.containerMenu.getCarried()));
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone event){
        DisassemblerSettings.read(event.getOriginal()).save(event.getEntity());
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){sync(event.getEntity());}
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event){sync(event.getEntity());}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event){sync(event.getEntity());}
    private static void sync(Player player){
        if(player instanceof ServerPlayer server)DisassemblerPayload.sync(server,false);
    }
    public static boolean damageDisabled(Player player){
        return isTool(player.getMainHandItem())&&!DisassemblerSettings.read(player).disassembly();
    }
    /** 파괴 판정에 전달할 복사본에만 임시 인챈트를 적용한다. */
    public static ItemStack miningCopy(Player player,ItemStack copy){
        if(!isTool(copy)||DisassemblerSettings.read(player).drops()!=DisassemblerSettings.Drops.SILK)return copy;
        var enchants=player.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        EnchantmentHelper.updateEnchantments(copy,values->{
            values.set(enchants.getHolderOrThrow(Enchantments.FORTUNE),0);
            values.set(enchants.getHolderOrThrow(Enchantments.SILK_TOUCH),1);
        });
        return copy;
    }
    public static boolean preserve(Entity breaker,ItemStack tool,BlockState state){
        return breaker instanceof Player player&&isTool(tool)&&state.getBlock().asItem()!=Items.AIR
                &&DisassemblerSettings.read(player).drops()==DisassemblerSettings.Drops.PRESERVE;
    }
    public static boolean breakable(BlockState state,Level level,BlockPos pos){
        return !state.isAir()&&!(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft")&&state.getDestroySpeed(level,pos)<0);
    }
    public static boolean targetAllowed(Entity target){return target instanceof Player player?!player.isCreative()&&!player.isSpectator():true;}
    /** 원래 플레이어 공격 흐름을 유지하여 인챈트·드롭·보호 이벤트를 통과시킨다. */
    public static DamageSource source(Player player,Entity target,DamageSource original){
        if(!isTool(player.getMainHandItem())||!targetAllowed(target)||!DisassemblerSettings.read(player).disassembly())return original;
        var type=player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(DAMAGE);
        return type.<DamageSource>map(holder->new DamageSource(holder,player)).orElse(original);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void mine(PlayerInteractEvent.LeftClickBlock event){
        if(!isTool(event.getItemStack()))return;
        if(!DisassemblerSettings.read(event.getEntity()).mining()){event.setCanceled(true);return;}
        if(event.getAction()!=PlayerInteractEvent.LeftClickBlock.Action.START)return;
        if(!breakable(event.getLevel().getBlockState(event.getPos()),event.getLevel(),event.getPos())){event.setCanceled(true);return;}
        if(!(event.getEntity() instanceof ServerPlayer player)||event.getUseItem()==TriState.FALSE||event.getUseBlock()==TriState.FALSE||player.isSpectator())return;
        var level=player.serverLevel();var pos=event.getPos();
        if(!player.canInteractWithBlock(pos,1)||!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos)||!level.mayInteract(player,pos))return;
        var state=level.getBlockState(pos);var be=level.getBlockEntity(pos);
        var tool=player.isCreative()?miningCopy(player,player.getMainHandItem().copy()):ItemStack.EMPTY;
        var context=new Mining(player,pos,state.getBlock().asItem());var previous=MINING.get();MINING.set(context);
        try{
            boolean removed=player.gameMode.destroyBlock(pos);
            // 크리에이티브도 루트 테이블을 사용한다. 내용물이 든 셜커 상자의 자체 드롭은 중복하지 않는다.
            if(removed&&player.isCreative()&&!context.lootHandled&&!(state.getBlock() instanceof ShulkerBoxBlock&&context.nativeBoxDrop))Block.dropResources(state,level,pos,be,player,tool);
        }finally{if(previous==null)MINING.remove();else MINING.set(previous);}
        event.setCanceled(true);
    }
    public static void collect(ItemEntity item,Player player){item.setPos(player.getX(),player.getY()+.1,player.getZ());item.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);item.setNoPickUpDelay();item.setTarget(player.getUUID());}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void drops(BlockDropsEvent event){
        if(!isTool(event.getTool())||!(event.getBreaker() instanceof Player player))return;
        if(preserve(player,event.getTool(),event.getState()))event.setDroppedExperience(0);
        for(var drop:event.getDrops())collect(drop,player);
        var context=MINING.get();if(context!=null&&context.player==player&&context.pos.equals(event.getPos()))context.lootHandled=true;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void mobDrops(LivingDropsEvent event){
        var source=event.getSource();
        if(!(event.getEntity() instanceof Mob)||!source.is(DAMAGE)
                ||!(source.getEntity() instanceof ServerPlayer player)||source.getDirectEntity()!=player
                ||event.getEntity().level()!=player.level())return;
        // 생성 전인 전리품만 옮기고 실제 획득은 채굴과 동일하게 기본 줍기 처리에 맡긴다.
        for(var drop:event.getDrops())collect(drop,player);
    }
    /** 상자 내용물처럼 루트 이벤트 바깥에서 생성되는 드롭도 같은 채굴 작업에서만 수집한다. */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void spawned(EntityJoinLevelEvent event){
        var context=MINING.get();if(context==null||event.getLevel()!=context.player.level())return;
        if(event.getEntity() instanceof ItemEntity item){
            collect(item,context.player);if(item.getItem().is(context.blockItem))context.nativeBoxDrop=true;
        }else if(event.getEntity() instanceof ExperienceOrb orb)orb.setPos(context.player.getX(),context.player.getY()+.1,context.player.getZ());
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void protect(LivingIncomingDamageEvent event){if(event.getSource().is(DAMAGE)&&!targetAllowed(event.getEntity()))event.setCanceled(true);}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void lethal(LivingDamageEvent.Pre event){
        if(!event.getSource().is(DAMAGE)||event.getEntity().level().isClientSide||!targetAllowed(event.getEntity())||event.getNewDamage()<=0)return;
        if(!(event.getSource().getEntity() instanceof Player player)||event.getSource().getDirectEntity()!=player||!isTool(player.getMainHandItem())||!DisassemblerSettings.read(player).disassembly())return;
        event.setNewDamage(Math.max(event.getNewDamage(),Math.max(1,event.getEntity().getHealth())));
        event.getContainer().addModifier(DamageContainer.Reduction.ABSORPTION,(container,reduction)->0);
    }
}
