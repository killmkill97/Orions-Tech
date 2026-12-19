package dev.spacedcore.space;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** One discovered system, including planets and resources mined from the system. */
public final class StarSystemData {
    private final String name;
    private final List<PlanetData> planets;
    private final Map<String, Long> minedResources = new LinkedHashMap<>();
    private double mapXLightYears;
    private double mapYLightYears;
    private final double starRadiusEarths;
    private final double starMassSolar;
    private final int starColor;
    private final StarType starType;
    private final Map<String, Integer> starComposition;
    private final String fixedCatalogId;
    private final double distanceFromEarthLightYears;
    private String customName = "";

    public StarSystemData(
            String name,
            List<PlanetData> planets,
            double mapXLightYears,
            double mapYLightYears,
            double starRadiusEarths,
            double starMassSolar,
            int starColor,
            StarType starType,
            Map<String, Integer> starComposition
    ) {
        this(
                name,
                planets,
                mapXLightYears,
                mapYLightYears,
                Math.hypot(mapXLightYears, mapYLightYears),
                starRadiusEarths,
                starMassSolar,
                starColor,
                starType,
                starComposition,
                ""
        );
    }

    public StarSystemData(
            String name,
            List<PlanetData> planets,
            double mapXLightYears,
            double mapYLightYears,
            double distanceFromEarthLightYears,
            double starRadiusEarths,
            double starMassSolar,
            int starColor,
            StarType starType,
            Map<String, Integer> starComposition,
            String fixedCatalogId
    ) {
        this.name = name;
        this.starType = starType == null ? StarType.MAIN_SEQUENCE : starType;
        this.planets = new ArrayList<>(this.starType.supportsPlanets() ? planets : List.of());
        this.mapXLightYears = mapXLightYears;
        this.mapYLightYears = mapYLightYears;
        this.starRadiusEarths = Math.max(0.0001D, starRadiusEarths);
        this.starMassSolar = Math.max(0.001D, starMassSolar);
        this.starColor = starColor & 0xFFFFFF;
        this.starComposition = sanitizeComposition(this.starType, starComposition);
        this.fixedCatalogId = fixedCatalogId == null ? "" : fixedCatalogId;
        this.distanceFromEarthLightYears = Double.isFinite(distanceFromEarthLightYears)
                ? Math.max(0.0D, distanceFromEarthLightYears)
                : Math.hypot(mapXLightYears, mapYLightYears);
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

    public List<PlanetData> planets() {
        return List.copyOf(this.planets);
    }

    public PlanetData planet(int index) {
        return index >= 0 && index < this.planets.size() ? this.planets.get(index) : null;
    }

    public double mapXLightYears() {
        return this.mapXLightYears;
    }

    public double mapYLightYears() {
        return this.mapYLightYears;
    }

    public double starRadiusEarths() {
        return this.starRadiusEarths;
    }

    public double starMassSolar() {
        return this.starMassSolar;
    }

    /** Overflow-safe mass used by gameplay systems such as future interstellar mining. */
    public BigInteger massKilograms() {
        return CelestialMass.fromSolarMass(this.starMassSolar);
    }

    public int starColor() {
        return this.starColor;
    }

    public StarType starType() {
        return this.starType;
    }

    public Map<String, Integer> starComposition() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(this.starComposition));
    }

    public String fixedCatalogId() {
        return this.fixedCatalogId;
    }

    public double distanceFromEarthLightYears() {
        return Double.isFinite(this.distanceFromEarthLightYears)
                ? this.distanceFromEarthLightYears
                : Math.hypot(this.mapXLightYears, this.mapYLightYears);
    }

    public boolean hasMapPosition() {
        return Double.isFinite(this.mapXLightYears) && Double.isFinite(this.mapYLightYears)
                && Math.hypot(this.mapXLightYears, this.mapYLightYears) > 0.001D;
    }

    public void setMapPosition(double xLightYears, double yLightYears) {
        this.mapXLightYears = xLightYears;
        this.mapYLightYears = yLightYears;
    }

    public long mined(String mineral) {
        return Math.max(0L, this.minedResources.getOrDefault(mineral, 0L));
    }

    public void addMined(Map<String, Integer> result) {
        result.forEach((mineral, amount) -> {
            if (amount > 0) {
                this.minedResources.merge(mineral, (long) amount, StarSystemData::saturatingAdd);
            }
        });
    }

    private static long saturatingAdd(long left, long right) {
        if (right > 0L && left > Long.MAX_VALUE - right) {
            return Long.MAX_VALUE;
        }
        return left + right;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", this.name);
        tag.putString("CustomName", this.customName);
        tag.putDouble("MapXLightYears", this.mapXLightYears);
        tag.putDouble("MapYLightYears", this.mapYLightYears);
        tag.putDouble("StarRadiusEarths", this.starRadiusEarths);
        tag.putDouble("StarMassSolar", this.starMassSolar);
        tag.putInt("StarColor", this.starColor);
        tag.putString("StarType", this.starType.id());
        tag.putString("FixedCatalogId", this.fixedCatalogId);
        tag.putDouble("DistanceFromEarthLightYears", this.distanceFromEarthLightYears());
        CompoundTag compositionTag = new CompoundTag();
        this.starComposition.forEach(compositionTag::putInt);
        tag.put("StarComposition", compositionTag);
        ListTag planetsTag = new ListTag();
        this.planets.stream().map(PlanetData::save).forEach(planetsTag::add);
        tag.put("Planets", planetsTag);
        CompoundTag minedTag = new CompoundTag();
        this.minedResources.forEach(minedTag::putLong);
        tag.put("MinedResources", minedTag);
        return tag;
    }

    public static StarSystemData load(CompoundTag tag) {
        List<PlanetData> planets = new ArrayList<>();
        ListTag planetsTag = tag.getList("Planets", Tag.TAG_COMPOUND);
        for (int index = 0; index < planetsTag.size(); index++) {
            planets.add(PlanetData.load(planetsTag.getCompound(index), tag.getString("Name"), index));
        }
        StarType starType = StarType.byId(tag.getString("StarType"));
        Map<String, Integer> composition = new LinkedHashMap<>();
        CompoundTag compositionTag = tag.getCompound("StarComposition");
        for (String key : compositionTag.getAllKeys()) {
            composition.put(key, compositionTag.getInt(key));
        }
        double mapX = tag.contains("MapXLightYears") ? tag.getDouble("MapXLightYears") : Double.NaN;
        double mapY = tag.contains("MapYLightYears") ? tag.getDouble("MapYLightYears") : Double.NaN;
        String storedName = tag.getString("Name");
        String storedFixedId = tag.getString("FixedCatalogId");
        if (storedFixedId.isBlank() && FixedCelestialCatalog.isFixedId(storedName)) {
            storedFixedId = storedName;
        }
        StarSystemData data = new StarSystemData(
                storedName,
                planets,
                mapX,
                mapY,
                tag.contains("DistanceFromEarthLightYears")
                        ? tag.getDouble("DistanceFromEarthLightYears")
                        : Math.hypot(mapX, mapY),
                tag.contains("StarRadiusEarths") ? tag.getDouble("StarRadiusEarths") : 109.0D,
                tag.contains("StarMassSolar") ? tag.getDouble("StarMassSolar") : 1.0D,
                tag.contains("StarColor") ? tag.getInt("StarColor") : 0xFFF2B0,
                starType,
                composition,
                storedFixedId
        );
        data.setCustomName(tag.getString("CustomName"));
        CompoundTag minedTag = tag.getCompound("MinedResources");
        for (String key : minedTag.getAllKeys()) {
            data.minedResources.put(key, Math.max(0L, minedTag.getLong(key)));
        }
        return data;
    }

    private static Map<String, Integer> sanitizeComposition(StarType type, Map<String, Integer> values) {
        Map<String, Integer> source = values == null || values.isEmpty() ? type.defaultComposition() : values;
        LinkedHashMap<String, Integer> positive = new LinkedHashMap<>();
        List<String> preferredOrder = List.of(
                "hydrogen", "helium", "heavy_elements", "carbon", "oxygen",
                "silicon", "iron", "singularity", "neutron_matter", "protons", "electrons"
        );
        for (String key : preferredOrder) {
            Integer value = source.get(key);
            if (value != null && value > 0) {
                positive.put(key, value);
            }
        }
        long total = 0L;
        for (int value : positive.values()) {
            total += value;
        }
        for (Map.Entry<String, Integer> entry : source.entrySet()) {
            if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null
                    && entry.getValue() > 0 && !positive.containsKey(entry.getKey())) {
                positive.put(entry.getKey(), entry.getValue());
                total += entry.getValue();
            }
        }
        if (positive.isEmpty() || total <= 0L) {
            return new LinkedHashMap<>(type.defaultComposition());
        }
        LinkedHashMap<String, Integer> normalized = new LinkedHashMap<>();
        int remaining = 100;
        int index = 0;
        for (Map.Entry<String, Integer> entry : positive.entrySet()) {
            int percentage = ++index == positive.size()
                    ? remaining
                    : Math.max(0, Math.min(remaining, (int) Math.round(entry.getValue() * 100.0D / total)));
            normalized.put(entry.getKey(), percentage);
            remaining -= percentage;
        }
        return normalized;
    }
}
