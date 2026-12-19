package dev.spacedcore.space;

import java.math.BigInteger;

/** Immutable client-safe natural-satellite data. */
public record MoonSnapshot(
        String name,
        String customName,
        String parentPlanet,
        double radiusEarths,
        BigInteger massKilograms,
        double orbitalDistanceAu,
        double orbitalSpeedKmPerSecond,
        double orbitalPhaseRadians,
        int mapColor
) {
    public MoonSnapshot {
        massKilograms = CelestialMass.sanitize(massKilograms);
    }

    public static MoonSnapshot from(MoonData moon) {
        return new MoonSnapshot(
                moon.name(),
                moon.customName(),
                moon.parentPlanet(),
                moon.radiusEarths(),
                moon.massKilograms(),
                moon.orbitalDistanceAu(),
                moon.orbitalSpeedKmPerSecond(),
                moon.orbitalPhaseRadians(),
                moon.mapColor()
        );
    }
}
