package dev.oriontech.neoforge.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** 저장 공간 없이 상대편 터미널 주변 Capability에 바로 위임하는 프록시. */
public final class LongDistanceTerminalBlockEntity extends BlockEntity {
    private final LongDistanceKind kind;
    private final IItemHandler itemProxy = new RemoteItems(this);
    private final IFluidHandler fluidProxy = new RemoteFluids(this);
    private static final ThreadLocal<java.util.Set<LongDistanceTerminalBlockEntity>> ITEM_CALLS = ThreadLocal.withInitial(java.util.HashSet::new);
    private static final ThreadLocal<java.util.Set<LongDistanceTerminalBlockEntity>> FLUID_CALLS = ThreadLocal.withInitial(java.util.HashSet::new);

    public LongDistanceTerminalBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type,
            BlockPos pos, BlockState state, LongDistanceKind kind) {
        super(type, pos, state); this.kind = kind;
    }
    public boolean carriesItems() { return kind.items(); }
    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof net.minecraft.server.level.ServerLevel server)
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }
    private BlockPos peer() {
        if (isRemoved() || !(level instanceof net.minecraft.server.level.ServerLevel server)) return null;
        return LongDistanceNetworkData.get(server, kind).loadedPeer(server, worldPosition);
    }
    private List<IItemHandler> itemTargets() {
        if (!kind.items() || !(level instanceof net.minecraft.server.level.ServerLevel server)) return List.of();
        BlockPos peer = peer(); if (peer == null) return List.of();
        var targets = new java.util.ArrayList<IItemHandler>(2);
        for (var direction : net.minecraft.core.Direction.values()) {
            BlockPos at = peer.relative(direction); if (!server.hasChunkAt(at)) continue;
            var state = server.getBlockState(at);
            if (isLogisticsBlock(state)) continue;
            IItemHandler handler = server.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, at, direction.getOpposite());
            if (handler != null) targets.add(handler);
        }
        return targets;
    }
    private List<IFluidHandler> fluidTargets() {
        if (!kind.fluids() || !(level instanceof net.minecraft.server.level.ServerLevel server)) return List.of();
        BlockPos peer = peer(); if (peer == null) return List.of();
        var targets = new java.util.ArrayList<IFluidHandler>(2);
        for (var direction : net.minecraft.core.Direction.values()) {
            BlockPos at = peer.relative(direction); if (!server.hasChunkAt(at)) continue;
            var state = server.getBlockState(at);
            if (isLogisticsBlock(state)) continue;
            IFluidHandler handler = server.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, at, direction.getOpposite());
            if (handler != null) targets.add(handler);
        }
        return targets;
    }
    private static boolean isLogisticsBlock(BlockState state) {
        return state.getBlock() instanceof LongDistancePipeBlock || state.getBlock() instanceof LongDistanceTerminalBlock
                || state.getBlock() instanceof dev.oriontech.neoforge.pipe.PipeBlock
                || state.getBlock() instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock;
    }
    public IItemHandler items() { return itemProxy; }
    public IFluidHandler fluids() { return fluidProxy; }
    private <T> T guarded(boolean item, java.util.function.Supplier<T> operation, T fallback) {
        var calls = (item ? ITEM_CALLS : FLUID_CALLS).get();
        if (!calls.add(this)) return fallback;
        try { return operation.get(); }
        finally { calls.remove(this); if (calls.isEmpty()) (item ? ITEM_CALLS : FLUID_CALLS).remove(); }
    }

    private static final class RemoteItems implements dev.oriontech.neoforge.itempipe.StockCount {
        @Override public long storedCount(int slot) {
            return owner.guarded(true,()->{
                int selected=slot;
                for(var handler:targets()){
                    if(selected<handler.getSlots())return handler instanceof dev.oriontech.neoforge.itempipe.StockCount stock
                            ?stock.storedCount(selected):(long)handler.getStackInSlot(selected).getCount();
                    selected-=handler.getSlots();
                }
                return 0L;
            },0L);
        }
        private final LongDistanceTerminalBlockEntity owner;
        private RemoteItems(LongDistanceTerminalBlockEntity owner) { this.owner = owner; }
        private List<IItemHandler> targets() { return owner.itemTargets(); }
        public int getSlots() { return owner.guarded(true,()->targets().stream().mapToInt(IItemHandler::getSlots).sum(),0); }
        public ItemStack getStackInSlot(int slot) { return owner.guarded(true,()->{int selected=slot;for (var h:targets()) { if (selected<h.getSlots()) return h.getStackInSlot(selected); selected-=h.getSlots(); } return ItemStack.EMPTY;},ItemStack.EMPTY); }
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) return ItemStack.EMPTY;
            return owner.guarded(true,()->{int selected=slot;for (var h:targets()) { if(selected<h.getSlots())return h.insertItem(selected,stack,simulate); selected-=h.getSlots(); }return stack;},stack);
        }
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return owner.guarded(true,()->{int selected=slot;for (var h:targets()) { if(selected<h.getSlots())return h.extractItem(selected,amount,simulate); selected-=h.getSlots(); }return ItemStack.EMPTY;},ItemStack.EMPTY);
        }
        public int getSlotLimit(int slot) { return owner.guarded(true,()->{int selected=slot;for (var h:targets()) { if(selected<h.getSlots())return h.getSlotLimit(selected); selected-=h.getSlots(); }return 0;},0); }
        public boolean isItemValid(int slot, ItemStack stack) { return owner.guarded(true,()->{int selected=slot;for (var h:targets()) { if(selected<h.getSlots())return h.isItemValid(selected,stack); selected-=h.getSlots(); }return false;},false); }
    }

    private static final class RemoteFluids implements IFluidHandler {
        private final LongDistanceTerminalBlockEntity owner;
        private RemoteFluids(LongDistanceTerminalBlockEntity owner) { this.owner = owner; }
        private List<IFluidHandler> targets() { return owner.fluidTargets(); }
        public int getTanks() { return owner.guarded(false,()->targets().stream().mapToInt(IFluidHandler::getTanks).sum(),0); }
        public FluidStack getFluidInTank(int tank) { return owner.guarded(false,()->{int selected=tank;for(var h:targets()){if(selected<h.getTanks())return h.getFluidInTank(selected);selected-=h.getTanks();}return FluidStack.EMPTY;},FluidStack.EMPTY); }
        public int getTankCapacity(int tank) { return owner.guarded(false,()->{int selected=tank;for(var h:targets()){if(selected<h.getTanks())return h.getTankCapacity(selected);selected-=h.getTanks();}return 0;},0); }
        public boolean isFluidValid(int tank, FluidStack stack) { return owner.guarded(false,()->{int selected=tank;for(var h:targets()){if(selected<h.getTanks())return h.isFluidValid(selected,stack);selected-=h.getTanks();}return false;},false); }
        public int fill(FluidStack resource, FluidAction action) { return owner.guarded(false,()->{int remaining=resource.getAmount();for(var h:targets()){if(remaining<=0)break;int used=h.fill(resource.copyWithAmount(remaining),action);remaining-=Math.min(remaining,used);}return resource.getAmount()-remaining;},0); }
        public FluidStack drain(FluidStack resource, FluidAction action) { if(resource.isEmpty())return FluidStack.EMPTY;return owner.guarded(false,()->{int remaining=resource.getAmount();FluidStack result=FluidStack.EMPTY;for(var h:targets()){if(remaining<=0)break;FluidStack part=h.drain(resource.copyWithAmount(remaining),action);if(!part.isEmpty()){if(result.isEmpty())result=part.copy();else if(FluidStack.isSameFluidSameComponents(result,part))result.grow(part.getAmount());remaining-=part.getAmount();}}return result;},FluidStack.EMPTY); }
        public FluidStack drain(int maxDrain, FluidAction action) { if(maxDrain<=0)return FluidStack.EMPTY;return owner.guarded(false,()->{FluidStack sample=FluidStack.EMPTY;for(var h:targets()){for(int tank=0;tank<h.getTanks();tank++){var content=h.getFluidInTank(tank);if(!content.isEmpty()){sample=content.copyWithAmount(maxDrain);break;}}if(!sample.isEmpty())break;}if(sample.isEmpty())return FluidStack.EMPTY;int remaining=maxDrain;FluidStack result=FluidStack.EMPTY;for(var h:targets()){if(remaining<=0)break;FluidStack part=h.drain(sample.copyWithAmount(remaining),action);if(!part.isEmpty()&&FluidStack.isSameFluidSameComponents(sample,part)){if(result.isEmpty())result=part.copy();else result.grow(part.getAmount());remaining-=part.getAmount();}}return result;},FluidStack.EMPTY); }
    }
}
