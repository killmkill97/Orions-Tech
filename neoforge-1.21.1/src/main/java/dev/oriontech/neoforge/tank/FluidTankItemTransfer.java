package dev.oriontech.neoforge.tank;

import dev.oriontech.neoforge.registry.ModTanks;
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
            if (content.isEmpty()) carried.remove(ModTanks.CONTENT.get());
            else carried.set(ModTanks.CONTENT.get(), SimpleFluidContent.copyOf(content));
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
