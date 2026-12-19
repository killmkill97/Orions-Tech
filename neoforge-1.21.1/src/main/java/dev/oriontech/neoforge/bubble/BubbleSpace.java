package dev.oriontech.neoforge.bubble;

/** 월드 API와 독립적인 영역 배치/경계 수학. */
public final class BubbleSpace {
    public static final int INITIAL_SIZE=7, MAX_SIZE=2047, SPACING=65536;
    public static final int MAX_RING=457, MAX_SLOTS=(MAX_RING*2+1)*(MAX_RING*2+1);
    private BubbleSpace() {}
    public record Cell(int x,int z) {}
    public static Cell cell(int slot) {
        if(slot<0||slot>=MAX_SLOTS)throw new IllegalArgumentException("Bubble slot limit reached");
        if(slot==0)return new Cell(0,0);
        int ring=(int)Math.ceil((Math.sqrt(slot+1)-1)/2),side=ring*2;
        int d=(ring*2+1)*(ring*2+1)-1-slot;
        if(d<side)return new Cell(ring-d,-ring);
        if(d<side*2)return new Cell(-ring,-ring+d-side);
        if(d<side*3)return new Cell(-ring+d-side*2,ring);
        return new Cell(ring,ring-(d-side*3));
    }
    public static int slot(int cellX,int cellZ) {
        int ring=Math.max(Math.abs(cellX),Math.abs(cellZ));
        if(ring>MAX_RING)return -1;
        if(ring==0)return 0;
        int side=ring*2,d;
        if(cellZ==-ring)d=ring-cellX;
        else if(cellX==-ring)d=side+cellZ+ring;
        else if(cellZ==ring)d=side*2+cellX+ring;
        else d=side*3+ring-cellZ;
        return (ring*2+1)*(ring*2+1)-1-d;
    }
    public static int nearestCell(double coordinate) { return (int)Math.floor(coordinate/SPACING+.5); }
    public static boolean validSize(int size) { return size>=INITIAL_SIZE&&size<=MAX_SIZE&&(size&1)==1; }
    public static double force(double outside) { return .15*Math.expm1(Math.log(2)*Math.min(outside,4)); }
    public static boolean contains(int centerX,int centerZ,int size,double x,double y,double z) {
        int h=size/2;
        return x>=centerX-h&&x<centerX+h+1&&y>=-h&&y<h+1&&z>=centerZ-h&&z<centerZ+h+1;
    }
}
