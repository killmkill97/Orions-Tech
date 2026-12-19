package dev.oriontech.neoforge.coke;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class CokeOvenMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final Container inventory;
    private final ContainerData data;
    public CokeOvenMenu(int id,Inventory player,RegistryFriendlyByteBuf buffer){this(id,player,buffer.readBlockPos());}
    public CokeOvenMenu(int id,Inventory player,BlockPos pos){
        super(ModMenus.COKE_OVEN.get(),id);this.pos=pos;
        var c=player.player.level().getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity controller?controller:null;
        boolean server=c!=null&&!player.player.level().isClientSide;
        inventory=server?new CokeOvenInventory(c):new SimpleContainer(2);
        addSlot(new Slot(inventory,0,26,49){@Override public boolean mayPlace(ItemStack stack){return CokeRecipe.find(stack)!=null;}});
        addSlot(new Slot(inventory,1,176,49){@Override public boolean mayPlace(ItemStack stack){return false;}});
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(player,9+row*9+col,38+col*18,143+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(player,col,38+col*18,201));
        data=server?new ContainerData(){
            private long tick=Long.MIN_VALUE;private int[] cached=new int[7];
            private void update(){if(tick==c.getLevel().getGameTime())return;tick=c.getLevel().getGameTime();
                var recipe=CokeOvenRuntime.committed(c)?CokeOvenRuntime.batch(c):CokeRecipe.find(CokeOvenInventory.read(c,0));
                int divisor=recipe==null?1:CokeOvenRuntime.BASE_TIME/recipe.ticks;
                long stored=0;for(var hatch:CokeOvenRuntime.fluidOutputs(c))for(int tank=0;tank<hatch.getTanks();tank++)if(hatch.getFluidInTank(tank).is(ModPetroleum.COAL_TAR.fluid().get()))stored+=hatch.getFluidInTank(tank).getAmount();
                cached=new int[]{c.isFormed()?1:0,c.processProgress()/divisor,CokeOvenRuntime.committed(c)&&recipe!=null?recipe.ticks:0,CokeOvenRuntime.status(c),(int)stored,(int)(stored>>>16),recipe==null?0:recipe.fluidAmount};
            }
            @Override public int get(int index){update();return cached[index];}@Override public void set(int index,int value){}@Override public int getCount(){return 7;}
        }:new SimpleContainerData(7);addDataSlots(data);
    }
    public boolean formed(){return data.get(0)!=0;}public int progress(){return data.get(1);}public int duration(){return data.get(2);}public int status(){return data.get(3);}
    public long fluidAmount(){return (data.get(4)&0xFFFFL)|((data.get(5)&0xFFFFL)<<16);}public int batchFluid(){return data.get(6);}
    @Override public void broadcastChanges(){if(inventory instanceof CokeOvenInventory real)real.refresh();super.broadcastChanges();}
    @Override public boolean stillValid(Player player){return player.level().getBlockState(pos).is(ModBlocks.COKE_OVEN_CONTROLLER.get())&&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size()||!slots.get(index).hasItem())return ItemStack.EMPTY;
        var slot=slots.get(index);var stack=slot.getItem();var original=stack.copy();
        if(index<2){if(!moveItemStackTo(stack,2,38,true))return ItemStack.EMPTY;}
        else if(CokeRecipe.find(stack)==null||!moveItemStackTo(stack,0,1,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return original;
    }
}
