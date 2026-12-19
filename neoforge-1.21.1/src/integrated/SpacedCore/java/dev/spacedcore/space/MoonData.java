package dev.spacedcore.space;

import net.minecraft.nbt.CompoundTag;
import java.math.BigInteger;

/** Persistent orbital metadata for a natural satellite. */
public record MoonData(
        String name,
        String parentPlanet,
        double radiusEarths,
        double orbitalDistanceAu,
        double orbitalSpeedKmPerSecond,
        double orbitalPhaseRadians,
        int mapColor,
        String customName
) {
    public MoonData {
        name = name == null || name.isBlank() ? "unknown_moon" : name;
        parentPlanet = parentPlanet == null || parentPlanet.isBlank() ? "unknown" : parentPlanet;
        radiusEarths = Math.max(0.0001D, radiusEarths);
        orbitalDistanceAu = Math.max(0.000001D, orbitalDistanceAu);
        orbitalSpeedKmPerSecond = Math.max(0.0D, orbitalSpeedKmPerSecond);
        orbitalPhaseRadians = normalizeRadians(orbitalPhaseRadians);
        mapColor &= 0xFFFFFF;
        customName = SpaceDisplayName.sanitize(customName);
    }

    public BigInteger massKilograms() {
        return CelestialMass.fromMoonRadius(this.radiusEarths);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", this.name);
        tag.putString("ParentPlanet", this.parentPlanet);
        tag.putDouble("RadiusEarths", this.radiusEarths);
        tag.putDouble("OrbitalDistanceAu", this.orbitalDistanceAu);
        tag.putDouble("OrbitalSpeedKmPerSecond", this.orbitalSpeedKmPerSecond);
        tag.putDouble("OrbitalPhaseRadians", this.orbitalPhaseRadians);
        tag.putInt("MapColor", this.mapColor);
        tag.putString("CustomName", this.customName);
        return tag;
    }

    public static MoonData load(CompoundTag tag, String fallbackParentPlanet, int fallbackIndex) {
        return new MoonData(
                tag.getString("Name"),
                tag.contains("ParentPlanet") ? tag.getString("ParentPlanet") : fallbackParentPlanet,
                tag.contains("RadiusEarths") ? tag.getDouble("RadiusEarths") : 0.20D,
                tag.contains("OrbitalDistanceAu") ? tag.getDouble("OrbitalDistanceAu") : 0.001D * (fallbackIndex + 1),
                tag.contains("OrbitalSpeedKmPerSecond") ? tag.getDouble("OrbitalSpeedKmPerSecond") : 1.0D,
                tag.contains("OrbitalPhaseRadians") ? tag.getDouble("OrbitalPhaseRadians") : fallbackIndex * 1.7D,
                tag.contains("MapColor") ? tag.getInt("MapColor") : 0xB8B8B8,
                tag.getString("CustomName")
        );
    }

    public MoonData withCustomName(String name) {
        return new MoonData(
                this.name,
                this.parentPlanet,
                this.radiusEarths,
                this.orbitalDistanceAu,
                this.orbitalSpeedKmPerSecond,
                this.orbitalPhaseRadians,
                this.mapColor,
                name
        );
    }

    private static double normalizeRadians(double radians) {
        double fullTurn = Math.PI * 2.0D;
        double normalized = radians % fullTurn;
        return normalized < 0.0D ? normalized + fullTurn : normalized;
    }
}
