package dev.oriontech.neoforge.voidfluidstorage;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import java.util.function.Supplier;

/** Standard mB API. Global operations merge matching tanks; GUI operations target one tank. */
public final class VoidFluidHandler implements dev.oriontech.neoforge.pipe.IndexedFluidInput {
    @Override public int fillTank(int slot,FluidStack fluid,FluidAction action){
        var inv=source.get();int index=index(slot);
        if(inv==null||index<0||fluid.isEmpty())return 0;
        return (int)inv.insert(index,fluid,fluid.getAmount(),action.simulate());
    }
    private final Supplier<VoidFluidInventory> source;
    private final int selected;
    public VoidFluidHandler(Supplier<VoidFluidInventory> source){this(source,-1);}
    public VoidFluidHandler(Supplier<VoidFluidInventory> source,int selected){this.source=source;this.selected=selected;}
    @Override public int getTanks(){return selected<0?VoidFluidInventory.SLOTS:1;}
    private int index(int tank){return tank>=0&&tank<getTanks()?(selected<0?tank:selected):-1;}
    @Override public FluidStack getFluidInTank(int tank){var inv=source.get();int slot=index(tank);if(inv==null||slot<0)return FluidStack.EMPTY;synchronized(inv){return inv.key(slot).copyWithAmount(inv.count(slot));}}
    @Override public int getTankCapacity(int tank){return index(tank)<0?0:Integer.MAX_VALUE;}
    @Override public boolean isFluidValid(int tank,FluidStack stack){var inv=source.get();int slot=index(tank);if(inv==null||slot<0||stack.isEmpty())return false;synchronized(inv){var key=inv.key(slot);return !inv.quarantined(slot)&&(key.isEmpty()||FluidStack.isSameFluidSameComponents(key,stack));}}
    @Override public int fill(FluidStack resource,FluidAction action){var inv=source.get();if(inv==null||resource.isEmpty())return 0;return (int)(selected<0?inv.insertAnywhere(resource,resource.getAmount(),action.simulate()):inv.insert(selected,resource,resource.getAmount(),action.simulate()));}
    @Override public FluidStack drain(FluidStack resource,FluidAction action){
        var inv=source.get();if(inv==null||resource.isEmpty())return FluidStack.EMPTY;
        synchronized(inv){
            if(selected>=0&&!FluidStack.isSameFluidSameComponents(inv.key(selected),resource))return FluidStack.EMPTY;
            long n=selected<0?inv.extractMatching(resource,resource.getAmount(),action.simulate()):inv.extract(selected,resource.getAmount(),action.simulate());
            return n==0?FluidStack.EMPTY:resource.copyWithAmount((int)n);
        }
    }
    @Override public FluidStack drain(int maxDrain,FluidAction action){
        var inv=source.get();if(inv==null||maxDrain<=0)return FluidStack.EMPTY;
        synchronized(inv){for(int i=0;i<getTanks();i++){int slot=index(i);var key=inv.key(slot);if(!key.isEmpty())return drain(key.copyWithAmount(maxDrain),action);}return FluidStack.EMPTY;}
    }
}
