package dev.oriontech.neoforge.voidfluidstorage;

import net.neoforged.neoforge.fluids.FluidStack;
import java.util.Arrays;

/** Strictly 120 visible entries; a new scroll generation invalidates all earlier packets. */
public final class FluidStorageViewClient {
    public long epoch;public int row;
    public final FluidStack[] icons=new FluidStack[120];
    public final int[] amounts=new int[120];
    public final long[] keyVersions=new long[120],versions=new long[120];
    public final boolean[] simplified=new boolean[120],loaded=new boolean[120];
    public FluidStorageViewClient(){clear();}
    private void clear(){Arrays.fill(icons,FluidStack.EMPTY);Arrays.fill(amounts,0);Arrays.fill(versions,-1);Arrays.fill(keyVersions,-1);Arrays.fill(loaded,false);Arrays.fill(simplified,false);}
    public boolean scroll(int next){next=Math.clamp(next,0,20);if(next==row)return false;row=next;epoch++;clear();return true;}
    public void update(long generation,int requestedRow,int slot,long version,long keyVersion,int amount,boolean full,FluidStack icon,boolean simple){
        if(generation!=epoch||requestedRow!=row||slot<0||slot>=120||version<versions[slot]||amount<0)return;
        if(!full&&(!loaded[slot]||keyVersions[slot]!=keyVersion))return;
        if(full){icons[slot]=icon;keyVersions[slot]=keyVersion;simplified[slot]=simple;}
        amounts[slot]=amount;versions[slot]=version;loaded[slot]=true;
    }
}


