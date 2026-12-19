package dev.oriontech.neoforge.trash;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class TrashCan {
    public static final DeferredBlock<TrashBlock> BLOCK=ModBlocks.BLOCKS.register("trash_can",()->new TrashBlock(Block.Properties.of().strength(3,6).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredItem<Item> ITEM=ModItems.TRASH_CAN;
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Entity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("trash_can",()->BlockEntityType.Builder.of(Entity::new,BLOCK.get()).build(null));
    private TrashCan(){}
    public static void initialize(){}
    public static void capabilities(RegisterCapabilitiesEvent event){
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,ENTITY.get(),(be,side)->be.items);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,ENTITY.get(),(be,side)->be.fluids);
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event){
        if(!(event.getLevel().getBlockEntity(event.getPos()) instanceof Entity))return;
        if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
        if(event.getEntity() instanceof ServerPlayer player)player.openMenu(new SimpleMenuProvider((id,inv,p)->new TrashMenu(id,inv,event.getPos()),Component.translatable("block.orionstech.trash_can")),b->b.writeBlockPos(event.getPos()));
    }
    public static final class TrashBlock extends BaseEntityBlock {
        public TrashBlock(Properties properties){super(properties);}
        @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(TrashBlock::new);}
        @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Entity(pos,state);}
    }
    public static final class Entity extends BlockEntity {
        public final TrashFilters filters=new TrashFilters();
        public final IItemHandler items=new IItemHandler(){
            public int getSlots(){return 1;}
            public ItemStack getStackInSlot(int slot){return ItemStack.EMPTY;}
            public int getSlotLimit(int slot){return slot==0?Integer.MAX_VALUE:0;}
            public boolean isItemValid(int slot,ItemStack stack){return slot==0&&!isRemoved()&&filters.allows(stack);}
            public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){return isItemValid(slot,stack)?ItemStack.EMPTY:stack;}
            public ItemStack extractItem(int slot,int amount,boolean simulate){return ItemStack.EMPTY;}
        };
        public final IFluidHandler fluids=new IFluidHandler(){
            public int getTanks(){return 1;}
            public int getTankCapacity(int tank){return tank==0?Integer.MAX_VALUE:0;}
            public FluidStack getFluidInTank(int tank){return FluidStack.EMPTY;}
            public boolean isFluidValid(int tank,FluidStack stack){return tank==0&&!isRemoved()&&filters.allows(stack);}
            public int fill(FluidStack stack,FluidAction action){return isFluidValid(0,stack)?stack.getAmount():0;}
            public FluidStack drain(int amount,FluidAction action){return FluidStack.EMPTY;}
            public FluidStack drain(FluidStack stack,FluidAction action){return FluidStack.EMPTY;}
        };
        public Entity(BlockPos pos,BlockState state){super(ENTITY.get(),pos,state);}
        public void changed(){setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);}
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.saveAdditional(tag,lookup);tag.put("TrashFilters",filters.save(lookup));}
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.loadAdditional(tag,lookup);filters.load(tag.getCompound("TrashFilters"),lookup);}
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return saveWithoutMetadata(lookup);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    }
}
