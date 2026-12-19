package dev.oriontech.neoforge.coke;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.TagParser;
import java.util.Objects;

/** GUI 복사본이 런타임의 슬롯 변경을 덮어쓰지 않도록 슬롯별 저장값을 비교한다. */
public final class CokeOvenInventory extends SimpleContainer implements dev.oriontech.neoforge.filter.FilterInventory {
    @Override public net.minecraft.world.level.block.entity.BlockEntity filterOwner(){return controller;}
    private final ApiMachineControllerBlockEntity controller;
    private final String[] snapshots=new String[2];
    private boolean loading;
    public CokeOvenInventory(ApiMachineControllerBlockEntity controller) { super(2);this.controller=controller;refresh(); }
    public static ItemStack read(ApiMachineControllerBlockEntity controller,int slot) {
        var value=controller.getVariable("coke_inventory_"+slot);
        if(value instanceof String text&&!text.isBlank())try{return ItemStack.parseOptional(controller.getLevel().registryAccess(),TagParser.parseTag(text));}catch(Exception ignored){}
        return ItemStack.EMPTY;
    }
    public static void write(ApiMachineControllerBlockEntity controller,int slot,ItemStack stack) {
        controller.setVariable("coke_inventory_"+slot,stack.isEmpty()?"":stack.save(controller.getLevel().registryAccess()).toString());
    }
    private String encode(ItemStack stack) { return stack.isEmpty()?"":stack.save(controller.getLevel().registryAccess()).toString(); }
    public void refresh() {
        loading=true;
        for(int slot=0;slot<2;slot++) {super.setItem(slot,read(controller,slot));snapshots[slot]=encode(super.getItem(slot));}
        loading=false;
    }
    @Override public void setChanged() {
        super.setChanged();if(loading||controller==null)return;
        for(int slot=0;slot<2;slot++){String value=encode(getItem(slot));if(!Objects.equals(value,snapshots[slot])){write(controller,slot,getItem(slot));snapshots[slot]=value;}}
    }
}
