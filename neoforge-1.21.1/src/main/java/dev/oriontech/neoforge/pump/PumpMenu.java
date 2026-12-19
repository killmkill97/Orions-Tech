package dev.oriontech.neoforge.pump;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class PumpMenu extends AbstractContainerMenu implements dev.oriontech.neoforge.menu.FluidClearTarget.Menu {
    private final BlockPos pos;private final Pump.Entity pump;private final ContainerData data;
    public PumpMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos());}
    public PumpMenu(int id,Inventory inventory,BlockPos pos){
        super(ModMenus.PUMP.get(),id);this.pos=pos;pump=inventory.player.level().getBlockEntity(pos) instanceof Pump.Entity be?be:null;
        data=inventory.player.level().isClientSide||pump==null?new SimpleContainerData(2):new ContainerData(){public int get(int i){return i==0?pump.fluid().getAmount():BuiltInRegistries.FLUID.getId(pump.fluid().getFluid());}public void set(int i,int v){}public int getCount(){return 2;}};
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,9+row*9+col,8+col*18,95+row*18));for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,8+col*18,153));addDataSlots(data);
    }
    public FluidStack fluid(){var fluid=BuiltInRegistries.FLUID.byId(data.get(1));return fluid==null||fluid==Fluids.EMPTY||data.get(0)==0?FluidStack.EMPTY:new FluidStack(fluid,data.get(0));}
    @Override public boolean stillValid(Player player){return player.level().getBlockEntity(pos) instanceof Pump.Entity&&(player.level().isClientSide||player.level().getBlockEntity(pos)==pump)&&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
    @Override public boolean clickMenuButton(Player player,int id){if(id!=0||pump==null||!stillValid(player))return false;if(player.level().isClientSide)return true;boolean changed=dev.oriontech.neoforge.tank.FluidTankItemTransfer.interact(this,player,pump.output);broadcastChanges();return changed;}
    @Override public ItemStack quickMoveStack(Player player,int index){if(index<0||index>=36)return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;var stack=slot.getItem();var result=stack.copy();if(!moveItemStackTo(stack,index<27?27:0,index<27?36:27,false))return ItemStack.EMPTY;if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return result;}
    @Override public dev.oriontech.neoforge.menu.FluidClearTarget fluidClearTarget(int slot){return slot==0&&pump!=null&&!pump.isRemoved()?dev.oriontech.neoforge.menu.FluidClearTarget.tank(pump,pump.output):null;}
}
