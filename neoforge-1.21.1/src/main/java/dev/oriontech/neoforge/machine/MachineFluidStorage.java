package dev.oriontech.neoforge.machine;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import java.util.List;
import java.util.function.BooleanSupplier;

/** 외부에서는 입력만 주입·출력만 추출한다. GUI 입력 용기에서는 주입했던 유체를 회수할 수 있다. */
public final class MachineFluidStorage implements dev.oriontech.neoforge.pipe.IndexedFluidInput {
    public static final int CAPACITY=8000;
    private final int inputs;
    private final FluidTank[] tanks;
    private final BooleanSupplier removed;
    private java.util.function.BiPredicate<Integer,FluidStack> accepts=(i,f)->true;
    public void filter(java.util.function.BiPredicate<Integer,FluidStack> accepts){this.accepts=accepts;}
    public boolean allows(int index,FluidStack stack){
        if(!valid(index)||stack.isEmpty()||!accepts.test(index,stack))return false;
        int existing=matchingTank(index<inputs,stack);
        return existing<0||existing==index;
    }
    // 입출력은 별도 그룹이다. 기존 중복 저장분은 꺼낼 수 있지만 첫 칸에만 보충한다.
    private int matchingTank(boolean input,FluidStack stack){
        int end=input?inputs:tanks.length;
        for(int i=input?0:inputs;i<end;i++){
            if(!tanks[i].isEmpty()&&FluidStack.isSameFluidSameComponents(tanks[i].getFluid(),stack))return i;
        }
        return -1;
    }
    // 여러 해치에 분배할 수 있는 공통 출력 계획을 세우기 전에 단일 기계의 한 칸 한도를 검사한다.
    boolean fitsSingleTanks(List<FluidStack> outputs){
        for(int i=0;i<outputs.size();i++){
            FluidStack fluid=outputs.get(i);
            if(fluid.isEmpty())continue;
            int existing=matchingTank(false,fluid);
            long total=fluid.getAmount();
            if(existing>=0)total+=tanks[existing].getFluidAmount();
            for(int j=0;j<i;j++){
                var other=outputs.get(j);
                if(FluidStack.isSameFluidSameComponents(fluid,other))total+=other.getAmount();
            }
            if(total>CAPACITY)return false;
        }
        return true;
    }
    public MachineFluidStorage(int inputs,int outputs,Runnable changed,BooleanSupplier removed){
        this.inputs=inputs;this.removed=removed;tanks=new FluidTank[inputs+outputs];
        for(int i=0;i<tanks.length;i++){final int index=i;tanks[i]=new FluidTank(CAPACITY){@Override public boolean isFluidValid(FluidStack stack){return allows(index,stack);}@Override protected void onContentsChanged(){changed.run();}};}
    }
    public FluidTank tank(int index){return tanks[index];}
    private boolean valid(int tank){return tank>=0&&tank<tanks.length;}
    @Override public int getTanks(){return tanks.length;}
    @Override public int getTankCapacity(int tank){return valid(tank)?CAPACITY:0;}
    @Override public FluidStack getFluidInTank(int tank){return valid(tank)?tanks[tank].getFluid().copy():FluidStack.EMPTY;}
    @Override public boolean isFluidValid(int tank,FluidStack fluid){return valid(tank)&&tank<inputs&&!fluid.isEmpty()&&allows(tank,fluid);}
    @Override public int fillTank(int slot,FluidStack offered,FluidAction action){
        if(removed.getAsBoolean() || !isFluidValid(slot,offered))return 0;
        return tanks[slot].fill(offered,action);
    }
    @Override public int fill(FluidStack offered,FluidAction action){
        if(removed.getAsBoolean()||offered.isEmpty())return 0;
        return fillOne(true,offered,action);
    }
    void fillOptionalOutput(FluidStack fluid){
        fillOne(false,fluid,FluidAction.EXECUTE);
    }
    private int fillOne(boolean input,FluidStack offered,FluidAction action){
        int existing=matchingTank(input,offered);
        if(existing>=0)return tanks[existing].fill(offered,action);
        int end=input?inputs:tanks.length;
        for(int i=input?0:inputs;i<end;i++){
            if(!tanks[i].isEmpty())continue;
            int accepted=tanks[i].fill(offered,action);
            if(accepted>0)return accepted;
        }
        return 0;
    }
    @Override public FluidStack drain(FluidStack wanted,FluidAction action){return drainOutputs(wanted,wanted.getAmount(),action);}
    @Override public FluidStack drain(int amount,FluidAction action){return drainOutputs(FluidStack.EMPTY,amount,action);}
    private FluidStack drainOutputs(FluidStack wanted,int amount,FluidAction action){
        if(removed.getAsBoolean()||amount<=0)return FluidStack.EMPTY;FluidStack result=FluidStack.EMPTY;
        for(int i=inputs;i<tanks.length;i++){
            var fluid=tanks[i].getFluid();if(fluid.isEmpty()||!wanted.isEmpty()&&!FluidStack.isSameFluidSameComponents(fluid,wanted)||!result.isEmpty()&&!FluidStack.isSameFluidSameComponents(fluid,result))continue;
            var taken=tanks[i].drain(amount-result.getAmount(),action);if(result.isEmpty())result=taken;else result.grow(taken.getAmount());
            if(result.getAmount()>=amount)break;
        }
        return result;
    }
    public IFluidHandler view(int index){
        if(!valid(index))throw new IndexOutOfBoundsException(index);
        return new IFluidHandler(){
            @Override public int getTanks(){return 1;}@Override public int getTankCapacity(int tank){return tank==0?CAPACITY:0;}
            @Override public FluidStack getFluidInTank(int tank){return tank==0?MachineFluidStorage.this.getFluidInTank(index):FluidStack.EMPTY;}
            @Override public boolean isFluidValid(int tank,FluidStack fluid){return tank==0&&index<inputs&&!fluid.isEmpty()&&allows(index,fluid);}
            @Override public int fill(FluidStack fluid,FluidAction action){return removed.getAsBoolean()||index>=inputs?0:tanks[index].fill(fluid,action);}
            @Override public FluidStack drain(FluidStack fluid,FluidAction action){return removed.getAsBoolean()?FluidStack.EMPTY:tanks[index].drain(fluid,action);}
            @Override public FluidStack drain(int amount,FluidAction action){return removed.getAsBoolean()?FluidStack.EMPTY:tanks[index].drain(amount,action);}
        };
    }
    public ListTag save(HolderLookup.Provider registries){var list=new ListTag();for(int i=0;i<tanks.length;i++){var entry=new CompoundTag();entry.putInt("Slot",i);entry.put("Tank",tanks[i].writeToNBT(registries,new CompoundTag()));list.add(entry);}return list;}
    public void load(HolderLookup.Provider registries,ListTag list){
        for(var tank:tanks)tank.setFluid(FluidStack.EMPTY);
        for(var value:list){var entry=(CompoundTag)value;int slot=entry.getInt("Slot");if(!valid(slot))continue;tanks[slot].readFromNBT(registries,entry.getCompound("Tank"));if(tanks[slot].getFluidAmount()>CAPACITY)tanks[slot].setFluid(tanks[slot].getFluid().copyWithAmount(CAPACITY));}
    }
}
