package dev.oriontech.neoforge.rash;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Dimension-local tuning, serialized with the generator rather than global worldgen settings. */
public record RashSettings(int regionSize, int spacing, int cityHeight, int wallHeight, java.util.Map<String,Integer> zoneWeights) {
    public RashSettings { zoneWeights=java.util.Map.copyOf(zoneWeights); }
    public static final MapCodec<RashSettings> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.intRange(256, 2048).optionalFieldOf("region_size", 512).forGetter(RashSettings::regionSize),
        Codec.intRange(64, 256).optionalFieldOf("structure_spacing", 128).forGetter(RashSettings::spacing),
        Codec.intRange(48, 208).optionalFieldOf("city_height", 144).forGetter(RashSettings::cityHeight),
        Codec.intRange(32, 208).optionalFieldOf("water_wall_height", 144).forGetter(RashSettings::wallHeight),
        Codec.unboundedMap(Codec.STRING,Codec.intRange(0,100)).optionalFieldOf("zone_weights",java.util.Map.of()).forGetter(RashSettings::zoneWeights)
    ).apply(i, RashSettings::new));
    public static final RashSettings DEFAULT = new RashSettings(512, 128, 144, 144,java.util.Map.of());
}
