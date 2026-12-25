package dev.oriontech.neoforge.menu;

import dev.oriontech.neoforge.machine.*;
import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

public final class SingleMachineMenu extends AbstractContainerMenu implements dev.oriontech.neoforge.menu.FluidClearTarget.Menu {
    private final Container machineInventory;
    private final ContainerData data;
    private final BlockPos pos;
    private final SingleMachineBlockEntity machine;
    private final MachineKind kind;
    private final MachineLayout layout;
    public SingleMachineMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){
        this(id,inventory,buffer.readBlockPos(),buffer.isReadable()?buffer.readEnum(MachineKind.class):null);
    }
    private SingleMachineMenu(int id,Inventory inventory,BlockPos pos,MachineKind syncedKind){
        this(id,inventory,pos,inventory.player.level().getBlockEntity(pos),syncedKind);
    }
    public SingleMachineMenu(int id,Inventory inventory,BlockPos pos,BlockEntity blockEntity){
        this(id,inventory,pos,blockEntity,null);
    }
    private SingleMachineMenu(int id,Inventory inventory,BlockPos pos,BlockEntity blockEntity,MachineKind syncedKind){
        super(ModMenus.SINGLE_MACHINE.get(),id);
        this.pos=pos;
        // The menu can arrive before the block update. Its slot counts must match the server immediately.
        machine=blockEntity instanceof SingleMachineBlockEntity single && (syncedKind==null||single.kind()==syncedKind)?single:null;
        kind=syncedKind!=null?syncedKind:machine!=null?machine.kind():inventory.player.level().getBlockState(pos).getBlock() instanceof SingleMachineBlock block?block.kind():MachineKind.BENDER;
        layout=new MachineLayout(kind);
        boolean remote=inventory.player.level().isClientSide;
        machineInventory=machine==null||remote?new SimpleContainer(kind.itemSlots()):machine;
        data=machine==null||remote?new SimpleContainerData(6+kind.fluidSlots()*2):new MachineData(machine);
        for(int i=0;i<kind.itemSlots();i++){
            final boolean input=i<kind.itemInputs();var point=layout.item(i);
            addSlot(new Slot(machineInventory,i,point.x(),point.y()){
                @Override public boolean mayPlace(ItemStack stack){return input&&(kind.acceptsUnassignedItems()||ProcessingRecipes.accepts(kind,getContainerSlot(),stack,remote,inventory.player.level().getRecipeManager()));}
            });
        }
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,col+row*9+9,8+col*18,layout.inventoryY()+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,8+col*18,layout.hotbarY()));
        addDataSlots(data);
    }
    public boolean hasModule(){return machine!=null && machine.module()!=null;}
    public MachineKind kind(){return kind;}
    public SingleMachineBlockEntity machine(){return machine;}
    public MachineLayout layout(){return layout;}
    public FluidStack fluid(int tank){
        if(tank<0||tank>=kind.fluidSlots())return FluidStack.EMPTY;
        var fluid=BuiltInRegistries.FLUID.byId(data.get(6+tank*2)&0xFFFF);
        return fluid==null||fluid==net.minecraft.world.level.material.Fluids.EMPTY||data.get(7+tank*2)<=0?FluidStack.EMPTY:new FluidStack(fluid,data.get(7+tank*2));
    }
    @Override public boolean clickMenuButton(Player player,int id){
        if(machine==null||player.containerMenu!=this||!stillValid(player))return false;
        if(id==200 && hasModule() && player instanceof net.minecraft.server.level.ServerPlayer server){
            dev.oriontech.neoforge.me.module.ModuleMenu.open(server,pos);return true;
        }
        if(id>=100&&id<100+kind.fluidSlots()){
            if(player.level().isClientSide)return true;
            boolean changed=dev.oriontech.neoforge.tank.FluidTankItemTransfer.interact(this,player,machine.fluids().view(id-100));
            broadcastChanges();return changed;
        }
        if(id<0||id>machine.physicalTier().ordinal())return false;
        machine.selectTier(id-machine.selectedTier());return true;
    }
    public int progress(){return data.get(0);}public int duration(){return data.get(1);}
    public int selectedTier(){return data.get(2);}public int status(){return data.get(3);}
    public int maximumTier(){return data.get(4);}public int energyFe(){return data.get(5);}
    public int energyCapacityFe(){return (int)PowerTier.values()[Math.clamp(maximumTier(),0,PowerTier.values().length-1)].capacity();}
    public String selectedTierLabel(){return PowerTier.values()[Math.clamp(selectedTier(),0,PowerTier.values().length-1)].label();}
    @Override public boolean stillValid(Player player){
        return machine!=null&&!machine.isRemoved()&&player.level().getBlockEntity(pos)==machine
                &&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        var stack=slot.getItem();var original=stack.copy();
        if(index<kind.itemSlots()){
            if(!moveItemStackTo(stack,kind.itemSlots(),slots.size(),true))return ItemStack.EMPTY;
        }else if(!moveItemStackTo(stack,0,kind.itemInputs(),false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return original;
    }
    private static final class MachineData implements ContainerData {
        private final SingleMachineBlockEntity machine;
        MachineData(SingleMachineBlockEntity machine){this.machine=machine;}
        @Override public int get(int index){
            if(index>=6&&index<getCount()){
                var fluid=machine.fluids().getFluidInTank((index-6)/2);
                return index%2==0?BuiltInRegistries.FLUID.getId(fluid.getFluid()):fluid.getAmount();
            }
            return switch(index){case 0->machine.progress();case 1->machine.effectiveDuration();case 2->machine.selectedTier();case 3->machine.controls!=null && machine.controls.paused && !dev.oriontech.neoforge.tool.MachineWorkControl.manual(machine)?8:machine.status();case 4->machine.physicalTier().ordinal();case 5->(int)machine.energy();default->0;};
        }
        @Override public void set(int index,int value){}
        @Override public int getCount(){return 6+machine.kind().fluidSlots()*2;}
    }
    @Override public FluidClearTarget fluidClearTarget(int slot){return machine!=null&&!machine.isRemoved()&&slot>=0&&slot<kind.fluidSlots()?FluidClearTarget.tank(machine,machine.fluids().view(slot)):null;}
}

