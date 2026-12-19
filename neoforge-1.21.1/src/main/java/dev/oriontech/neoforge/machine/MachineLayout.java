package dev.oriontech.neoforge.machine;

/** 같은 종류 슬롯은 18px 간격, 유체는 각 아이템 묶음 바로 아래에 배치한다. */
public final class MachineLayout {
    public record Point(int x,int y){}
    public static final int WIDTH=176,TOP=32,INPUT_CENTER=43,OUTPUT_CENTER=133;
    private final MachineKind kind;
    private final int itemInputs, itemOutputs, fluidInputs, fluidOutputs;

    public MachineLayout(MachineKind kind) {
        this(kind, kind.itemInputs(), kind.itemOutputs(), kind.fluidInputs(), kind.fluidOutputs());
    }

    public MachineLayout(MachineKind kind, int itemInputs, int itemOutputs, int fluidInputs, int fluidOutputs) {
        this.kind = kind;
        this.itemInputs = itemInputs;
        this.itemOutputs = itemOutputs;
        this.fluidInputs = fluidInputs;
        this.fluidOutputs = fluidOutputs;
    }

    public int itemInputs() { return itemInputs; }
    public int itemOutputs() { return itemOutputs; }
    public int itemSlots() { return itemInputs + itemOutputs; }
    public int fluidInputs() { return fluidInputs; }
    public int fluidSlots() { return fluidInputs + fluidOutputs; }
    private static int columns(int count){return count==0?0:count==4?2:Math.min(3,count);}
    private static int rows(int count){return count==0?0:(count+columns(count)-1)/columns(count);}
    private int groupColumns(boolean input){return Math.max(columns(input?itemInputs:itemOutputs),Math.min(3,input?fluidInputs:fluidOutputs));}
    private int left(boolean input){return (input?INPUT_CENTER:OUTPUT_CENTER)-groupColumns(input)*9+1;}
    public Point item(int slot){
        boolean input=slot<itemInputs;int local=input?slot:slot-itemInputs;
        int columns=columns(input?itemInputs:itemOutputs);
        int y=(kind==MachineKind.ASSEMBLER||kind==MachineKind.CIRCUIT_ASSEMBLER)&&!input
                ?arrowY():TOP+(local/columns)*18;
        return new Point(left(input)+(local%columns)*18,y);
    }
    public Point fluid(int tank){
        boolean input=tank<fluidInputs;int local=input?tank:tank-fluidInputs;
        int x=kind==MachineKind.CIRCUIT_ASSEMBLER&&input?INPUT_CENTER-8:left(input)+(local%3)*18;
        return new Point(x,TOP+(rows(input?itemInputs:itemOutputs)+local/3)*18);
    }
    public int groupRows(){return Math.max(rows(itemInputs)+Math.ceilDiv(fluidInputs,3),rows(itemOutputs)+Math.ceilDiv(fluidOutputs,3));}
    public int arrowX(){return 76;}public int arrowY(){return TOP+groupRows()*9-8;}
    public int infoY(){return TOP+groupRows()*18+10;}public int statusY(){return infoY()+12;}
    public int inventoryLabelY(){return statusY()+14;}public int inventoryY(){return inventoryLabelY()+11;}
    public int hotbarY(){return inventoryY()+58;}public int height(){return hotbarY()+24;}
}
