package dev.oriontech.neoforge.hatch;

import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.neoforge.me.MeBuffer;
import dev.oriontech.neoforge.me.MeDeviceEntity;
import dev.oriontech.neoforge.me.MeHatches;
import dev.oriontech.neoforge.me.MeKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Only enabled hatches schedule work. The menu mirrors the server's role and switch in one slot. */
public final class HatchAutomation extends DataSlot {
    public static final int BUTTON = 77;
    private static final String KEY = "orionstech:front_transfer";
    private static final int INTERVAL = 5;
    private static final int FLUID_AMOUNT = 1000;
    private static final int SCAN = 64;

    public interface Menu {
        HatchAutomation automation();
    }

    private final BlockEntity owner;
    private int synced;

    public HatchAutomation(BlockEntity owner) {
        this.owner = owner;
    }

    private static PartRole role(BlockEntity be) {
        if (be instanceof ItemBusBlockEntity bus) return bus.role();
        if (be instanceof FluidHatchBlockEntity hatch) return hatch.role();
        if (be instanceof MeDeviceEntity me && me.kind() != MeHatches.Kind.PATTERN) return me.kind().role;
        if (be instanceof dev.spacedcore.block.entity.ItemBusBlockEntity bus
                && bus.getBlockState().getBlock() instanceof dev.spacedcore.block.ItemBusBlock
                && bus.role() == dev.spacedcore.multiblock.PartRole.ITEM_INPUT) return PartRole.ITEM_INPUT;
        if (be instanceof dev.spacedcore.block.entity.FluidHatchBlockEntity hatch
                && hatch.getBlockState().getBlock() instanceof dev.spacedcore.block.FluidHatchBlock) return PartRole.FLUID_INPUT;
        return null;
    }

    @Override public int get() {
        if (owner == null || owner.getLevel() == null || owner.getLevel().isClientSide) return synced;
        var role = role(owner);
        if (role == null) return 0;
        int mode = role == PartRole.ITEM_OUTPUT || role == PartRole.FLUID_OUTPUT ? 2 : 1;
        return mode | (enabled(owner) ? 4 : 0);
    }

    @Override public void set(int value) { synced = value; }
    public boolean available() { return get() != 0; }
    public boolean output() { return (get() & 2) != 0; }
    public boolean enabled() { return (get() & 4) != 0; }

    public boolean toggle() {
        if (owner == null || owner.isRemoved() || !(owner.getLevel() instanceof ServerLevel) || !available()) return false;
        if (enabled(owner)) owner.getPersistentData().remove(KEY);
        else owner.getPersistentData().putBoolean(KEY, true);
        owner.setChanged();
        schedule(owner);
        return true;
    }

    private static boolean enabled(BlockEntity be) {
        return be.getPersistentData().getBoolean(KEY);
    }

    public static void schedule(BlockEntity be) {
        if (be.getLevel() instanceof ServerLevel level && !be.isRemoved() && enabled(be) && role(be) != null)
            level.scheduleTick(be.getBlockPos(), be.getBlockState().getBlock(), INTERVAL);
    }

    public static void tick(ServerLevel level, BlockPos pos) {
        var be = level.getBlockEntity(pos);
        if (be == null || be.isRemoved() || !enabled(be)) return;
        var role = role(be);
        if (role == null) return;
        schedule(be);
        Direction front = be.getBlockState().getValue(BlockStateProperties.FACING);
        var other = pos.relative(front);
        if (!level.hasChunkAt(other)) return;
        if (be instanceof MeDeviceEntity me && me.data() == null) return;
        long cycle = level.getGameTime() / INTERVAL;
        if (role == PartRole.ITEM_INPUT || role == PartRole.ITEM_OUTPUT) {
            var neighbor = level.getCapability(Capabilities.ItemHandler.BLOCK, other, front.getOpposite());
            if (neighbor == null) return;
            var local = be instanceof ItemBusBlockEntity bus ? bus.getItemHandler(front)
                    : be instanceof MeDeviceEntity me ? me.items()
                    : ((dev.spacedcore.block.entity.ItemBusBlockEntity) be).getItemHandler(front);
            if (role == PartRole.ITEM_INPUT) pullItems(be, neighbor, local, cycle);
            else pushItems(local, neighbor, cycle);
        } else {
            var neighbor = level.getCapability(Capabilities.FluidHandler.BLOCK, other, front.getOpposite());
            if (neighbor == null) return;
            var local = be instanceof FluidHatchBlockEntity hatch ? hatch.getFluidHandler(front)
                    : be instanceof MeDeviceEntity me ? me.fluids()
                    : ((dev.spacedcore.block.entity.FluidHatchBlockEntity) be).getFluidHandler(front);
            if (role == PartRole.FLUID_INPUT) pullFluid(be, neighbor, local, cycle);
            else if (be instanceof MeDeviceEntity me) pushMeFluid(me, neighbor);
            else pushFluid(local, neighbor);
        }
    }

    // Bound probing on large external inventories without ignoring the slots past the first page.
    private static int slot(int i, int count, long cycle) {
        return count <= SCAN ? i : (int) ((cycle * SCAN + i) % count);
    }

    static void pushItems(IItemHandler source, IItemHandler target, long cycle) {
        int count = source.getSlots();
        for (int i = 0; i < Math.min(count, SCAN); i++) {
            int slot = slot(i, count, cycle);
            var offered = source.extractItem(slot, 64, true);
            if (offered.isEmpty()) continue;
            int amount = offered.getCount();
            var left = ItemHandlerHelper.insertItem(target, offered.copy(), false);
            int moved = amount - left.getCount();
            if (moved > 0) {
                source.extractItem(slot, moved, false);
                return;
            }
        }
    }

    private static int acceptItems(BlockEntity be, IItemHandler local, ItemStack stack, boolean simulate) {
        if (be instanceof MeDeviceEntity me) return me.receiveFromFront(MeKey.of(stack), stack.getCount(), simulate);
        return stack.getCount() - ItemHandlerHelper.insertItem(local, stack, simulate).getCount();
    }

    static void pullItems(BlockEntity be, IItemHandler source, IItemHandler local, long cycle) {
        int count = source.getSlots();
        for (int i = 0; i < Math.min(count, SCAN); i++) {
            int slot = slot(i, count, cycle);
            var offered = source.extractItem(slot, 64, true);
            if (offered.isEmpty()) continue;
            int room = acceptItems(be, local, offered, true);
            if (room <= 0) continue;
            var taken = source.extractItem(slot, room, false);
            if (taken.isEmpty()) continue;
            int moved = acceptItems(be, local, taken, false);
            if (moved < taken.getCount()) {
                var remainder = source.insertItem(slot, taken.copyWithCount(taken.getCount() - moved), false);
                if (!remainder.isEmpty()) Block.popResource(be.getLevel(), be.getBlockPos(), remainder);
            }
            return;
        }
    }

    private static int acceptFluid(BlockEntity be, IFluidHandler local, FluidStack stack, boolean simulate) {
        if (be instanceof MeDeviceEntity me) return me.receiveFromFront(MeKey.of(stack), stack.getAmount(), simulate);
        return local.fill(stack, simulate ? SIMULATE : EXECUTE);
    }

    static void pullFluid(BlockEntity be, IFluidHandler source, IFluidHandler local, long cycle) {
        int count = source.getTanks();
        for (int i = 0; i < Math.min(count, SCAN); i++) {
            var stored = source.getFluidInTank(slot(i, count, cycle));
            if (stored.isEmpty()) continue;
            var offered = source.drain(stored.copyWithAmount(Math.min(FLUID_AMOUNT, stored.getAmount())), SIMULATE);
            if (offered.isEmpty()) continue;
            int room = acceptFluid(be, local, offered, true);
            if (room <= 0) continue;
            var taken = source.drain(offered.copyWithAmount(room), EXECUTE);
            if (taken.isEmpty()) continue;
            int moved = acceptFluid(be, local, taken, false);
            if (moved < taken.getAmount()) source.fill(taken.copyWithAmount(taken.getAmount() - moved), EXECUTE);
            return;
        }
    }

    static void pushFluid(IFluidHandler source, IFluidHandler target) {
        var offered = source.drain(FLUID_AMOUNT, SIMULATE);
        if (offered.isEmpty()) return;
        int moved = target.fill(offered.copy(), EXECUTE);
        if (moved > 0) source.drain(offered.copyWithAmount(moved), EXECUTE);
    }

    private static void pushMeFluid(MeDeviceEntity me, IFluidHandler target) {
        // ME output hatches do not expose a public drain capability.
        var buffer = me.data().main;
        for (int i = MeBuffer.TYPES; i < MeBuffer.SIZE; i++) {
            var key = buffer.key(i);
            if (key == null) continue;
            int amount = (int) Math.min(FLUID_AMOUNT, buffer.amount(i));
            int moved = target.fill(key.fluid().copyWithAmount(amount), EXECUTE);
            if (moved > 0) {
                buffer.extract(i, moved, false);
                me.changed();
                return;
            }
        }
    }
}
