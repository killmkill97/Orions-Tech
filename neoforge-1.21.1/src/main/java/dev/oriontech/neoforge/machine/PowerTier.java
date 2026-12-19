package dev.oriontech.neoforge.machine;

/** 전력 티어와 최대 입력 전압. */
public enum PowerTier {
    LV("LV", 32), MV("MV", 128), HV("HV", 512), EV("EV", 2_048), IV("IV", 8_192), LUV("LuV", 32_768);
    private final String label;
    private final long voltage;
    PowerTier(String label, long voltage) { this.label = label; this.voltage = voltage; }
    public String label() { return label; }
    public long voltage() { return voltage; }
    public long capacity() { return voltage * 32L; }
    public static PowerTier forRecipePower(long fePerTick) {
        for (PowerTier tier : values()) if (fePerTick <= tier.voltage) return tier;
        return LUV;
    }
}
