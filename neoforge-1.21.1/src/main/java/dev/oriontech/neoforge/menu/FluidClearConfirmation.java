package dev.oriontech.neoforge.menu;

import net.neoforged.neoforge.fluids.FluidStack;

/** 양은 변해도 확인을 유지하지만, 유체 종류/데이터 또는 저장 객체가 바뀌면 취소한다. */
public final class FluidClearConfirmation {
    public static final long WINDOW=5_000_000_000L;
    private Object owner;
    private int slot=-1;
    private long started;
    private FluidStack fluid=FluidStack.EMPTY;
    public boolean arm(Object owner,int slot,FluidStack fluid,long now){
        cancel();if(fluid.isEmpty())return false;this.owner=owner;this.slot=slot;this.fluid=fluid.copyWithAmount(1);started=now;return true;
    }
    public boolean matches(Object owner,int slot,FluidStack fluid,long now){return this.owner==owner&&this.slot==slot&&now-started>=0&&now-started<WINDOW&&!fluid.isEmpty()&&FluidStack.isSameFluidSameComponents(this.fluid,fluid);}
    public boolean confirm(Object owner,int slot,FluidStack fluid,long now){boolean valid=matches(owner,slot,fluid,now);cancel();return valid;}
    public boolean request(FluidClearTarget target,int slot,boolean secondClick,long now){
        var current=target.fluid().get();
        if(secondClick&&confirm(target.owner(),slot,current,now)){target.clear().run();return false;}
        return arm(target.owner(),slot,current,now);
    }
    public void cancel(){owner=null;slot=-1;fluid=FluidStack.EMPTY;}
}
