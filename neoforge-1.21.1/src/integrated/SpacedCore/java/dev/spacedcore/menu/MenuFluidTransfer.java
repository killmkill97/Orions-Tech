package dev.spacedcore.menu;

import dev.oriontech.neoforge.registry.ModFluids;
import dev.spacedcore.item.SpaceSuitItem;
import dev.spacedcore.registry.NFContent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidActionResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/** Shared GUI fluid-slot transfer helper for menus with rendered fluid slots instead of real item slots. */
public final class MenuFluidTransfer {
    private MenuFluidTransfer() {
    }

    public static boolean interactCarried(AbstractContainerMenu menu, Player player, IFluidHandler fluidHandler) {
        ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) {
            return false;
        }
        if (carried.is(NFContent.SPACE_SUIT_CHEST_PLATE.get())) {
            ItemStack filled = SpaceSuitItem.fillFromTank(carried, fluidHandler);
            if (!filled.isEmpty()) {
                menu.setCarried(filled);
                menu.broadcastChanges();
                return true;
            }
            FluidActionResult emptied = FluidUtil.tryEmptyContainer(
                    carried, fluidHandler, Integer.MAX_VALUE, player, true);
            if (emptied.isSuccess()) {
                menu.setCarried(emptied.getResult());
                menu.broadcastChanges();
                return true;
            }
            return false;
        }
        IItemHandler playerInventory = player.getCapability(Capabilities.ItemHandler.ENTITY);
        if (playerInventory == null) {
            return false;
        }

        if (carried.is(Items.BUCKET) || ModFluids.bucketFluid(carried) != Fluids.EMPTY) {
            return interactSimpleBucket(menu, player, fluidHandler, playerInventory, carried);
        }

        FluidActionResult result = FluidUtil.tryFillContainerAndStow(
                carried,
                fluidHandler,
                playerInventory,
                Integer.MAX_VALUE,
                player,
                true
        );
        if (!result.isSuccess()) {
            result = FluidUtil.tryEmptyContainerAndStow(
                    carried,
                    fluidHandler,
                    playerInventory,
                    Integer.MAX_VALUE,
                    player,
                    true
            );
        }
        if (!result.isSuccess()) {
            return interactSimpleBucket(menu, player, fluidHandler, playerInventory, carried);
        }
        menu.setCarried(result.getResult());
        menu.broadcastChanges();
        return true;
    }

    private static boolean interactSimpleBucket(
            AbstractContainerMenu menu,
            Player player,
            IFluidHandler fluidHandler,
            IItemHandler playerInventory,
            ItemStack carried
    ) {
        if (carried.is(Items.BUCKET)) {
            FluidStack simulated = fluidHandler.drain(1_000, IFluidHandler.FluidAction.SIMULATE);
            if (simulated.isEmpty() || simulated.getAmount() < 1_000) {
                return false;
            }
            ItemStack filledBucket = new ItemStack(simulated.getFluid().getBucket());
            if (filledBucket.isEmpty() || filledBucket.is(Items.AIR)) {
                return false;
            }
            if (!replaceOneCarriedItem(menu, playerInventory, carried, filledBucket, true)) {
                return false;
            }
            FluidStack drained = fluidHandler.drain(1_000, IFluidHandler.FluidAction.EXECUTE);
            if (drained.isEmpty()) {
                return false;
            }
            boolean replaced = replaceOneCarriedItem(menu, playerInventory, carried, filledBucket, false);
            if (replaced) {
                playBucketSound(player, drained.getFluid(), true);
            }
            return replaced;
        }

        Fluid fluid = ModFluids.bucketFluid(carried);
        if (fluid == Fluids.EMPTY) {
            return false;
        }
        FluidStack offered = new FluidStack(fluid, 1_000);
        if (fluidHandler.fill(offered, IFluidHandler.FluidAction.SIMULATE) < 1_000) {
            return false;
        }
        if (!replaceOneCarriedItem(menu, playerInventory, carried, new ItemStack(Items.BUCKET), true)) {
            return false;
        }
        if (fluidHandler.fill(offered, IFluidHandler.FluidAction.EXECUTE) < 1_000) {
            return false;
        }
        boolean replaced = replaceOneCarriedItem(menu, playerInventory, carried, new ItemStack(Items.BUCKET), false);
        if (replaced) {
            playBucketSound(player, fluid, false);
        }
        return replaced;
    }

    private static void playBucketSound(Player player, Fluid fluid, boolean fillingBucket) {
        SoundEvent sound = fluid == Fluids.LAVA
                ? fillingBucket ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_EMPTY_LAVA
                : fillingBucket ? SoundEvents.BUCKET_FILL : SoundEvents.BUCKET_EMPTY;
        player.level().playSound(
                null,
                player.blockPosition(),
                sound,
                SoundSource.PLAYERS,
                1.0F,
                1.0F
        );
    }

    private static boolean replaceOneCarriedItem(
            AbstractContainerMenu menu,
            IItemHandler playerInventory,
            ItemStack carried,
            ItemStack replacement,
            boolean simulate
    ) {
        if (carried.getCount() <= 1) {
            if (!simulate) {
                menu.setCarried(replacement);
                menu.broadcastChanges();
            }
            return true;
        }
        ItemStack remainder = insertStack(playerInventory, replacement.copy(), simulate);
        if (!remainder.isEmpty()) {
            return false;
        }
        if (!simulate) {
            ItemStack remainingCarried = carried.copy();
            remainingCarried.shrink(1);
            menu.setCarried(remainingCarried);
            menu.broadcastChanges();
        }
        return true;
    }

    private static ItemStack insertStack(IItemHandler handler, ItemStack stack, boolean simulate) {
        ItemStack remaining = stack;
        for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = handler.insertItem(slot, remaining, simulate);
        }
        return remaining;
    }
}
