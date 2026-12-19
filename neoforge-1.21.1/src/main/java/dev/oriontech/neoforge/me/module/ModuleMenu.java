package dev.oriontech.neoforge.me.module;

import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class ModuleMenu extends AbstractContainerMenu {
    private final MachineModule module;
    private final Inventory owner;
    private final BlockPos pos;
    private final SimpleContainerData status=new SimpleContainerData(1+MachineModule.SLOTS);
    private long shownRevision=-1;
    public ModuleMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){ this(id,inv,buf.readBlockPos()); }
    public ModuleMenu(int id,Inventory inv,BlockPos pos){
        super(ModMenus.MACHINE_MODULE.get(),id);
        this.pos=pos;owner=inv;
        module=inv.player.level().getBlockEntity(pos) instanceof SingleMachineBlockEntity machine?machine.module():null;
        var container=inv.player.level().isClientSide || module==null ? new SimpleContainer(MachineModule.SLOTS) : new SimpleContainer(MachineModule.SLOTS){
            @Override public ItemStack getItem(int index){return module.pattern(index);}
            @Override public void setItem(int index,ItemStack stack){module.pattern(index,stack);}
            @Override public ItemStack removeItem(int index,int count){
                if(count<1 || !module.editable(index))return ItemStack.EMPTY;
                var old=getItem(index);
                setItem(index,ItemStack.EMPTY);
                return old;
            }
            @Override public ItemStack removeItemNoUpdate(int index){return removeItem(index,1);}
        };
        for(int i=0;i<MachineModule.SLOTS;i++) addSlot(new Slot(container,i,8+18*(i%9),18+18*(i/9)){
            @Override public int getMaxStackSize(){return 1;}
            @Override public boolean mayPickup(Player player){
                return !(player instanceof ServerPlayer server) || module!=null && module.editable(getContainerSlot())
                        && dev.oriontech.neoforge.voidstorage.StorageWireSafety.canCarry(server,getItem());
            }
            @Override public boolean mayPlace(ItemStack stack){
                return owner.player.level().isClientSide || module!=null && module.accepts(getContainerSlot(),stack);
            }
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,col+row*9+9,8+18*col,110+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,8+18*col,168));
        addDataSlots(status);
    }
    public static void open(ServerPlayer player,BlockPos pos){
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new ModuleMenu(id,inv,pos),Component.translatable("item.orionstech.me_integration_module")),buf->buf.writeBlockPos(pos));
    }
    @Override public boolean stillValid(Player player){
        return module!=null && player.level().getBlockEntity(pos)==module.machine && module.machine.module()==module
            && !module.machine.isRemoved() && player.distanceToSqr(pos.getCenter())<=64;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0 || index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);var stack=slot.getItem();
        if(stack.isEmpty())return ItemStack.EMPTY;
        var old=stack.copy();
        if(index<MachineModule.SLOTS){
            if(!moveItemStackTo(stack,MachineModule.SLOTS,slots.size(),true))return ItemStack.EMPTY;
        }else if(!moveItemStackTo(stack,0,MachineModule.SLOTS,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(player,stack);
        return old;
    }
    public int flags(){return status.get(0);}
    public int issue(int index){return status.get(1+index);}

    @Override public void broadcastChanges(){
        if(owner.player instanceof ServerPlayer && stillValid(owner.player)){
            int flags=(module.network().active()?1:0)|(module.working()?2:0)|(module.queued()?4:0)|(module.returning()?8:0);
            status.set(0,flags);
            long revision=module.revision();
            if(shownRevision!=revision){
                for(int i=0;i<MachineModule.SLOTS;i++){
                    int issue=0;
                    var pattern=module.pattern(i);
                    if(!pattern.isEmpty()){
                        if(module.network().conflictingBinding(pattern) || module.ambiguous(i))issue=2;
                        else if(module.recipe(i)==null)issue=1;
                    }
                    status.set(i+1,issue);
                }
                shownRevision=revision;
            }
        }
        super.broadcastChanges();
    }
}
