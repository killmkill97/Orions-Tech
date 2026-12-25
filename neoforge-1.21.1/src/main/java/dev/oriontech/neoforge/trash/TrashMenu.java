package dev.oriontech.neoforge.trash;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public final class TrashMenu extends AbstractContainerMenu {
    public static final int CLEAR_FILTERS = 2;
    private final BlockPos pos;
    private final TrashCan.Entity trash;
    private final SimpleContainer ghosts=new SimpleContainer(9);
    private final ContainerData data;
    public TrashMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos());}
    public TrashMenu(int id,Inventory inventory,BlockPos pos){
        super(ModMenus.TRASH_CAN.get(),id);this.pos=pos;
        trash=inventory.player.level().getBlockEntity(pos) instanceof TrashCan.Entity be?be:null;
        data=inventory.player.level().isClientSide||trash==null?new SimpleContainerData(2):new ContainerData(){
            public int get(int index){return (index==0?trash.filters.itemWhitelist:trash.filters.fluidWhitelist)?1:0;}
            public void set(int index,int value){}public int getCount(){return 2;}
        };
        for(int i=0;i<9;i++){
            if(trash!=null)ghosts.setItem(i,trash.filters.items.get(i).copy());
            addSlot(new Slot(ghosts,i,8+i*18,44){@Override public boolean mayPlace(ItemStack stack){return false;}@Override public boolean mayPickup(Player player){return false;}@Override public int getMaxStackSize(){return 1;}});
        }
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,9+row*9+col,8+col*18,144+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,8+col*18,202));addDataSlots(data);
    }
    public boolean whitelist(boolean fluid){return data.get(fluid?1:0)!=0;}
    public FluidStack fluid(int slot){return trash==null||slot<0||slot>=9?FluidStack.EMPTY:trash.filters.fluids.get(slot);}
    @Override public boolean stillValid(Player player){return player.level().getBlockState(pos).getBlock()==TrashCan.BLOCK.get()&&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64&&(player.level().isClientSide||player.level().getBlockEntity(pos)==trash&&trash!=null&&!trash.isRemoved());}
    public void filter(Player player,int slot,ItemStack item,FluidStack fluid){
        if(player.isSpectator()||player.level().isClientSide||slot<0||slot>=18||!stillValid(player))return;
        if(slot<9){trash.filters.item(slot,item);ghosts.setItem(slot,trash.filters.items.get(slot).copy());}
        else trash.filters.fluid(slot-9,fluid);
        trash.changed();broadcastChanges();
    }
    @Override public void clicked(int slot,int button,ClickType type,Player player){if(slot>=0&&slot<9){if(type==ClickType.PICKUP)filter(player,slot,button==1?ItemStack.EMPTY:getCarried(),FluidStack.EMPTY);return;}super.clicked(slot,button,type,player);}
    @Override public boolean clickMenuButton(Player player, int id) {
        if (player.level().isClientSide || !stillValid(player) || player.isSpectator()) return false;
        switch (id) {
            case 0 -> trash.filters.itemWhitelist = !trash.filters.itemWhitelist;
            case 1 -> trash.filters.fluidWhitelist = !trash.filters.fluidWhitelist;
            case CLEAR_FILTERS -> {
                java.util.Collections.fill(trash.filters.items, ItemStack.EMPTY);
                java.util.Collections.fill(trash.filters.fluids, FluidStack.EMPTY);
                ghosts.clearContent();
            }
            default -> { return false; }
        }
        trash.changed();
        broadcastChanges();
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){if(index<9||index>=slots.size())return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;var stack=slot.getItem();var copy=stack.copy();if(!moveItemStackTo(stack,index<36?36:9,index<36?45:36,false))return ItemStack.EMPTY;if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;}
}
