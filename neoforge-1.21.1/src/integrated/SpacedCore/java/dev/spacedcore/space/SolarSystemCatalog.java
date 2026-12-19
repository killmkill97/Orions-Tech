package dev.spacedcore.space;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.List;

/** Real Solar System scale values: Earth radius = 1, distance in AU, speed in km/s. */
public final class SolarSystemCatalog {
    public static final int EARTH_INDEX = 2;
    /** Eight real planets plus the six fixed fictional Oort-cloud destinations. */
    public static final int SOLAR_PLANET_COUNT = 14;
    /** The Sun is always visible; Earth is the only planet known before observation. */
    public static final int DEFAULT_REVEALED_PLANET_MASK = 1 << EARTH_INDEX;
    private static final double KILOMETERS_PER_AU = 149_597_870.7D;
    private static final double EARTH_MEAN_RADIUS_KILOMETERS = 6_371.0D;
    private static final double SECONDS_PER_DAY = 86_400.0D;
    /** SI gravitational constant converted to km^3 kg^-1 s^-2. */
    private static final BigDecimal GRAVITATIONAL_CONSTANT_KM3_PER_KG_S2 = new BigDecimal("6.67430E-20");

    private SolarSystemCatalog() {
    }

    public static StarSystemSnapshot snapshot() {
        return new StarSystemSnapshot(
                -1,
                "sol",
                "",
                "sol",
                0.0D,
                0.0D,
                0.0D,
                109.076D,
                CelestialMass.SOLAR_MASS_KILOGRAMS,
                1.0D,
                0xFFF1A8,
                StarType.MAIN_SEQUENCE,
                java.util.Map.of("hydrogen", 74, "helium", 24, "heavy_elements", 2),
                true,
                List.of(
                        // Mean heliocentric longitudes at the J2000.0 epoch (JPL/NASA
                        // orbital-element convention), in radians.
                        planet("mercury", 0.383D, 0.387098D, 47.36D, Math.toRadians(252.25084D), 0xA7A7A7, 378, 167, 0),
                        planet("venus", 0.949D, 0.723332D, 35.02D, Math.toRadians(181.97973D), 0xD9B27C, 907, 464, 0),
                        planet("earth", 1.0D, 1.0D, 29.78D, Math.toRadians(100.46435D), 0x4F91D9, 1_000, 15, 209),
                        planet("mars", 0.532D, 1.523679D, 24.07D, Math.toRadians(355.45332D), 0xC96D45, 377, -63, 1),
                        planet("jupiter", 11.209D, 5.2044D, 13.07D, Math.toRadians(34.40438D), 0xD8C19F, 2_528, -110, 0),
                        planet("saturn", 9.449D, 9.5826D, 9.68D, Math.toRadians(49.94432D), 0xDCCB87, 1_065, -140, 0),
                        planet("uranus", 4.007D, 19.2184D, 6.80D, Math.toRadians(313.23218D), 0x77C8D5, 886, -195, 0),
                        planet("neptune", 3.883D, 30.11D, 5.43D, Math.toRadians(304.88003D), 0x4C72C9, 1_137, -200, 0),
                        // Fixed fictional destinations. Their distances keep them in the
                        // observatory's Oort-cloud band (2,000-100,000 AU) and their
                        // orbital speeds use the same solar Kepler approximation as the
                        // procedural catalog. Nox and Mox deliberately share a nearby
                        // phase so they appear as a paired system on the map.
                        // Nox and Mox are intentionally near-equal worlds: Nox is
                        // about 1.49x the mass of Mox, so their barycenter lies between them.
                        fictionalPlanet("nox", 1.20D, 3_230.0D, 1.18D, 0x252A45,
                                "orionstech:oort_dark", 1_200, -230),
                        fictionalPlanet("mox", 0.88D, 3_230.0D, 1.18D, 0x765B9A,
                                "orionstech:oort_dwarf", 1_500, -250),
                        fictionalPlanet("nitraum", 1.80D, 4_800.0D, 2.34D, 0xB94C67,
                                "orionstech:toxic_chemical", 2_200, -120),
                        // Correct canonical name: Bariteus (not Bariteum).
                        fictionalPlanet("bariteus", 0.78D, 7_500.0D, 3.06D, 0xBFD8E8,
                                "orionstech:cryogenic", 650, -270),
                        fictionalPlanet("obnubilatio", 7.50D, 15_000.0D, 4.64D, 0x5C6578,
                                "orionstech:supercritical_gas", 2_800, -60),
                        fictionalPlanet("farthest_planet", 0.90D, 90_000.0D, 5.86D, 0xB8D8F0,
                                "orionstech:outer_icy", 720, -273)
                )
        );
    }

    public static boolean isEarth(int planetIndex) {
        return planetIndex == EARTH_INDEX;
    }

    public static int sanitizeRevealMask(int mask) {
        int validBits = (1 << SOLAR_PLANET_COUNT) - 1;
        return (mask & validBits) | DEFAULT_REVEALED_PLANET_MASK;
    }

    public static boolean isPlanetRevealed(int revealMask, int planetIndex) {
        return planetIndex >= 0
                && planetIndex < SOLAR_PLANET_COUNT
                && (sanitizeRevealMask(revealMask) & (1 << planetIndex)) != 0;
    }

    /** Returns the physical binary orbit for Nox or Mox, or {@code null} otherwise. */
    public static BinaryOrbit binaryOrbit(String memberName) {
        if (!"nox".equals(memberName) && !"mox".equals(memberName)) {
            return null;
        }
        double noxMass = CelestialMass.fromPlanetParameters(1_200, 1.20D).doubleValue();
        double moxMass = CelestialMass.fromPlanetParameters(1_500, 0.88D).doubleValue();
        double totalMass = noxMass + moxMass;
        double separationAu = 0.020D;
        double separationKilometers = separationAu * KILOMETERS_PER_AU;
        double relativeAngularVelocity = Math.sqrt(
                GRAVITATIONAL_CONSTANT_KM3_PER_KG_S2.doubleValue() * totalMass
                        / Math.pow(separationKilometers, 3.0D)
        );
        boolean nox = "nox".equals(memberName);
        double bodySemimajorAxisAu = separationAu * (nox ? moxMass : noxMass) / totalMass;
        return new BinaryOrbit(
                3_230.0D,
                29.78D / Math.sqrt(3_230.0D),
                1.18D,
                separationAu,
                bodySemimajorAxisAu,
                relativeAngularVelocity,
                nox ? 0.30D : 0.30D + Math.PI
        );
    }

    private static PlanetSnapshot planet(
            String name,
            double radiusEarths,
            double distanceAu,
            double speedKmPerSecond,
            double phase,
            int color,
            int gravityMilliG,
            int temperatureCelsius,
            int oxygenPermille
    ) {
        return new PlanetSnapshot(
                name,
                "",
                "sun",
                radiusEarths,
                CelestialMass.fromPlanetParameters(gravityMilliG, radiusEarths),
                distanceAu,
                speedKmPerSecond,
                phase,
                color,
                solarPlanetType(name),
                "orionstech:balanced",
                PlanetEnvironment.OVERWORLD,
                gravityMilliG,
                temperatureCelsius,
                oxygenPermille,
                name.equals("earth"),
                0,
                0,
                0,
                0,
                PlanetOreProfile.generate(
                        name.hashCode(),
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("orionstech", solarPlanetType(name).substring("orionstech:".length())),
                        CelestialMass.fromPlanetParameters(gravityMilliG, radiusEarths)
                ),
                solarMoons(name)
        );
    }

    /** Builds one immutable fixed entry for the fictional Oort-cloud destinations. */
    private static PlanetSnapshot fictionalPlanet(
            String name,
            double radiusEarths,
            double distanceAu,
            double phase,
            int color,
            String planetType,
            int gravityMilliG,
            int temperatureCelsius
    ) {
        BigInteger mass = CelestialMass.fromPlanetParameters(gravityMilliG, radiusEarths);
        net.minecraft.resources.ResourceLocation typeId = net.minecraft.resources.ResourceLocation.parse(planetType);
        return new PlanetSnapshot(
                name,
                "",
                "sun",
                radiusEarths,
                mass,
                distanceAu,
                29.78D / Math.sqrt(distanceAu),
                phase,
                color,
                planetType,
                "orionstech:balanced",
                PlanetEnvironment.OVERWORLD,
                gravityMilliG,
                temperatureCelsius,
                0,
                false,
                0,
                0,
                0,
                0,
                PlanetOreProfile.generate(name.hashCode(), typeId, mass),
                List.of()
        );
    }

    /**
     * Mean satellite values from JPL Solar System Dynamics physical-parameter and
     * mean-element tables. Distances are converted from km to AU and speed is the
     * mean circular speed implied by the listed semimajor axis and period.
     */
    private static List<MoonSnapshot> solarMoons(String planetName) {
        return switch (planetName) {
            case "earth" -> List.of(
                    moon("moon", "earth", 1_737.4D, 4_902.800D, 384_400.0D, 27.322D, 135.27D, 0xB9B9B9)
            );
            case "mars" -> List.of(
                    moon("phobos", "mars", 11.08D, 0.0007087D, 9_375.0D, 0.3187D, 189.7D, 0x6D6661),
                    moon("deimos", "mars", 6.20D, 0.0000962D, 23_457.0D, 1.2625D, 205.0D, 0x8A8176)
            );
            case "jupiter" -> List.of(
                    moon("io", "jupiter", 1_821.49D, 5_959.91547D, 421_800.0D, 1.762732D, 330.9D, 0xE6C65A),
                    moon("europa", "jupiter", 1_560.80D, 3_202.71210D, 671_100.0D, 3.525463D, 345.4D, 0xC8B39A),
                    moon("ganymede", "jupiter", 2_631.20D, 9_887.83275D, 1_070_400.0D, 7.155588D, 324.8D, 0xA88D72),
                    moon("callisto", "jupiter", 2_410.30D, 7_179.28340D, 1_882_700.0D, 16.690440D, 87.4D, 0x786E63)
            );
            case "saturn" -> List.of(
                    moon("enceladus", "saturn", 252.10D, 7.21037D, 238_400.0D, 1.370218D, 57.0D, 0xDDEBFA),
                    moon("rhea", "saturn", 763.50D, 153.94175D, 527_200.0D, 4.517503D, 31.5D, 0xB8B0A8),
                    moon("titan", "saturn", 2_574.76D, 8_978.13710D, 1_221_900.0D, 15.945448D, 11.7D, 0xD19B55),
                    moon("iapetus", "saturn", 734.30D, 120.51511D, 3_561_700.0D, 79.331002D, 74.8D, 0x6B625A)
            );
            case "uranus" -> List.of(
                    moon("miranda", "uranus", 235.80D, 4.3D, 129_846.0D, 1.413479D, 73.0D, 0xACB8C4),
                    moon("umbriel", "uranus", 584.70D, 85.1D, 265_986.0D, 4.144177D, 253.0D, 0x6C7279),
                    moon("titania", "uranus", 788.90D, 226.9D, 436_298.0D, 8.705869D, 68.1D, 0xA8B9B5),
                    moon("oberon", "uranus", 761.40D, 205.3D, 583_511.0D, 13.463237D, 143.6D, 0x7F8E8C)
            );
            case "neptune" -> List.of(
                    moon("larissa", "neptune", 96.00D, 0.25484D, 73_500.0D, 0.554989D, 165.5D, 0x7A7070),
                    moon("proteus", "neptune", 208.00D, 2.58342D, 117_600.0D, 1.122315D, 276.8D, 0x6E6D6B),
                    moon("triton", "neptune", 1_352.60D, 1_428.49546D, 354_800.0D, 5.876994D, 63.0D, 0xB6B4C7),
                    // JPL lists Nereid's GM as unavailable; 2.06 km^3/s^2 is the
                    // NASA tabulated estimate used with its measured 170 km radius.
                    moon("nereid", "neptune", 170.00D, 2.06D, 5_513_900.0D, 360.133039D, 318.5D, 0x7C7A86)
            );
            case "obnubilatio" -> List.of(
                    // Usia is deliberately distant from its supercritical-gas primary.
                    moon("usia", "obnubilatio", 6_050.0D, 352_000.0D, 0.18D * KILOMETERS_PER_AU,
                            1_282.486D, 218.0D, 0x78A9C5),
                    // Discedo is a lunar-mass descendant orbiting Usia comparatively close.
                    moon("discedo", "usia", 1_737.4D, 4_902.800D, 384_400.0D,
                            27.322D, 42.0D, 0xB4B8C2)
            );
            default -> List.of();
        };
    }

    private static MoonSnapshot moon(
            String name,
            String parentPlanet,
            double meanRadiusKilometers,
            double gmKilometersCubedPerSecondSquared,
            double semimajorAxisKilometers,
            double orbitalPeriodDays,
            double meanAnomalyDegrees,
            int mapColor
    ) {
        double orbitalSpeed = 2.0D * Math.PI * semimajorAxisKilometers
                / (orbitalPeriodDays * SECONDS_PER_DAY);
        return new MoonSnapshot(
                name,
                "",
                parentPlanet,
                meanRadiusKilometers / EARTH_MEAN_RADIUS_KILOMETERS,
                massFromGm(gmKilometersCubedPerSecondSquared),
                semimajorAxisKilometers / KILOMETERS_PER_AU,
                orbitalSpeed,
                Math.toRadians(meanAnomalyDegrees),
                mapColor
        );
    }

    private static BigInteger massFromGm(double gmKilometersCubedPerSecondSquared) {
        if (!Double.isFinite(gmKilometersCubedPerSecondSquared) || gmKilometersCubedPerSecondSquared <= 0.0D) {
            return BigInteger.ZERO;
        }
        return BigDecimal.valueOf(gmKilometersCubedPerSecondSquared)
                .divide(GRAVITATIONAL_CONSTANT_KM3_PER_KG_S2, 0, RoundingMode.HALF_UP)
                .toBigInteger();
    }

    public record BinaryOrbit(
            double centerDistanceAu,
            double centerOrbitalSpeedKmPerSecond,
            double centerOrbitalPhaseRadians,
            double separationAu,
            double bodySemimajorAxisAu,
            double relativeAngularVelocityRadiansPerSecond,
            double relativePhaseRadians
    ) {
    }

    private static String solarPlanetType(String name) {
        return switch (name) {
            case "jupiter", "saturn", "uranus", "neptune" -> "orionstech:gas_giant";
            case "earth" -> "orionstech:oceanic";
            case "mercury" -> "orionstech:cratered";
            case "venus" -> "orionstech:toxic";
            default -> "orionstech:rocky";
        };
    }
}
