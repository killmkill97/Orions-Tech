package dev.spacedcore.space;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.math.BigInteger;

/** Immutable starmap entry. Server index is -1 for the built-in Solar System. */
public record StarSystemSnapshot(
        int serverIndex,
        String name,
        String customName,
        String fixedCatalogId,
        double mapXLightYears,
        double mapYLightYears,
        double distanceFromEarthLightYears,
        double starRadiusEarths,
        BigInteger massKilograms,
        double starMassSolar,
        int starColor,
        StarType starType,
        Map<String, Integer> starComposition,
        boolean solar,
        List<PlanetSnapshot> planets
) {
    public StarSystemSnapshot {
        starType = starType == null ? StarType.MAIN_SEQUENCE : starType;
        massKilograms = CelestialMass.sanitize(massKilograms);
        starComposition = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(starComposition));
        planets = List.copyOf(planets);
    }

    public static StarSystemSnapshot from(int serverIndex, StarSystemData system) {
        return new StarSystemSnapshot(
                serverIndex,
                system.name(),
                system.customName(),
                system.fixedCatalogId(),
                system.mapXLightYears(),
                system.mapYLightYears(),
                system.distanceFromEarthLightYears(),
                system.starRadiusEarths(),
                system.massKilograms(),
                system.starMassSolar(),
                system.starColor(),
                system.starType(),
                system.starComposition(),
                false,
                system.planets().stream().map(PlanetSnapshot::from).toList()
        );
    }
}
