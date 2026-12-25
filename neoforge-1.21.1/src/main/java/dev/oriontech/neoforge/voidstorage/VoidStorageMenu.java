package dev.oriontech.neoforge.voidstorage;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** No storage Slot objects: vanilla synchronizes only the 36 player inventory slots and carried stack. */
public final class VoidStorageMenu extends AbstractContainerMenu {
    public final BlockPos pos;public final UUID session;
    public final StorageViewClient view=new StorageViewClient();
    private final VoidStorage.Entity block;
    private final StorageViewSync sync=new StorageViewSync();
    private long epoch;private int row;private long actionTick=Long.MIN_VALUE;private int actions;
    public VoidStorageMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos(),buffer.readUUID());}
    public VoidStorageMenu(int id,Inventory inventory,BlockPos pos,UUID session){
        super(ModMenus.VOID_STORAGE.get(),id);this.pos=pos.immutable();this.session=session;
        block=inventory.player.level().getBlockEntity(pos) instanceof VoidStorage.Entity be?be:null;
        for(int r=0;r<3;r++)for(int c=0;c<9;c++)addSlot(new Slot(inventory,9+r*9+c,35+c*18,218+r*18));
        for(int c=0;c<9;c++)addSlot(new Slot(inventory,c,35+c*18,276));
    }
    @Override public boolean stillValid(Player player){return player.distanceToSqr(pos.getCenter())<64&&player.level().getBlockState(pos).is(VoidStorage.BLOCK.get())&&(player.level().isClientSide||block!=null&&!block.isRemoved()&&player.level().getBlockEntity(pos)==block&&block.inventory()!=null);}
    public void page(ServerPlayer player,long requested,int requestedRow){if(!stillValid(player)||requested<=epoch||requested>epoch+1_000_000||requestedRow<0||requestedRow>90)return;epoch=requested;row=requestedRow;sync.reset();}
    @Override public void broadcastChanges(){super.broadcastChanges();if(block!=null&&block.getLevel() instanceof net.minecraft.server.level.ServerLevel level){
        // The menu owns the viewer; no scan over all server players or all 1200 slots.
        if(viewer!=null&&viewer.containerMenu==this&&stillValid(viewer))sync.send(viewer,this,block.inventory(),epoch,row,level.getGameTime());
    }}
    private ServerPlayer viewer;
    public void viewer(ServerPlayer player){viewer=player;}
    public void action(ServerPlayer player,long requested,int requestedRow,int relative,int button,boolean shift,long keyVersion){
        if(player.isSpectator()||!stillValid(player)||requested!=epoch||requestedRow!=row||relative<0||relative>=120||(button!=0&&button!=1))return;
        long tick=player.level().getGameTime();if(tick!=actionTick){actionTick=tick;actions=0;}if(++actions>8)return;
        var inv=block.inventory();int slot=row*12+relative;
        synchronized(inv){
            if(inv.keyVersion(slot)!=keyVersion||inv.quarantined(slot))return;
            var carried=getCarried();
            if(!carried.isEmpty()){
                int wanted=button==1?1:carried.getCount();long accepted=inv.insert(slot,carried,wanted,false);
                if(accepted>0){var remainder=carried.copy();remainder.shrink((int)accepted);setCarried(remainder);}return;
            }
            var key=inv.key(slot);if(key.isEmpty())return;
            int n=Math.min(inv.count(slot),key.getMaxStackSize());if(button==1)n=(n+1)/2;
            var take=key.copyWithCount(n);
            if(!StorageWireSafety.canCarry(player,take)){player.displayClientMessage(Component.translatable("message.orionstech.storage.too_large"),false);return;}
            if(shift){var rest=take.copy();player.getInventory().add(rest);int moved=n-rest.getCount();if(moved>0)inv.extract(slot,moved,false);}
            else{inv.extract(slot,n,false);setCarried(take);}
        }
        broadcastChanges();
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(player.level().isClientSide||index<0||index>=slots.size()||!stillValid(player))return ItemStack.EMPTY;
        var slot=slots.get(index);var stack=slot.getItem();if(stack.isEmpty())return ItemStack.EMPTY;
        var copy=stack.copy();long inserted=block.inventory().insertAnywhere(stack,stack.getCount(),false);
        if(inserted<=0)return ItemStack.EMPTY;var rest=stack.copy();rest.shrink((int)inserted);slot.setByPlayer(rest);return copy;
    }
}
