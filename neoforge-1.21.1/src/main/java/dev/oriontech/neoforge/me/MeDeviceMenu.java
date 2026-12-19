package dev.oriontech.neoforge.me;

import dev.oriontech.neoforge.hatch.HatchAutomation;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import java.util.*;

/** Pattern cards use their own slots; ordinary ME hatches expose separate filter and live-buffer pages. */
public final class MeDeviceMenu extends AbstractContainerMenu implements HatchAutomation.Menu {
    private final HatchAutomation automation;
    @Override public HatchAutomation automation() { return automation; }
    @Override public boolean clickMenuButton(Player player, int id) {
        return id == HatchAutomation.BUTTON && stillValid(player) && automation.toggle();
    }
    public final BlockPos pos;public final UUID session;public final MeDeviceEntity device;
    public final MeHatches.Kind kind;
    public final CompoundTag[] views=new CompoundTag[MeBuffer.TYPES];
    public boolean online,absorb,fixed;public int selected,page;
    public MeDeviceMenu(int id,Inventory inv,RegistryFriendlyByteBuf buffer){this(id,inv,buffer.readBlockPos(),buffer.readUUID());}
    public MeDeviceMenu(int id,Inventory inv,BlockPos pos){this(id,inv,pos,UUID.randomUUID());}
    private MeDeviceMenu(int id,Inventory inv,BlockPos pos,UUID session){super(MeHatches.MENU.get(),id);this.pos=pos;this.session=session;device=inv.player.level().getBlockEntity(pos) instanceof MeDeviceEntity d?d:null;kind=device==null?MeHatches.Kind.ITEM_INPUT:device.kind();Arrays.setAll(views,i->new CompoundTag());
        automation = new HatchAutomation(device);
        addDataSlot(automation);
        if(kind==MeHatches.Kind.PATTERN){Container patterns=new SimpleContainer(18){
            @Override public ItemStack getItem(int slot){return device!=null&&device.data()!=null?device.data().patterns[slot].copy():super.getItem(slot);}
            @Override public void setItem(int slot,ItemStack stack){if(device!=null&&device.data()!=null)device.replacePattern(slot,stack,true);else super.setItem(slot,stack);}
            @Override public ItemStack removeItem(int slot,int amount){var old=getItem(slot);if(amount<1||old.isEmpty())return ItemStack.EMPTY;if(device!=null&&device.data()!=null){if(!device.replacePattern(slot,ItemStack.EMPTY,true))return ItemStack.EMPTY;return old;}return super.removeItem(slot,amount);}
        };for(int i=0;i<18;i++){final int index=i;addSlot(new Slot(patterns,i,8+(i%9)*18,27+(i/9)*24){
            @Override public int getMaxStackSize(){return 1;}
            @Override public boolean mayPlace(ItemStack stack){return device!=null&&device.data()!=null&&device.data().inputs[index].isEmpty()&&device.replacePattern(index,stack,false);}
            @Override public boolean mayPickup(Player player){return device==null||device.data()==null||device.data().inputs[index].isEmpty();}
        });}}else if(kind==MeHatches.Kind.ITEM_INPUT||kind==MeHatches.Kind.ITEM_OUTPUT){
            Container buffer=new Container(){
                public int getContainerSize(){return MeBuffer.TYPES;}
                public boolean isEmpty(){for(int i=0;i<MeBuffer.TYPES;i++)if(!getItem(i).isEmpty())return false;return true;}
                public ItemStack getItem(int slot){if(slot<0||slot>=MeBuffer.TYPES)return ItemStack.EMPTY;if(device!=null&&device.data()!=null)return device.items().getStackInSlot(slot);var view=views[slot];if(!view.contains("stored_key")||view.getLong("stored")<=0)return ItemStack.EMPTY;var key=MeKey.load(view.getCompound("stored_key"),inv.player.registryAccess());return key==null||key.isFluid()?ItemStack.EMPTY:key.item().copyWithCount((int)Math.min(view.getLong("stored"),key.item().getMaxStackSize()));}
                public ItemStack removeItem(int slot,int amount){if(device!=null&&device.data()!=null)return device.items().extractItem(slot,amount,false);var stack=getItem(slot);if(stack.isEmpty()||amount<=0)return ItemStack.EMPTY;int removed=Math.min(stack.getCount(),amount);var view=views[slot];long left=Math.max(0,view.getLong("stored")-removed);view.putLong("stored",left);if(left==0){view.remove("stored_key");view.remove("stored_name");}return stack.copyWithCount(removed);}
                public ItemStack removeItemNoUpdate(int slot){return removeItem(slot,Integer.MAX_VALUE);}
                public void setItem(int slot,ItemStack stack){}
                public int getMaxStackSize(){return 64;}
                public void setChanged(){if(device!=null)device.setChanged();}
                public boolean stillValid(Player player){return device!=null&&!device.isRemoved();}
                public void clearContent(){}
            };
            for(int i=0;i<MeBuffer.TYPES;i++){int index=i;addSlot(new Slot(buffer,i,8+(i%9)*18,25+(i/9)*18){
                @Override public boolean isActive(){return page==1;}
                @Override public boolean mayPlace(ItemStack stack){return kind==MeHatches.Kind.ITEM_INPUT&&page==1;}
                @Override public boolean mayPickup(Player player){return page==1&&hasItem();}
            });}
        }
        int invY=kind==MeHatches.Kind.PATTERN?141:157,hotbarY=kind==MeHatches.Kind.PATTERN?199:215;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,8+col*18,invY+row*18));for(int col=0;col<9;col++)addSlot(new Slot(inv,col,8+col*18,hotbarY));
    }
    @Override public boolean stillValid(Player player){return player.level().hasChunkAt(pos)&&player.level().getBlockEntity(pos)==device&&device!=null&&!device.isRemoved()&&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64;}
    @Override public void clicked(int slotId,int button,ClickType clickType,Player player){
        if(kind==MeHatches.Kind.ITEM_INPUT&&page==1&&slotId>=0&&slotId<MeBuffer.TYPES){
            if(clickType==ClickType.PICKUP&&button>=0&&button<=1&&!getCarried().isEmpty()){
                if(!player.level().isClientSide&&stillValid(player)&&device!=null&&device.data()!=null){var carried=getCarried();var offered=button==1?carried.copyWithCount(1):carried.copy();var remainder=device.items().insertItem(slotId,offered,false);int accepted=offered.getCount()-remainder.getCount();if(accepted>0)setCarried(carried.copyWithCount(carried.getCount()-accepted));}
                return;
            }
            if(clickType!=ClickType.PICKUP&&clickType!=ClickType.QUICK_MOVE)return;
        }
        super.clicked(slotId,button,clickType,player);
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        if(kind.fluid()&&page==1)return quickMoveFluid(player,index);
        if(kind==MeHatches.Kind.PATTERN&&index>=18){
            if(player.level().isClientSide||!stillValid(player)||device==null||device.data()==null)return ItemStack.EMPTY;
            var source=slots.get(index);if(!source.hasItem())return ItemStack.EMPTY;var old=source.getItem().copy();int target=-1;
            for(int i=0;i<18;i++)if(slots.get(i).mayPlace(old)){target=i;break;}
            if(target<0||!device.replacePattern(target,old.copyWithCount(1),true))return ItemStack.EMPTY;
            source.setByPlayer(old.copyWithCount(old.getCount()-1));return old;
        }
        if(kind==MeHatches.Kind.ITEM_INPUT&&page==1&&index>=MeBuffer.TYPES){
            if(player.level().isClientSide||!stillValid(player)||device==null||device.data()==null)return ItemStack.EMPTY;
            var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;var old=slot.getItem().copy();var key=MeKey.of(old);int target=0;
            if(key!=null)for(int i=0;i<MeBuffer.TYPES;i++)if(key.equals(device.data().ghosts[i])){target=i;break;}
            var remainder=device.items().insertItem(target,old,false);int accepted=old.getCount()-remainder.getCount();if(accepted<=0)return ItemStack.EMPTY;slot.setByPlayer(remainder);return old;
        }
        int bufferSlots=kind==MeHatches.Kind.PATTERN?18:kind==MeHatches.Kind.ITEM_INPUT||kind==MeHatches.Kind.ITEM_OUTPUT?MeBuffer.TYPES:0;if(bufferSlots==0)return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;var old=slot.getItem().copy();var moving=old.copy();if(index>=bufferSlots||!moveItemStackTo(moving,bufferSlots,slots.size(),true))return ItemStack.EMPTY;int moved=old.getCount()-moving.getCount();if(moved<=0)return ItemStack.EMPTY;if(kind==MeHatches.Kind.PATTERN)slot.setByPlayer(moving);else if(slot.remove(moved).getCount()!=moved)throw new IllegalStateException("ME item buffer changed during shift extraction");return old;}
    private ItemStack quickMoveFluid(Player player,int index){
        if(player.level().isClientSide||!stillValid(player)||device==null||device.data()==null||index<0||index>=slots.size())return ItemStack.EMPTY;
        var source=slots.get(index);if(!source.hasItem())return ItemStack.EMPTY;var old=source.getItem().copy();var one=old.copyWithCount(1);
        if(!FluidUtil.getFluidContained(one).orElse(FluidStack.EMPTY).isEmpty()){
            source.setByPlayer(old.copyWithCount(old.getCount()-1));var result=FluidUtil.tryEmptyContainerAndStow(one,device.fluids(),new InvWrapper(player.getInventory()),Integer.MAX_VALUE,player,true);
            if(!result.isSuccess()){source.setByPlayer(old);return ItemStack.EMPTY;}device.changed();return old;
        }
        if(old.is(Items.BUCKET)&&player instanceof net.minecraft.server.level.ServerPlayer serverPlayer){
            source.setByPlayer(old.copyWithCount(old.getCount()-1));boolean withdrawn=false;
            for(int i=0;i<MeBuffer.TYPES&&!withdrawn;i++)if(device.data().main.amount(i+MeBuffer.TYPES)>=1000)withdrawn=MeDevicePackets.withdrawFluidBucket(serverPlayer,device,i);
            if(!withdrawn){source.setByPlayer(old);return ItemStack.EMPTY;}device.changed();return old;
        }
        return ItemStack.EMPTY;
    }
}
