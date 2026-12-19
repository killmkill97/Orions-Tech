package dev.oriontech.neoforge.distillation;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** 관찰·전압 설정만 제공한다. 플레이어/컨트롤러 아이템·유체 슬롯은 없다. */
public final class TowerMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final ApiMachineControllerBlockEntity controller;
    private final ContainerData data;
    public static final int MODE_BUTTON=16;
    private static final int FIRST_OUTPUT=13, DATA_COUNT=FIRST_OUTPUT+12;
    public TowerMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos());}
    public TowerMenu(int id,Inventory inventory,BlockPos pos){
        super(ModMenus.TOWER.get(),id);this.pos=pos;
        controller=inventory.player.level().getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity c?c:null;
        data=controller!=null&&!inventory.player.level().isClientSide?new ContainerData(){
            private long tick=Long.MIN_VALUE;private final int[] values=new int[DATA_COUNT];
            private void update(){
                if(tick==controller.getLevel().getGameTime())return;tick=controller.getLevel().getGameTime();
                var r=dev.oriontech.neoforge.ebf.EbfRuntime.current(controller);long power=r==null?0:dev.oriontech.neoforge.ebf.EbfRuntime.power(r,TowerRuntime.selected(controller));
                int[] status={controller.isFormed()?1:0,controller.processProgress(),r==null?0:r.durationTicks(),TowerRuntime.selected(controller),TowerRuntime.maximum(controller),!controller.isFormed()?2:r==null?0:TowerRuntime.blocked(controller,r)>0?6:controller.functionRecipeSpeed()>0?1:5,
                    r==null||r.fluidInputs().isEmpty()?0:BuiltInRegistries.FLUID.getId(BuiltInRegistries.FLUID.get(r.fluidInputs().getFirst().fluidId())),
                    TowerRuntime.fractionation(controller)?1:0,
                    TowerRuntime.height(controller),(int)(power&0xFFFF),(int)(power>>>16),r==null?0:TowerRuntime.blocked(controller,r),r==null?1:dev.oriontech.neoforge.ebf.EbfRuntime.speed(r,TowerRuntime.selected(controller))};
                System.arraycopy(status,0,values,0,status.length);
                for(int i=FIRST_OUTPUT;i<DATA_COUNT;i++){
                    int floor=i-FIRST_OUTPUT;
                    values[i]=r!=null&&floor<r.fluidOutputs().size()?BuiltInRegistries.FLUID.getId(BuiltInRegistries.FLUID.get(r.fluidOutputs().get(floor).fluidId())):0;
                }
            }
            @Override public int get(int index){update();return values[index];}@Override public void set(int index,int value){}@Override public int getCount(){return DATA_COUNT;}
        }:new SimpleContainerData(DATA_COUNT);addDataSlots(data);
    }
    public int value(int index){return data.get(index);}
    public int structureHeight(){return data.get(8);}
    public int outputFloors(){return Math.max(0,structureHeight()-2);}
    public int outputFluid(int floor){return value(FIRST_OUTPUT+floor)&0xffff;}
    @Override public boolean stillValid(Player player){return controller!=null&&!controller.isRemoved()&&player.level().getBlockEntity(pos)==controller&&player.level().getBlockState(pos).is(ModTower.BLOCK.get())&&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
    @Override public boolean clickMenuButton(Player player,int tier){
        if(player.containerMenu!=this||!stillValid(player))return false;
        if(tier==MODE_BUTTON)return TowerRuntime.toggleFractionation(controller);
        if(tier<0||tier>TowerRuntime.maximum(controller))return false;
        return controller.setVariable("tower_tier",tier);
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}


