package dev.oriontech.neoforge.ebf;

import dev.oriontech.neoforge.machine.ParallelCosts;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** 관찰·전압 설정만 제공한다. 플레이어/컨트롤러 아이템·유체 슬롯은 없다. */
public final class EbfMenu extends AbstractContainerMenu {
    private static final int DATA_COUNT = 41;
    public static final int GAS_BUTTON = 64;
    private final BlockPos pos;
    private final ApiMachineControllerBlockEntity controller;
    private final ContainerData data;
    public EbfMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos());}
    public EbfMenu(int id,Inventory inventory,BlockPos pos){
        super(ModMenus.EBF.get(),id);this.pos=pos;
        controller=inventory.player.level().getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity c?c:null;
        data=controller!=null&&!inventory.player.level().isClientSide?new ContainerData(){
            private long tick=Long.MIN_VALUE;private int[] values=new int[DATA_COUNT];
            private void update(){
                if(tick==controller.getLevel().getGameTime())return;tick=controller.getLevel().getGameTime();
                var r=EbfRuntime.current(controller);
                int maximum=EbfRuntime.maximum(controller),selected=EbfRuntime.selected(controller,maximum);
                var cycle=r==null?null:EbfRuntime.cycle(controller,r,selected);
                long power=cycle==null?0:cycle.power();
                var active = controller.completedThisTick != null ? controller.completedThisTick : r;
                var rule=controller.recipePressure.requirement(active);
                int stored=rule==null?0:controller.recipePressure.displayed(active);
                int min=rule==null?0:rule.minimum(), max=rule==null?0:rule.maximum();
                int lanes = controller.thermal == null ? 0 : controller.thermal.workingLanes;
                int rate = lanes == 0 ? 0 : (int)controller.recipePressure.rate(active, lanes);
                values[40] = active == null ? ParallelCosts.TMC.flags() : active.parallelCosts().flags();
                int[] base=new int[]{controller.isFormed()?1:0,cycle==null?0:cycle.elapsed(controller.processProgress()),cycle==null?0:cycle.duration(),selected,maximum,EbfRuntime.status(controller,r,selected,power),
                    r==null||r.itemInputs().isEmpty()?0:BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(r.itemInputs().getFirst().itemId())),
                    r==null||r.itemOutputs().isEmpty()?0:BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(r.itemOutputs().getFirst().itemId())),
                    EbfRuntime.coilGrade(controller),(int)(power&0xFFFF),(int)(power>>>16),r==null?0:EbfData.required(r.id()),EbfGasRecipes.enabled(controller)?1:0,
                    isTmc()?EbfRuntime.parallelLimit(controller):0,r==null?0:controller.batchParallel(),
                    stored&65535,stored>>>16,min&65535,min>>>16,max&65535,max>>>16,rate&65535,rate>>>16};
                System.arraycopy(base,0,values,0,base.length);
                var heat = controller.thermal;
                if (heat != null) {
                    values[23]=(int)Math.round(heat.speed()*10000);
                    putLong(24,heat.body.heat());
                    putLong(28,(long)heat.body.capacity);
                    putLong(32,heat.generated);
                    putLong(36,heat.flow());
                }
            }
            private void putLong(int index,long value) {
                for (int i=0;i<4;i++) values[index+i]=(int)(value >>> (16*i))&65535;
            }
            @Override public int get(int index){update();return values[index];}@Override public void set(int index,int value){}@Override public int getCount(){return DATA_COUNT;}
        }:new SimpleContainerData(DATA_COUNT);addDataSlots(data);
    }
    public long thermalValue(int index) {
        long n=0;
        for (int i=0;i<4;i++) n|=(value(index+i)&65535L)<<(16*i);
        return n;
    }
    private int pressureValue(int index) { return (value(index)&65535) | (value(index+1)<<16); }
    public int pressure() { return pressureValue(15); }
    public String pressureRange() {
        return dev.oriontech.neoforge.pressure.PressureRequirement.label(pressureValue(17), pressureValue(19));
    }
    public ParallelCosts costs() { return ParallelCosts.fromFlags(value(40)); }
    public long pressureRate() { return Integer.toUnsignedLong(pressureValue(21)); }
    public boolean isTmc(){return controller!=null&&controller.getBlockState().is(ModBlocks.TMC_CONTROLLER.get());}
    public int value(int index){return data.get(index);}
    @Override public boolean stillValid(Player player){return controller!=null&&!controller.isRemoved()&&player.level().getBlockEntity(pos)==controller&&(isTmc()||controller.getBlockState().is(ModBlocks.ELECTRIC_BLAST_FURNACE_CONTROLLER.get()))&&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
    @Override public boolean clickMenuButton(Player player,int tier){
        if(player.containerMenu!=this||!stillValid(player))return false;
        if(tier==GAS_BUTTON)return EbfGasRecipes.toggle(controller);
        if(tier<0||tier>EbfRuntime.maximum(controller))return false;
        return controller.setVariable("ebf_selected_tier",tier);
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}

