package dev.oriontech.neoforge.pipe;

public final class PipeThermal {
    private PipeThermal() {}
    public static int celsius(int kelvin) { return (int) Math.round(kelvin - 273.15); }
    public static float damage(int celsius) {
        return (float) Math.min(Float.MAX_VALUE, 4.0 * Math.pow(2.0, (celsius - 100) / 100.0));
    }
}
