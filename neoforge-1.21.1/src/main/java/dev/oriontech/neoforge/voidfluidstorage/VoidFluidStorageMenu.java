package dev.oriontech.neoforge.voidfluidstorage;

import dev.oriontech.neoforge.registry.ModMenus;
import dev.oriontech.neoforge.voidstorage.StorageWireSafety;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import java.util.*;

/** Visible fluid entries are custom synchronized; vanilla slots contain only the player inventory. */
public final class VoidFluidStorageMenu extends AbstractContainerMenu {
    public final BlockPos pos;public final UUID session;
    public final FluidStorageViewClient view=new FluidStorageViewClient();
    private final VoidFluidStorage.Entity block;
    private final FluidStorageViewSync sync=new FluidStorageViewSync();
    private long epoch,actionTick=Long.MIN_VALUE;private int row,actions;
    private ServerPlayer viewer;
    public VoidFluidStorageMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos(),buffer.readUUID());}
    public VoidFluidStorageMenu(int id,Inventory inventory,BlockPos pos,UUID session){
        super(ModMenus.VOID_FLUID_STORAGE.get(),id);this.pos=pos.immutable();this.session=session;
        block=inventory.player.level().getBlockEntity(pos) instanceof VoidFluidStorage.Entity be?be:null;
        for(int r=0;r<3;r++)for(int c=0;c<9;c++)addSlot(new Slot(inventory,9+r*9+c,35+c*18,218+r*18));
        for(int c=0;c<9;c++)addSlot(new Slot(inventory,c,35+c*18,276));
    }
    @Override public boolean stillValid(Player player){return player.distanceToSqr(pos.getCenter())<64&&player.level().getBlockState(pos).is(VoidFluidStorage.BLOCK.get())&&(player.level().isClientSide||block!=null&&!block.isRemoved()&&player.level().getBlockEntity(pos)==block&&block.inventory()!=null);}
    public void page(ServerPlayer player,long requested,int requestedRow){if(!stillValid(player)||requested<=epoch||requested>epoch+1_000_000||requestedRow<0||requestedRow>20)return;epoch=requested;row=requestedRow;sync.reset();}
    public void viewer(ServerPlayer player){viewer=player;}
    @Override public void broadcastChanges(){super.broadcastChanges();if(viewer!=null&&viewer.containerMenu==this&&stillValid(viewer))sync.send(viewer,this,block.inventory(),epoch,row,viewer.level().getGameTime());}
    public void action(ServerPlayer player,long requested,int requestedRow,int relative,int button,boolean shift,long keyVersion){
        if(player.isSpectator()||!stillValid(player)||requested!=epoch||requestedRow!=row||relative<0||relative>=120||(button!=0&&button!=1))return;
        long tick=player.level().getGameTime();if(tick!=actionTick){actionTick=tick;actions=0;}if(++actions>8)return;
        var inv=block.inventory();int slot=row*12+relative;
        synchronized(inv){
            if(inv.keyVersion(slot)!=keyVersion||inv.quarantined(slot))return;
            var carried=getCarried();if(carried.isEmpty())return;
            var container=FluidUtil.getFluidHandler(carried.copyWithCount(1)).orElse(null);if(container==null)return;
            var target=new VoidFluidHandler(()->inv,slot);
            boolean extraction=shift&&button==1;
            var contained=container.drain(Integer.MAX_VALUE,FluidAction.SIMULATE);
            if(!extraction&&!contained.isEmpty()){
                int room=target.fill(contained,FluidAction.SIMULATE);
                if(room>0){
                    var drained=container.drain(contained.copyWithAmount(room),FluidAction.EXECUTE);
                    if(drained.isEmpty()||drained.getAmount()>room||!FluidStack.isSameFluidSameComponents(contained,drained))return;
                    var result=container.getContainer();if(!canReturn(player,carried,result))return;
                    // Only our private copied container was touched before this authoritative commit.
                    if(target.fill(drained,FluidAction.EXECUTE)!=drained.getAmount())throw new IllegalStateException("Void fluid insertion changed within transaction");
                    returnContainer(player,carried,result);broadcastChanges();return;
                }
            }
            var offered=target.drain(Integer.MAX_VALUE,FluidAction.SIMULATE);if(offered.isEmpty())return;
            int accepted=container.fill(offered,FluidAction.SIMULATE);if(accepted<=0||accepted>offered.getAmount())return;
            int filled=container.fill(offered.copyWithAmount(accepted),FluidAction.EXECUTE);if(filled<=0||filled>accepted||filled>offered.getAmount())return;
            var result=container.getContainer();if(!canReturn(player,carried,result))return;
            var removed=target.drain(offered.copyWithAmount(filled),FluidAction.EXECUTE);
            if(removed.getAmount()!=filled)throw new IllegalStateException("Void fluid extraction changed within transaction");
            returnContainer(player,carried,result);
        }
        broadcastChanges();
    }
    private boolean canReturn(ServerPlayer player,ItemStack carried,ItemStack result){
        if(!StorageWireSafety.canCarry(player,result)){player.displayClientMessage(Component.translatable("message.orionstech.storage.too_large"),false);return false;}
        return carried.getCount()==1||result.isEmpty()||ItemHandlerHelper.insertItemStacked(new InvWrapper(player.getInventory()),result,true).isEmpty();
    }
    private void returnContainer(ServerPlayer player,ItemStack carried,ItemStack result){
        if(carried.getCount()==1)setCarried(result);
        else{if(!result.isEmpty())ItemHandlerHelper.insertItemStacked(new InvWrapper(player.getInventory()),result,false);var remaining=carried.copy();remaining.shrink(1);setCarried(remaining);}
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        var stack=slot.getItem();var copy=stack.copy();
        if(!moveItemStackTo(stack,index<27?27:0,index<27?36:27,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return copy;
    }
}
