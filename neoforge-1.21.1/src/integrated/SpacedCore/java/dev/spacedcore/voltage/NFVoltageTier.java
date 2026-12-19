package dev.spacedcore.voltage;

import java.util.Locale;

/**
 * Compatibility labels used by the multiblock JSON format.  Spaced Core
 * does not use Grid Engineering's voltage network; all machine power is FE.
 */
public enum NFVoltageTier {
    LV("lv", 262_140L), MV("mv", 262_140L), HV("hv", 262_140L), SHV("shv", 262_140L),
    CHV("chv", 262_140L), PLV("plv", 262_140L), PMV("pmv", 262_140L), PHV("phv", 262_140L),
    ZPV("zpv", 262_140L), CV("cv", 262_140L), UV("uv", 262_140L), SUV("suv", 262_140L),
    CUV("cuv", 262_140L), TLV("tlv", 262_140L), ULV("ulv", 262_140L);

    private final String id;
    private final long voltage;

    NFVoltageTier(String id, long voltage) {
        this.id = id;
        this.voltage = voltage;
    }

    public String id() { return id; }
    public String shortName() { return id.toUpperCase(Locale.ROOT); }
    public String displayName() { return shortName(); }
    public long voltage() { return voltage; }
    public long twoAmpPower() { return voltage * 2L; }

    public static NFVoltageTier byId(String value) {
        String normalized = value == null ? "lv" : value.trim().toLowerCase(Locale.ROOT);
        for (NFVoltageTier tier : values()) {
            if (tier.id.equals(normalized)) return tier;
        }
        return LV;
    }

    public static NFVoltageTier minimumForPower(long powerPerTick) {
        return LV;
    }
}
