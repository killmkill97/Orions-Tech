package dev.kmutliblock.voltage;

import dev.gridengineering.energy.VoltageTiers;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public enum NFVoltageTier {
    LV("lv", "LV", "Low Voltage", 32L, "steel", "copper", "tin"),
    MV("mv", "MV", "Medium Voltage", 128L, "aluminum", "cupronickel", "copper"),
    HV("hv", "HV", "High Voltage", 512L, "duralumin", "electrum", "gold"),
    EV("ev", "EV", "Extreme Voltage", 2_048L, "stainless_steel", "kanthal", "aluminum"),
    IV("iv", "IV", "Insane Voltage", 8_192L, "titanium_steel", "nichrome", "duralumin"),
    LUV("luv", "LuV", "Ludicrous Voltage", 32_768L, "post_steel", "hss_g", "titanium_steel"),
    PMV("pmv", "PMV", "Post Medium Voltage", 131_072L, "post_aluminum", "hss_s", "tungsten_steel"),
    PHV("phv", "PHV", "Post High Voltage", 524_288L, "post_duralumin", "hss_e", "post_aluminum"),
    ZPV("zpv", "ZPV", "Zero Point Voltage", 2_097_152L, "ntt_alloy", "thermium", "post_duralumin"),
    CV("cv", "CV", "Cosmic Voltage", 8_388_608L, "nbb_alloy", "ntt_a", "ntt_c"),
    UV("uv", "UV", "Ultimate Voltage", 33_554_432L, "meitnerium", "nbb_a", "nbb_c"),
    SUV("suv", "SUV", "Super Ultimate Voltage", 134_217_728L, "neutronium", "tetrium", "archielectrum"),
    CUV("cuv", "CUV", "Critical Ultimate Voltage", 536_870_912L, "unseptnilium", "tetriconium", "six_phase_copper"),
    TLV("tlv", "TLV", "Theoretical Limit Voltage", 2_147_483_648L, "worldium", "aremisium", "ntt_e"),
    ULV("ulv", "ULV", "Ultiversal Limit Voltage", 8_589_934_592L, "universum", "ohmstronium", "nbb_e");

    private final String id;
    private final String shortName;
    private final String displayName;
    private final long voltage;
    private final String materialId;
    private final String motorWireMaterialId;
    private final String baseWireMaterialId;

    NFVoltageTier(
            String id,
            String shortName,
            String displayName,
            long voltage,
            String materialId,
            String motorWireMaterialId,
            String baseWireMaterialId
    ) {
        this.id = id;
        this.shortName = shortName;
        this.displayName = displayName;
        this.voltage = voltage;
        this.materialId = materialId;
        this.motorWireMaterialId = motorWireMaterialId;
        this.baseWireMaterialId = baseWireMaterialId;
    }

    public String id() {
        return this.id;
    }

    public String shortName() {
        return this.shortName;
    }

    public String displayName() {
        return this.displayName;
    }

    public long voltage() {
        return this.voltage;
    }

    public String materialId() {
        return this.materialId;
    }

    public String motorWireMaterialId() {
        return this.motorWireMaterialId;
    }

    public String baseWireMaterialId() {
        return this.baseWireMaterialId;
    }

    public long twoAmpPower() {
        return this.voltage > Long.MAX_VALUE / 2L ? Long.MAX_VALUE : this.voltage * 2L;
    }

    /** OT supplies the first six tiers. Higher profiles can still be supplied by GE. */
    public static List<NFVoltageTier> gridEngineeringTiers() {
        return Arrays.stream(values())
                .filter(tier -> tier.ordinal() <= LUV.ordinal() || VoltageTiers.indexByName(tier.shortName) >= 0)
                .toList();
    }

    public static NFVoltageTier byId(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        normalized = switch (normalized) {
            case "shv" -> "ev";
            case "chv" -> "iv";
            case "plv" -> "luv";
            default -> normalized;
        };
        for (NFVoltageTier tier : gridEngineeringTiers()) {
            if (tier.id.equals(normalized) || tier.shortName.toLowerCase(Locale.ROOT).equals(normalized)) {
                return tier;
            }
        }
        throw new IllegalArgumentException("Unknown Kmutliblock voltage tier: " + value);
    }

    /** Returns the lowest voltage tier that can carry the requested one-amp power. */
    public static NFVoltageTier minimumForPower(long powerPerTick) {
        long power = Math.max(1L, powerPerTick);
        for (NFVoltageTier tier : gridEngineeringTiers()) {
            if (power <= tier.voltage) {
                return tier;
            }
        }
        throw new IllegalArgumentException("Power exceeds the maximum Kmutliblock voltage tier: " + powerPerTick);
    }
}
