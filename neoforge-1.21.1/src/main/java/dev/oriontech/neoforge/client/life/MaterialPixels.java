package dev.oriontech.neoforge.client.life;

/** 아틀라스 NativeImage의 ABGR 색 계산. GPU 호출 없이 실루엣/명암 보존을 검증할 수 있다. */
public final class MaterialPixels {
    public static int glow(int source,float brightness,int color){
        int alpha=Math.round((source>>>24)*brightness*.9F);float shade=.45F+.55F*(source&255)/255F;
        return pack(alpha,Math.round(((color>>16)&255)*shade),Math.round(((color>>8)&255)*shade),Math.round((color&255)*shade));
    }
    public static int molten(int source,float brightness,int color){
        float shade=(source&255)/255F,glow=brightness*.8F;
        return pack(255,Math.round(102*shade*(1-glow)+((color>>16)&255)*glow),Math.round(122*shade*(1-glow)+((color>>8)&255)*glow),Math.round(128*shade*(1-glow)+(color&255)*glow));
    }
    public static int noise(int source,int x,int y,int frame,float strength,int dark,int light){
        int h=(x*0x1f123bb5)^(y*0x5f356495)^frame*0x6c8e9cf5;h^=h>>>16;h*=0x7feb352d;h^=h>>>15;
        float value=(source&255)/255F*(1-strength)+(h&255)/255F*strength;
        return pack(255,blend(dark>>16,light>>16,value),blend(dark>>8,light>>8,value),blend(dark,light,value));
    }
    private static int blend(int a,int b,float value){return Math.round((a&255)*(1-value)+(b&255)*value);}
    private static int pack(int a,int r,int g,int b){return(a<<24)|(b<<16)|(g<<8)|r;}
    private MaterialPixels(){}
}
