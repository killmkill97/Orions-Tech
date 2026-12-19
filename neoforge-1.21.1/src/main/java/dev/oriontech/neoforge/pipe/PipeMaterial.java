package dev.oriontech.neoforge.pipe;

/** 전송량과 온도는 재질 정의 한 곳에서 확장한다. 온도 단위는 섭씨다. */
public record PipeMaterial(String id, int baseRate, int maximumCelsius, int color) {
    public static final PipeMaterial BRONZE = new PipeMaterial("bronze", 20, 900, dev.oriontech.neoforge.material.MetalTints.BRONZE);
    public static final PipeMaterial IRON = new PipeMaterial("iron", 25, 1540, dev.oriontech.neoforge.material.MetalTints.IRON);
    public static final PipeMaterial POLYETHYLENE = new PipeMaterial("polyethylene", 200, 130, 0xFFFFFFFF);
    public static final PipeMaterial POLYPROPYLENE = new PipeMaterial("polypropylene", 250, 160, dev.oriontech.neoforge.material.MetalTints.POLYPROPYLENE);
    public static final PipeMaterial STEEL = new PipeMaterial("steel", 50, 1480, dev.oriontech.neoforge.material.MetalTints.STEEL);
    public static final PipeMaterial STAINLESS_STEEL = new PipeMaterial("stainless_steel", 100, 1400, dev.oriontech.neoforge.material.MetalTints.STAINLESS_STEEL);
    public static final PipeMaterial ALUMINUM = new PipeMaterial("aluminum", 75, 650, dev.oriontech.neoforge.material.MetalTints.ALUMINUM);
    public static final PipeMaterial TITANIUM = new PipeMaterial("titanium", 160, 1600, dev.oriontech.neoforge.material.MetalTints.TITANIUM);
    public static final PipeMaterial TUNGSTEN_STEEL = new PipeMaterial("tungsten_steel", 175, 1500, dev.oriontech.neoforge.material.MetalTints.TUNGSTEN_STEEL);
    public static final PipeMaterial TUNGSTEN = new PipeMaterial("tungsten", 150, 3400, dev.oriontech.neoforge.material.MetalTints.TUNGSTEN);
    public static final PipeMaterial OSMIRIDIUM = new PipeMaterial("osmiridium", 600, 2450, dev.oriontech.neoforge.material.MetalTints.OSMIRIDIUM);
}
