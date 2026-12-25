package dev.oriontech.neoforge.tank;

import dev.oriontech.neoforge.registry.ModTanks;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Fluid tank items move fluid without being replaced by a bucket by generic container handlers. */
public final class FluidTankItemTransfer {
    private FluidTankItemTransfer() {}

    public static boolean isTankItem(ItemStack stack) {
        return FluidTankBlock.itemCapacity(stack) > 0;
    }

    public static FluidStack contents(ItemStack stack) {
        return isTankItem(stack) ? stack.getOrDefault(ModTanks.CONTENT.get(), SimpleFluidContent.EMPTY).copy() : FluidStack.EMPTY;
    }

    /** Supply a recipe from portable tanks only. Reserve space for a split tank before filling. */
    public static void supply(Inventory inventory, IFluidHandler target, FluidStack fluid, int remaining) {
        for (int i = 0; i < inventory.items.size() && remaining > 0; i++) {
            var tanks = inventory.items.get(i);
            var content = contents(tanks);
            if (content.isEmpty() || !FluidStack.isSameFluidSameComponents(content, fluid)) continue;
            while (!tanks.isEmpty() && remaining > 0) {
                var offer = content.copyWithAmount(Math.min(remaining, content.getAmount()));
                int accepted = target.fill(offer, IFluidHandler.FluidAction.SIMULATE);
                if (accepted <= 0) return;
                var result = tanks.copyWithCount(1);
                setContents(result, content.copyWithAmount(content.getAmount() - accepted));
                int destination = i;
                if (tanks.getCount() > 1) {
                    destination = inventory.getSlotWithRemainingSpace(result);
                    if (destination < 0) destination = inventory.getFreeSlot();
                    if (destination < 0) break;
                }
                int moved = target.fill(offer.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
                if (moved <= 0) return;
                if (moved != accepted) setContents(result, content.copyWithAmount(content.getAmount() - moved));
                remaining -= moved;
                if (destination == i) {
                    inventory.setItem(i, result);
                    break;
                }
                tanks.shrink(1);
                inventory.placeItemBackInInventory(result);
            }
        }
    }

    private static void setContents(ItemStack tank, FluidStack content) {
        if (content.isEmpty()) tank.remove(ModTanks.CONTENT.get());
        else tank.set(ModTanks.CONTENT.get(), SimpleFluidContent.copyOf(content));
    }

    public static boolean transfer(ItemStack carried, IFluidHandler target) {
        return transfer(carried,target,false);
    }

    public static boolean transfer(ItemStack carried,IFluidHandler target,boolean extractOnly) {
        return transfer(carried, target, extractOnly, IFluidHandler.FluidAction.EXECUTE);
    }

    private static boolean transfer(ItemStack carried, IFluidHandler target, boolean extractOnly, IFluidHandler.FluidAction action) {
        if (!isTankItem(carried) || carried.getCount() != 1 || target == null) return false;

        FluidStack content = carried.getOrDefault(ModTanks.CONTENT.get(), SimpleFluidContent.EMPTY).copy();
        boolean full=false;
        for(int i=0;i<target.getTanks();i++)if(target.getTankCapacity(i)>0&&target.getFluidInTank(i).getAmount()>=target.getTankCapacity(i)){full=true;break;}
        if (!extractOnly&&!full&&!content.isEmpty()) {
            int offered = target.fill(content, IFluidHandler.FluidAction.SIMULATE);
            if (offered <= 0) return false;
            int moved = action.simulate() ? offered : Math.min(content.getAmount(), target.fill(content.copyWithAmount(offered), action));
            if (moved <= 0) return false;
            content.shrink(moved);
            setContents(carried, content);
            return true;
        }

        int room=FluidTankBlock.itemCapacity(carried)-content.getAmount();
        if(room<=0)return false;
        FluidStack simulated = content.isEmpty()?target.drain(room, IFluidHandler.FluidAction.SIMULATE):target.drain(content.copyWithAmount(room),IFluidHandler.FluidAction.SIMULATE);
        if (simulated.isEmpty()) return false;
        if(!content.isEmpty()&&!FluidStack.isSameFluidSameComponents(content,simulated))return false;
        FluidStack drained = action.simulate() ? simulated : target.drain(simulated, action);
        if (drained.isEmpty()) return false;
        if(content.isEmpty())content=drained;else content.grow(drained.getAmount());
        carried.set(ModTanks.CONTENT.get(), SimpleFluidContent.copyOf(content));
        return true;
    }

    /** 묶음은 한 개만 바꾸고, 결과를 돌려줄 자리가 없으면 유체를 옮기지 않는다. */
    public static boolean transferCarried(AbstractContainerMenu menu, Player player, IFluidHandler target, boolean extractOnly) {
        ItemStack carried = menu.getCarried();
        if (carried.getCount() <= 1) return transfer(carried, target, extractOnly);
        var inventory = player.getInventory();
        if (inventory.getFreeSlot() < 0) {
            ItemStack preview = carried.copyWithCount(1);
            if (!transfer(preview, target, extractOnly, IFluidHandler.FluidAction.SIMULATE)
                    || inventory.getSlotWithRemainingSpace(preview) < 0) return false;
        }
        ItemStack result = carried.copyWithCount(1);
        if (!transfer(result, target, extractOnly)) return false;
        carried.shrink(1);
        inventory.placeItemBackInInventory(result);
        return true;
    }

    /** Route tank items through the component-safe path; leave all other containers to Kmutliblock. */
    public static boolean interact(AbstractContainerMenu menu, Player player, IFluidHandler target) {
        ItemStack carried = menu.getCarried();
        if (isTankItem(carried)) return transferCarried(menu, player, target, false);
        return dev.kmutliblock.menu.MenuFluidTransfer.interactCarried(menu, player, target);
    }
}
