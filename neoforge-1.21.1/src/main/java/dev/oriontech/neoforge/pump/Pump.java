package dev.oriontech.neoforge.pump;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.*;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.capability.wrappers.BucketPickupHandlerWrapper;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class Pump {
    public static final BooleanProperty ACTIVE=BooleanProperty.create("active");
    public static final DeferredBlock<PumpBlock> BLOCK=registerPump("pump",20);
    public static final DeferredBlock<PumpBlock> STEEL_BLOCK=registerPump("steel_pump",5);
    public static final DeferredItem<BlockItem> ITEM=ModItems.ITEMS.register("pump",()->new BlockItem(BLOCK.get(),new Item.Properties()));
    public static final DeferredItem<BlockItem> STEEL_ITEM=ModItems.ITEMS.register("steel_pump",()->new BlockItem(STEEL_BLOCK.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Entity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("pump",()->BlockEntityType.Builder.of(Entity::new,BLOCK.get(),STEEL_BLOCK.get()).build(null));
    private static DeferredBlock<PumpBlock> registerPump(String id, int interval) {
        return ModBlocks.BLOCKS.register(id, () -> new PumpBlock(
                Block.Properties.of().strength(3F,6F).sound(SoundType.METAL).noOcclusion(), interval));
    }
    public static void initialize(){}
    public static void capabilities(RegisterCapabilitiesEvent event){event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,ENTITY.get(),(be,side)->be.output);}
    public static void interact(PlayerInteractEvent.RightClickBlock event){
        if(!(event.getLevel().getBlockEntity(event.getPos()) instanceof Entity pump))return;
        if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
        if(event.getEntity() instanceof ServerPlayer player)player.openMenu(new SimpleMenuProvider((id,inv,p)->new PumpMenu(id,inv,event.getPos()),pump.getBlockState().getBlock().getName()),b->b.writeBlockPos(event.getPos()));
    }
    public static final class PumpBlock extends BaseEntityBlock {
        private final int interval;
        public PumpBlock(Properties p, int interval){super(p);this.interval=interval;registerDefaultState(defaultBlockState().setValue(ACTIVE,false));}
        @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(properties -> new PumpBlock(properties,interval));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(ACTIVE);}
        @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Entity(pos,state);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){return level.isClientSide?null:createTickerHelper(type,ENTITY.get(),(world,pos,s,be)->be.tick((ServerLevel)world));}
    }
    public static final class Entity extends BlockEntity {
        public static final int CAPACITY=8000;
        private long activeUntil,nextAttempt;
        private final FluidTank tank=new FluidTank(CAPACITY){@Override public boolean isFluidValid(FluidStack stack){return dev.oriontech.neoforge.filter.FluidFilters.allows(Entity.this,0,stack);}@Override protected void onContentsChanged(){setChanged();}};
        public final IFluidHandler output=new IFluidHandler(){
            public int getTanks(){return 1;}public FluidStack getFluidInTank(int i){return tank.getFluidInTank(i);}public int getTankCapacity(int i){return CAPACITY;}public boolean isFluidValid(int i,FluidStack fluid){return false;}public int fill(FluidStack f,FluidAction a){return 0;}
            public FluidStack drain(int n,FluidAction a){return isRemoved()?FluidStack.EMPTY:tank.drain(n,a);}public FluidStack drain(FluidStack f,FluidAction a){return isRemoved()?FluidStack.EMPTY:tank.drain(f,a);}
        };
        public Entity(BlockPos pos,BlockState state){super(ENTITY.get(),pos,state);}
        public FluidStack fluid(){return tank.getFluid();}
        /** Only pick up a source when the whole bucket fits. */
        public boolean absorb(IFluidHandler source){
            var offered=source.drain(FluidType.BUCKET_VOLUME,IFluidHandler.FluidAction.SIMULATE);
            if(offered.isEmpty()||tank.fill(offered,IFluidHandler.FluidAction.SIMULATE)!=offered.getAmount())return false;
            var actual=source.drain(offered,IFluidHandler.FluidAction.EXECUTE);if(actual.isEmpty())return false;
            tank.fill(actual,IFluidHandler.FluidAction.EXECUTE);return true;
        }
        private void collectSources(ServerLevel level, long time) {
            if (tank.getSpace() < FluidType.BUCKET_VOLUME) return;
            // Sample faces without replacement so limited space never favors a fixed side.
            for (var direction : Direction.allShuffled(level.random)) {
                var pos = worldPosition.relative(direction);
                if (!level.hasChunkAt(pos)) continue;
                var state = level.getBlockState(pos);
                var fluid = state.getFluidState();
                if (fluid.isEmpty() || !fluid.isSource() || !(state.getBlock() instanceof BucketPickup pickup)) continue;
                if (absorb(new BucketPickupHandlerWrapper(null, pickup, level, pos))) activeUntil = time + 40;
                if (isRemoved() || tank.getSpace() < FluidType.BUCKET_VOLUME) break;
            }
        }
        public void tick(ServerLevel level){
            long time=level.getGameTime();
            if(time>=nextAttempt){
                nextAttempt=time+((PumpBlock)getBlockState().getBlock()).interval;
                collectSources(level,time);
                if(isRemoved())return;
                setChanged();
            }
            boolean active=time<activeUntil;if(getBlockState().getValue(ACTIVE)!=active)level.setBlock(worldPosition,getBlockState().setValue(ACTIVE,active),3);
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.saveAdditional(tag,lookup);tag.put("Tank",tank.writeToNBT(lookup,new CompoundTag()));tag.putLong("ActiveUntil",activeUntil);tag.putLong("NextAttempt",nextAttempt);}
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.loadAdditional(tag,lookup);tank.readFromNBT(lookup,tag.getCompound("Tank"));activeUntil=tag.getLong("ActiveUntil");nextAttempt=tag.getLong("NextAttempt");}
    }
    private Pump(){}
}
