package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

public final class SuperTankMenu extends AbstractContainerMenu implements dev.oriontech.neoforge.menu.FluidClearTarget.Menu {
    @Override public dev.oriontech.neoforge.menu.FluidClearTarget fluidClearTarget(int slot){return slot==0&&tank!=null?dev.oriontech.neoforge.menu.FluidClearTarget.tank(tank,tank.handler()):null;}
    private final BlockPos pos;
    private final SuperTankBlockEntity tank;

    public SuperTankMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readBlockPos());
    }

    public SuperTankMenu(int id, Inventory inventory, BlockPos pos) {
        super(ModMenus.SUPER_TANK.get(), id);
        this.pos = pos;
        this.tank = inventory.player.level().getBlockEntity(pos) instanceof SuperTankBlockEntity be ? be : null;
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 95 + row * 18));
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 153));
    }

    public int amount() { return tank == null ? 0 : tank.amount(); }
    public int capacity() { return tank == null ? 0 : tank.capacity(); }
    public FluidStack fluid() { return tank == null ? FluidStack.EMPTY : tank.storedFluid(); }
    public boolean voidMode() { return tank != null && tank.voidMode(); }
    public boolean displayBuckets() { return tank != null && tank.displayBuckets(); }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (id == 3 || id == 4) {
            if (!stillValid(player)) return false;
            if (player.level().isClientSide) return true;
            if (tank == null) return false;
            if (id == 4) tank.setDisplayBuckets(!tank.displayBuckets());
            else tank.setVoidMode(!tank.voidMode());
            broadcastChanges();
            return true;
        }
        if (id != 2 || !stillValid(player)) return false;
        if (player.level().isClientSide) return true;
        if (tank == null) return false;
        boolean changed = transferCarriedFluid(player);
        if (changed) broadcastChanges();
        return changed;
    }

    private boolean transferCarriedFluid(Player player) {
        ItemStack carried = getCarried();
        if (carried.isEmpty()) return false;
        if (dev.oriontech.neoforge.tank.FluidTankItemTransfer.isTankItem(carried)) {
            return dev.oriontech.neoforge.tank.FluidTankItemTransfer.transferCarried(this, player, tank.handler(), false);
        }
        IItemHandler inventory = new InvWrapper(player.getInventory());
        if (!FluidUtil.getFluidContained(carried).orElse(FluidStack.EMPTY).isEmpty()) {
            var result = FluidUtil.tryEmptyContainerAndStow(carried, tank.handler(), inventory, Integer.MAX_VALUE, player, true);
            if (result.isSuccess()) {
                setCarried(result.getResult());
                return true;
            }
        } else {
            var result = FluidUtil.tryFillContainerAndStow(carried, tank.handler(), inventory, Integer.MAX_VALUE, player, true);
            if (result.isSuccess()) {
                setCarried(result.getResult());
                return true;
            }
        }
        if (carried.is(Items.BUCKET)) {
            FluidStack simulated = tank.handler().drain(1000, IFluidHandler.FluidAction.SIMULATE);
            if (simulated.getAmount() < 1000) return false;
            Item bucket = simulated.getFluid().getBucket();
            if (bucket == Items.AIR) return false;
            FluidStack drained = tank.handler().drain(1000, IFluidHandler.FluidAction.EXECUTE);
            if (drained.getAmount() < 1000) {
                if (!drained.isEmpty()) tank.handler().fill(drained, IFluidHandler.FluidAction.EXECUTE);
                return false;
            }
            setCarried(new ItemStack(bucket));
            return true;
        }
        if (carried.getItem() instanceof BucketItem) {
            FluidStack offered = FluidUtil.getFluidContained(carried).orElse(FluidStack.EMPTY);
            if (offered.getAmount() < 1000) return false;
            FluidStack bucketFluid = offered.copyWithAmount(1000);
            if (tank.handler().fill(bucketFluid, IFluidHandler.FluidAction.SIMULATE) < 1000) return false;
            if (tank.handler().fill(bucketFluid, IFluidHandler.FluidAction.EXECUTE) < 1000) return false;
            setCarried(new ItemStack(Items.BUCKET));
            return true;
        }
        return false;
    }

    @Override public boolean stillValid(Player player) {
        return player.level().getBlockState(pos).getBlock() instanceof SuperTankBlock
                && (player.level().isClientSide || player.level().getBlockEntity(pos) == tank)
                && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) < 64;
    }

    @Override public net.minecraft.world.item.ItemStack quickMoveStack(Player player, int index) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

}
