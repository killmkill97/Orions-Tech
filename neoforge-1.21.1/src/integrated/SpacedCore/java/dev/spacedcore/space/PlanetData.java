package dev.spacedcore.space;

import dev.spacedcore.space.generation.PlanetGenerationSettings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Persistent metadata for one planet. Its dedicated dimension is generated on first entry. */
public final class PlanetData {
    private final String name;
    private final PlanetEnvironment environment;
    private final int gravityMilliG;
    private final int temperatureCelsius;
    private final int oxygenPermille;
    private final Map<String, Integer> minerals;
    private final String parentStar;
    private final double radiusEarths;
    private final double orbitalDistanceAu;
    private final double orbitalSpeedKmPerSecond;
    private final double orbitalPhaseRadians;
    private final int mapColor;
    private final PlanetGenerationSettings generationSettings;
    private final List<MoonData> moons;
    private PlanetOreProfile oreVeinProfile;
    private boolean explored;
    private int arrivalX;
    private int arrivalZ;
    private String customName = "";

    public PlanetData(
            String name,
            PlanetEnvironment environment,
            int gravityMilliG,
            int temperatureCelsius,
            int oxygenPermille,
            Map<String, Integer> minerals,
            String parentStar,
            double radiusEarths,
            double orbitalDistanceAu,
            double orbitalSpeedKmPerSecond,
            double orbitalPhaseRadians,
            int mapColor,
            PlanetGenerationSettings generationSettings
    ) {
        this(
                name,
                environment,
                gravityMilliG,
                temperatureCelsius,
                oxygenPermille,
                minerals,
                parentStar,
                radiusEarths,
                orbitalDistanceAu,
                orbitalSpeedKmPerSecond,
                orbitalPhaseRadians,
                mapColor,
                generationSettings,
                List.of()
        );
    }

    public PlanetData(
            String name,
            PlanetEnvironment environment,
            int gravityMilliG,
            int temperatureCelsius,
            int oxygenPermille,
            Map<String, Integer> minerals,
            String parentStar,
            double radiusEarths,
            double orbitalDistanceAu,
            double orbitalSpeedKmPerSecond,
            double orbitalPhaseRadians,
            int mapColor,
            PlanetGenerationSettings generationSettings,
            List<MoonData> moons
    ) {
        this.name = name;
        this.environment = environment;
        this.gravityMilliG = Math.max(50, gravityMilliG);
        this.temperatureCelsius = temperatureCelsius;
        this.oxygenPermille = Math.max(0, Math.min(1_000, oxygenPermille));
        this.minerals = new LinkedHashMap<>(minerals);
        this.parentStar = parentStar == null || parentStar.isBlank() ? "unknown" : parentStar;
        this.radiusEarths = Math.max(0.01D, radiusEarths);
        this.orbitalDistanceAu = Math.max(0.0001D, orbitalDistanceAu);
        this.orbitalSpeedKmPerSecond = Math.max(0.0D, orbitalSpeedKmPerSecond);
        this.orbitalPhaseRadians = normalizeRadians(orbitalPhaseRadians);
        this.mapColor = mapColor & 0xFFFFFF;
        this.generationSettings = generationSettings == null
                ? PlanetGenerationSettings.legacy(name, gravityMilliG, temperatureCelsius, oxygenPermille)
                : generationSettings;
        this.moons = new ArrayList<>(moons == null ? List.of() : moons);
        this.oreVeinProfile = PlanetOreProfile.generate(
                this.generationSettings.seed(),
                this.generationSettings.type(),
                this.massKilograms()
        );
    }

    public String name() {
        return this.name;
    }

    public String customName() {
        return this.customName;
    }

    public void setCustomName(String customName) {
        this.customName = SpaceDisplayName.sanitize(customName);
    }

    public PlanetEnvironment environment() {
        return this.environment;
    }

    public int gravityMilliG() {
        return this.gravityMilliG;
    }

    public int temperatureCelsius() {
        return this.temperatureCelsius;
    }

    public int oxygenPermille() {
        return this.oxygenPermille;
    }

    public Map<String, Integer> minerals() {
        return Map.copyOf(this.minerals);
    }

    public int mineralAbundance(String mineral) {
        return Math.max(0, this.minerals.getOrDefault(mineral, 0));
    }

    public String parentStar() {
        return this.parentStar;
    }

    public double radiusEarths() {
        return this.radiusEarths;
    }

    public BigInteger massKilograms() {
        return CelestialMass.fromPlanetParameters(this.gravityMilliG, this.radiusEarths);
    }

    public double orbitalDistanceAu() {
        return this.orbitalDistanceAu;
    }

    public double orbitalSpeedKmPerSecond() {
        return this.orbitalSpeedKmPerSecond;
    }

    public double orbitalPhaseRadians() {
        return this.orbitalPhaseRadians;
    }

    public int mapColor() {
        return this.mapColor;
    }

    public PlanetGenerationSettings generationSettings() {
        return this.generationSettings;
    }

    public PlanetOreProfile oreVeinProfile() {
        return this.oreVeinProfile;
    }

    public List<MoonData> moons() {
        return List.copyOf(this.moons);
    }

    public boolean setMoonCustomName(int index, String customName) {
        if (index < 0 || index >= this.moons.size()) {
            return false;
        }
        this.moons.set(index, this.moons.get(index).withCustomName(customName));
        return true;
    }

    public boolean explored() {
        return this.explored;
    }

    public int arrivalX() {
        return this.arrivalX;
    }

    public int arrivalZ() {
        return this.arrivalZ;
    }

    public void markExplored(int arrivalX, int arrivalZ) {
        this.explored = true;
        this.arrivalX = arrivalX;
        this.arrivalZ = arrivalZ;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", this.name);
        tag.putString("CustomName", this.customName);
        tag.putInt("Environment", this.environment.ordinal());
        tag.putInt("GravityMilliG", this.gravityMilliG);
        tag.putInt("TemperatureCelsius", this.temperatureCelsius);
        tag.putInt("OxygenPermille", this.oxygenPermille);
        tag.putBoolean("Explored", this.explored);
        tag.putInt("ArrivalX", this.arrivalX);
        tag.putInt("ArrivalZ", this.arrivalZ);
        tag.putString("ParentStar", this.parentStar);
        tag.putDouble("RadiusEarths", this.radiusEarths);
        tag.putDouble("OrbitalDistanceAu", this.orbitalDistanceAu);
        tag.putDouble("OrbitalSpeedKmPerSecond", this.orbitalSpeedKmPerSecond);
        tag.putDouble("OrbitalPhaseRadians", this.orbitalPhaseRadians);
        tag.putInt("MapColor", this.mapColor);
        tag.put("Generation", this.generationSettings.save());
        tag.put("OreVeinProfile", this.oreVeinProfile.save());
        ListTag moonsTag = new ListTag();
        this.moons.stream().map(MoonData::save).forEach(moonsTag::add);
        tag.put("Moons", moonsTag);
        CompoundTag mineralsTag = new CompoundTag();
        this.minerals.forEach(mineralsTag::putInt);
        tag.put("Minerals", mineralsTag);
        return tag;
    }

    public static PlanetData load(CompoundTag tag, String fallbackParentStar, int fallbackOrbitIndex) {
        Map<String, Integer> minerals = new LinkedHashMap<>();
        CompoundTag mineralsTag = tag.getCompound("Minerals");
        for (String key : mineralsTag.getAllKeys()) {
            minerals.put(key, Math.max(0, mineralsTag.getInt(key)));
        }
        double fallbackDistance = 0.35D * Math.pow(1.75D, Math.max(0, fallbackOrbitIndex));
        String parentStar = tag.contains("ParentStar") ? tag.getString("ParentStar") : fallbackParentStar;
        double distance = tag.contains("OrbitalDistanceAu") ? tag.getDouble("OrbitalDistanceAu") : fallbackDistance;
        PlanetGenerationSettings legacyGeneration = PlanetGenerationSettings.legacy(
                tag.getString("Name"),
                tag.getInt("GravityMilliG"),
                tag.getInt("TemperatureCelsius"),
                tag.getInt("OxygenPermille")
        );
        List<MoonData> moons = new ArrayList<>();
        ListTag moonsTag = tag.getList("Moons", Tag.TAG_COMPOUND);
        for (int index = 0; index < moonsTag.size(); index++) {
            moons.add(MoonData.load(moonsTag.getCompound(index), tag.getString("Name"), index));
        }
        PlanetData data = new PlanetData(
                tag.getString("Name"),
                PlanetEnvironment.byOrdinal(tag.getInt("Environment")),
                tag.getInt("GravityMilliG"),
                tag.getInt("TemperatureCelsius"),
                tag.getInt("OxygenPermille"),
                minerals,
                parentStar,
                tag.contains("RadiusEarths") ? tag.getDouble("RadiusEarths") : 1.0D,
                distance,
                tag.contains("OrbitalSpeedKmPerSecond")
                        ? tag.getDouble("OrbitalSpeedKmPerSecond")
                        : 29.78D / Math.sqrt(Math.max(0.01D, distance)),
                tag.contains("OrbitalPhaseRadians") ? tag.getDouble("OrbitalPhaseRadians") : fallbackOrbitIndex * 1.7D,
                tag.contains("MapColor") ? tag.getInt("MapColor") : 0x80B8FF,
                tag.contains("Generation")
                        ? PlanetGenerationSettings.load(tag.getCompound("Generation"), legacyGeneration)
                        : legacyGeneration,
                moons
        );
        data.setCustomName(tag.getString("CustomName"));
        data.oreVeinProfile = PlanetOreProfile.load(
                tag.getCompound("OreVeinProfile"),
                data.oreVeinProfile
        );
        if (tag.getBoolean("Explored")) {
            data.markExplored(tag.getInt("ArrivalX"), tag.getInt("ArrivalZ"));
        }
        return data;
    }

    private static double normalizeRadians(double radians) {
        double fullTurn = Math.PI * 2.0D;
        double normalized = radians % fullTurn;
        return normalized < 0.0D ? normalized + fullTurn : normalized;
    }
}
