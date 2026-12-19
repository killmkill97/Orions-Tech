package dev.spacedcore.space;

import java.util.List;
import java.math.BigInteger;

/** Immutable client-safe orbital and environment data for a starmap body. */
public record PlanetSnapshot(
        String name,
        String customName,
        String parentStar,
        double radiusEarths,
        BigInteger massKilograms,
        double orbitalDistanceAu,
        double orbitalSpeedKmPerSecond,
        double orbitalPhaseRadians,
        int mapColor,
        String planetType,
        String oreProfile,
        PlanetEnvironment environment,
        int gravityMilliG,
        int temperatureCelsius,
        int oxygenPermille,
        boolean explored,
        int iron,
        int gold,
        int titanium,
        int lithium,
        PlanetOreProfile oreVeinProfile,
        List<MoonSnapshot> moons
) {
    public PlanetSnapshot {
        massKilograms = CelestialMass.sanitize(massKilograms);
        oreVeinProfile = oreVeinProfile == null
                ? new PlanetOreProfile(BigInteger.ZERO, List.of())
                : oreVeinProfile;
        moons = List.copyOf(moons);
    }

    public static PlanetSnapshot from(PlanetData planet) {
        return new PlanetSnapshot(
                planet.name(),
                planet.customName(),
                planet.parentStar(),
                planet.radiusEarths(),
                planet.massKilograms(),
                planet.orbitalDistanceAu(),
                planet.orbitalSpeedKmPerSecond(),
                planet.orbitalPhaseRadians(),
                planet.mapColor(),
                planet.generationSettings().type().toString(),
                planet.generationSettings().oreProfile().toString(),
                planet.environment(),
                planet.gravityMilliG(),
                planet.temperatureCelsius(),
                planet.oxygenPermille(),
                planet.explored(),
                planet.mineralAbundance("iron"),
                planet.mineralAbundance("gold"),
                planet.mineralAbundance("titanium"),
                planet.mineralAbundance("lithium"),
                planet.oreVeinProfile(),
                planet.moons().stream().map(MoonSnapshot::from).toList()
        );
    }
}
