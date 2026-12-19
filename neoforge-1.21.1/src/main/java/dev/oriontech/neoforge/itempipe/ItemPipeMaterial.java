package dev.oriontech.neoforge.itempipe;

/** 성능은 배출면에서만 읽는다. 중간 경로는 재질과 무관하다. */
public record ItemPipeMaterial(String id,int baseCount,int color) {
    public ItemPipeMaterial {if(baseCount<1)throw new IllegalArgumentException("baseCount");}
    public static final ItemPipeMaterial TIN=new ItemPipeMaterial("tin",1,dev.oriontech.neoforge.material.MetalTints.TIN);
    public static final ItemPipeMaterial CUPRONICKEL=new ItemPipeMaterial("cupronickel",2,dev.oriontech.neoforge.material.MetalTints.CUPRONICKEL);
    public static final ItemPipeMaterial SILICON=new ItemPipeMaterial("silicon",4,dev.oriontech.neoforge.material.MetalTints.SILICON);
    public static final ItemPipeMaterial INVAR=new ItemPipeMaterial("invar",3,dev.oriontech.neoforge.material.MetalTints.INVAR);
    public static int amount(int base,int armTier){return Math.toIntExact(Math.round(base*multiplier(armTier)));}
    public static int interval(int armTier){return Math.max(1,(int)Math.round(20/multiplier(armTier)));}
    public static double multiplier(int armTier){return armTier<0?1:1.5+armTier*.5;}
}
