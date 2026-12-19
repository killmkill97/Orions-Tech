package dev.spacedcore.block.entity;

import dev.spacedcore.block.FluidSideMode;
import dev.spacedcore.block.FluidTankBlock;
import dev.spacedcore.menu.FluidTankMenu;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Persistent, filterable tank used both in-world and as a rocket structure part. */
public final class FluidTankBlockEntity extends BlockEntity implements MenuProvider, IMenuProviderExtension {
    public static final int CAPACITY_MB = 16_000;
    private static final String FLUID_TAG = "Fluid";
    private static final String AMOUNT_TAG = "Amount";
    private static final String FILTER_TAG = "FilterFluid";

    private FluidStack fluid = FluidStack.EMPTY;
    private Fluid filter = Fluids.EMPTY;
    private List<BlockPos> cachedNetworkPositions = List.of();
    private List<Long> cachedNetworkRevisions = List.of();
    private long cachedNetworkAt = Long.MIN_VALUE;
    private long topologyRevision;
    private final IFluidHandler handler = new TankHandler();
    private final ContainerData menuData = new ContainerData() {
        @Override public int get(int index) {
            TankGroup group = tankGroup();
            FluidStack visible = group.displayFluid(FluidTankBlockEntity.this);
            return switch (index) {
                case FluidTankMenu.DATA_FLUID_ID -> NFContent.clientFluidId(visible.getFluid());
                case FluidTankMenu.DATA_FLUID_AMOUNT -> visible.getAmount() & 0xFFFF;
                case FluidTankMenu.DATA_FILTER_ID -> NFContent.clientFluidId(filter);
                case FluidTankMenu.DATA_CAPACITY -> group.capacity & 0xFFFF;
                case FluidTankMenu.DATA_FLUID_AMOUNT_HIGH -> visible.getAmount() >>> 16;
                case FluidTankMenu.DATA_CAPACITY_HIGH -> group.capacity >>> 16;
                default -> 0;
            };
        }
        @Override public void set(int index, int value) { }
        @Override public int getCount() { return FluidTankMenu.DATA_COUNT; }
    };

    public FluidTankBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.FLUID_TANK_BLOCK_ENTITY.get(), pos, state);
    }

    public IFluidHandler getFluidHandler(@Nullable Direction side) { return side == null ? handler : new SidedHandler(side); }
    public IFluidHandler getFluidHandler() { return handler; }
    public FluidStack storedFluid() { return tankGroup().displayFluid(this); }
    public int capacityMb() { return tankGroup().capacity; }
    public RenderContents renderContents() {
        TankGroup group = tankGroup();
        if (group.fluidTypes.size() == 1) {
            FluidStack shared = group.fluidTypes.getFirst().copy();
            return new RenderContents(shared, group.capacity <= 0 ? 0F : shared.getAmount() / (float) group.capacity);
        }
        return new RenderContents(fluid.copy(), fluid.isEmpty() ? 0F : fluid.getAmount() / (float) CAPACITY_MB);
    }
    public Fluid filter() { return filter; }
    public ContainerData menuData() { return menuData; }

    public record RenderContents(FluidStack fluid, float fillRatio) { }

    public boolean setFilter(Fluid newFilter) {
        Fluid normalized = newFilter == null ? Fluids.EMPTY : newFilter;
        if (filter == normalized) return true;
        filter = normalized;
        changedAndSync();
        return true;
    }

    @Override
    public Component getDisplayName() { return Component.translatable("block.spaced_core.fluid_tank"); }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FluidTankMenu(id, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) { }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        StoredFluid stored = readStoredFluid(tag, CAPACITY_MB);
        fluid = stored.fluid();
        filter = stored.filter();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeStoredFluid(tag, fluid, filter);
    }

    public static StoredFluid readStoredFluid(CompoundTag tag, int capacity) {
        Fluid storedFluid = fluidFromTag(tag, FLUID_TAG);
        int amount = Math.clamp(tag.getInt(AMOUNT_TAG), 0, Math.max(0, capacity));
        FluidStack stack = storedFluid == Fluids.EMPTY || amount <= 0
                ? FluidStack.EMPTY : new FluidStack(storedFluid, amount);
        return new StoredFluid(stack, fluidFromTag(tag, FILTER_TAG));
    }

    /** Rewrites only this block entity's own persistence keys, retaining its metadata id and position. */
    public static void writeStoredFluid(CompoundTag tag, FluidStack stack, Fluid filter) {
        tag.remove(FLUID_TAG);
        tag.remove(AMOUNT_TAG);
        tag.remove(FILTER_TAG);
        if (stack != null && !stack.isEmpty()) {
            tag.putString(FLUID_TAG, BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString());
            tag.putInt(AMOUNT_TAG, stack.getAmount());
        }
        if (filter != null && filter != Fluids.EMPTY) {
            tag.putString(FILTER_TAG, BuiltInRegistries.FLUID.getKey(filter).toString());
        }
    }

    private static Fluid fluidFromTag(CompoundTag tag, String key) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(key));
        return id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
    }

    private void changedAndSync() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private boolean canStore(FluidStack stack) {
        return !stack.isEmpty() && (filter == Fluids.EMPTY || stack.is(filter));
    }

    public void invalidateNetwork() {
        topologyRevision++;
        cachedNetworkAt = Long.MIN_VALUE;
    }

    private TankGroup tankGroup() {
        return new TankGroup(connectedTanks());
    }

    /** Finds face-adjacent tanks without loading neighboring chunks. The topology is cached per tick. */
    private List<FluidTankBlockEntity> connectedTanks() {
        if (level == null) return List.of(this);
        long gameTime = level.getGameTime();
        if (cachedNetworkAt == gameTime && cachedNetworkValid()) {
            List<FluidTankBlockEntity> cached = new ArrayList<>(cachedNetworkPositions.size());
            for (BlockPos pos : cachedNetworkPositions) {
                if (level.getBlockEntity(pos) instanceof FluidTankBlockEntity tank) cached.add(tank);
            }
            if (!cached.isEmpty()) return cached;
        }

        List<BlockPos> positions = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        List<BlockPos> pending = new ArrayList<>();
        pending.add(worldPosition);
        visited.add(worldPosition);
        for (int cursor = 0; cursor < pending.size(); cursor++) {
            BlockPos current = pending.get(cursor);
            if (!(level.getBlockEntity(current) instanceof FluidTankBlockEntity)) continue;
            positions.add(current.immutable());
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (!visited.add(next) || !level.hasChunkAt(next)) continue;
                if (level.getBlockEntity(next) instanceof FluidTankBlockEntity) pending.add(next.immutable());
            }
        }
        positions.sort(Comparator.naturalOrder());
        cachedNetworkPositions = List.copyOf(positions);
        List<Long> revisions = new ArrayList<>(positions.size());
        List<FluidTankBlockEntity> members = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            if (level.getBlockEntity(pos) instanceof FluidTankBlockEntity tank) {
                revisions.add(tank.topologyRevision);
                members.add(tank);
            }
        }
        cachedNetworkRevisions = List.copyOf(revisions);
        cachedNetworkAt = gameTime;
        return members.isEmpty() ? List.of(this) : members;
    }

    private boolean cachedNetworkValid() {
        if (level == null || cachedNetworkPositions.isEmpty()
                || cachedNetworkPositions.size() != cachedNetworkRevisions.size()) return false;
        for (int i = 0; i < cachedNetworkPositions.size(); i++) {
            BlockPos pos = cachedNetworkPositions.get(i);
            if (!level.hasChunkAt(pos)
                    || !(level.getBlockEntity(pos) instanceof FluidTankBlockEntity tank)
                    || tank.topologyRevision != cachedNetworkRevisions.get(i)) return false;
        }
        return true;
    }

    public record StoredFluid(FluidStack fluid, Fluid filter) { }

    private static final class TankGroup {
        private final List<FluidTankBlockEntity> members;
        private final int capacity;
        private final List<FluidStack> fluidTypes;
        private final long totalAmount;

        private TankGroup(List<FluidTankBlockEntity> members) {
            this.members = List.copyOf(members);
            this.capacity = (int) Math.min(Integer.MAX_VALUE, (long) members.size() * CAPACITY_MB);
            Map<Fluid, Long> totals = new LinkedHashMap<>();
            long amount = 0L;
            for (FluidTankBlockEntity member : members) {
                if (member.fluid.isEmpty()) continue;
                long stored = member.fluid.getAmount();
                totals.merge(member.fluid.getFluid(), stored, Long::sum);
                amount += stored;
            }
            this.totalAmount = amount;
            this.fluidTypes = totals.entrySet().stream()
                    .map(entry -> new FluidStack(entry.getKey(), (int) Math.min(Integer.MAX_VALUE, entry.getValue())))
                    .toList();
        }

        private int tankCount() { return Math.max(1, fluidTypes.size()); }

        private FluidStack fluidAt(int tank) {
            return tank >= 0 && tank < fluidTypes.size() ? fluidTypes.get(tank).copy() : FluidStack.EMPTY;
        }

        private FluidStack displayFluid(FluidTankBlockEntity viewer) {
            if (fluidTypes.size() <= 1) return fluidTypes.isEmpty() ? FluidStack.EMPTY : fluidTypes.getFirst().copy();
            return viewer.fluid.copy();
        }

        private boolean accepts(FluidStack stack, Fluid localFilter) {
            if (stack.isEmpty() || (localFilter != Fluids.EMPTY && !stack.is(localFilter))
                    || totalAmount >= capacity) return false;
            return fluidTypes.isEmpty() || fluidTypes.stream().anyMatch(existing -> existing.is(stack.getFluid()));
        }

        private int fill(FluidStack resource, Fluid localFilter, IFluidHandler.FluidAction action) {
            if (!accepts(resource, localFilter)) return 0;
            int accepted = (int) Math.min(capacity - totalAmount, resource.getAmount());
            if (!action.execute() || accepted <= 0) return Math.max(0, accepted);

            int remaining = accepted;
            for (int pass = 0; pass < 2 && remaining > 0; pass++) {
                for (FluidTankBlockEntity member : members) {
                    boolean existingFluid = !member.fluid.isEmpty();
                    if ((pass == 0) != existingFluid) continue;
                    if (existingFluid && !member.fluid.is(resource.getFluid())) continue;
                    int room = CAPACITY_MB - (existingFluid ? member.fluid.getAmount() : 0);
                    int moved = Math.min(room, remaining);
                    if (moved <= 0) continue;
                    if (existingFluid) member.fluid.grow(moved);
                    else member.fluid = resource.copyWithAmount(moved);
                    member.changedAndSync();
                    remaining -= moved;
                    if (remaining == 0) break;
                }
            }
            return accepted - remaining;
        }

        private FluidStack drain(FluidStack requested, int maxAmount, IFluidHandler.FluidAction action) {
            if (maxAmount <= 0 || fluidTypes.isEmpty()) return FluidStack.EMPTY;
            Fluid target = requested.isEmpty() ? fluidTypes.getFirst().getFluid() : requested.getFluid();
            long available = 0L;
            for (FluidTankBlockEntity member : members) {
                if (!member.fluid.isEmpty() && member.fluid.is(target)) available += member.fluid.getAmount();
            }
            int amount = (int) Math.min(available, maxAmount);
            if (amount <= 0) return FluidStack.EMPTY;
            FluidStack result = new FluidStack(target, amount);
            if (!action.execute()) return result;

            int remaining = amount;
            for (FluidTankBlockEntity member : members) {
                if (member.fluid.isEmpty() || !member.fluid.is(target)) continue;
                int moved = Math.min(member.fluid.getAmount(), remaining);
                member.fluid.shrink(moved);
                if (member.fluid.isEmpty()) member.fluid = FluidStack.EMPTY;
                member.changedAndSync();
                remaining -= moved;
                if (remaining == 0) break;
            }
            return result;
        }
    }

    private final class TankHandler implements IFluidHandler {
        private TankGroup group() { return tankGroup(); }
        @Override public int getTanks() { return group().tankCount(); }
        @Override public FluidStack getFluidInTank(int tank) { return group().fluidAt(tank); }
        @Override public int getTankCapacity(int tank) { return tank >= 0 && tank < group().tankCount() ? group().capacity : 0; }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            TankGroup group = group();
            if (tank < 0 || tank >= group.tankCount() || !canStore(stack) || !group.accepts(stack, filter)) return false;
            return group.fluidTypes.isEmpty() || group.fluidTypes.get(tank).is(stack.getFluid());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return group().fill(resource, filter, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return resource.isEmpty() ? FluidStack.EMPTY : group().drain(resource, resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return group().drain(FluidStack.EMPTY, maxDrain, action);
        }
    }

    private final class SidedHandler implements IFluidHandler {
        private final Direction side;
        private SidedHandler(Direction side) { this.side = side; }
        @Override public int getTanks() { return handler.getTanks(); }
        @Override public FluidStack getFluidInTank(int tank) { return handler.getFluidInTank(tank); }
        @Override public int getTankCapacity(int tank) { return handler.getTankCapacity(tank); }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            return FluidTankBlock.getMode(getBlockState(), side) == FluidSideMode.INPUT && handler.isFluidValid(tank, stack);
        }
        @Override public int fill(FluidStack resource, FluidAction action) {
            return FluidTankBlock.getMode(getBlockState(), side) == FluidSideMode.INPUT ? handler.fill(resource, action) : 0;
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidTankBlock.getMode(getBlockState(), side) == FluidSideMode.OUTPUT ? handler.drain(resource, action) : FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidTankBlock.getMode(getBlockState(), side) == FluidSideMode.OUTPUT ? handler.drain(maxDrain, action) : FluidStack.EMPTY;
        }
    }
}
