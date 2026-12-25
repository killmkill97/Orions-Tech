package dev.oriontech.neoforge.pressure;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class PressureMenu extends AbstractContainerMenu {
    private final ContainerData data;
    private final PressureHatch.Entity hatch;

    public PressureMenu(int id,PressureHatch.Entity hatch) {
        super(Pressure.MENU.get(),id);
        this.hatch=hatch;
        data=hatch==null?new SimpleContainerData(4):new ContainerData() {
            @Override public int get(int index) {
                int value=index<2?hatch.stored():hatch.rating();
                return (value>>>((index&1)*16))&65535;
            }
            @Override public void set(int index,int value) {}
            @Override public int getCount() { return 4; }
        };
        addDataSlots(data);
    }
    private int value(int slot) { return (data.get(slot)&65535) | (data.get(slot+1)<<16); }
    public int stored() { return value(0); }
    public int rating() { return value(2); }
    @Override public boolean stillValid(Player player) {
        return hatch==null || !hatch.isRemoved() && player.canInteractWithBlock(hatch.getBlockPos(),4.0);
    }
    @Override public ItemStack quickMoveStack(Player player,int index) { return ItemStack.EMPTY; }
}
