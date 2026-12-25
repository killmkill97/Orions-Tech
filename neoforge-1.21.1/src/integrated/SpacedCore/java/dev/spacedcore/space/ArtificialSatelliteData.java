package dev.spacedcore.space;

import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/** Persistent orbital data for one player-deployed artificial satellite. */
public record ArtificialSatelliteData(
        UUID uuid,
        String systemName,
        String planetName,
        double orbitRadiusAu,
        double orbitalPeriodSeconds,
        double phaseRadians,
        long astronomicalRdu,
        String customName
) {
    private static final double AU_KILOMETERS = 149_597_870.7D;
    private static final double EARTH_RADIUS_KILOMETERS = 6_371.0D;
    private static final double GRAVITATIONAL_CONSTANT = 6.67430e-11D;
    /** Multipliers for the three supported deployment bands: low, middle, and far orbit. */
    private static final double[] ORBIT_BAND_MULTIPLIERS = {1.0D, 3.0D, 9.0D};

    public ArtificialSatelliteData {
        uuid = uuid == null ? UUID.randomUUID() : uuid;
        systemName = systemName == null ? "" : systemName;
        planetName = planetName == null ? "" : planetName;
        orbitRadiusAu = Double.isFinite(orbitRadiusAu) ? Math.max(1.0e-9D, orbitRadiusAu) : 1.0e-9D;
        orbitalPeriodSeconds = Double.isFinite(orbitalPeriodSeconds)
                ? Math.max(1.0D, orbitalPeriodSeconds) : 1.0D;
        phaseRadians = normalizeRadians(phaseRadians);
        astronomicalRdu = Math.max(0L, astronomicalRdu);
        customName = sanitizeName(customName);
    }

    public ArtificialSatelliteData(
            UUID uuid,
            String systemName,
            String planetName,
            double orbitRadiusAu,
            double orbitalPeriodSeconds,
            double phaseRadians
    ) {
        this(uuid, systemName, planetName, orbitRadiusAu, orbitalPeriodSeconds, phaseRadians, 0L, "");
    }

    public ArtificialSatelliteData(
            UUID uuid,
            String systemName,
            String planetName,
            double orbitRadiusAu,
            double orbitalPeriodSeconds,
            double phaseRadians,
            long astronomicalRdu
    ) {
        this(uuid, systemName, planetName, orbitRadiusAu, orbitalPeriodSeconds, phaseRadians, astronomicalRdu, "");
    }

    /** Backward-compatible constructor for callers that do not provide an identity. */
    public ArtificialSatelliteData(
            String systemName,
            String planetName,
            double orbitRadiusAu,
            double orbitalPeriodSeconds,
            double phaseRadians
    ) {
        this(UUID.randomUUID(), systemName, planetName, orbitRadiusAu, orbitalPeriodSeconds, phaseRadians, 0L, "");
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Uuid", this.uuid.toString());
        tag.putString("System", this.systemName);
        tag.putString("Planet", this.planetName);
        tag.putDouble("OrbitRadiusAu", this.orbitRadiusAu);
        tag.putDouble("OrbitalPeriodSeconds", this.orbitalPeriodSeconds);
        tag.putDouble("PhaseRadians", this.phaseRadians);
        tag.putLong("AstronomicalRdu", this.astronomicalRdu);
        tag.putString("CustomName", this.customName);
        return tag;
    }

    public static Optional<ArtificialSatelliteData> load(CompoundTag tag) {
        if (tag == null) return Optional.empty();
        String system = tag.getString("System");
        String planet = tag.getString("Planet");
        if (system.isBlank() || planet.isBlank()) return Optional.empty();
        UUID uuid;
        try {
            uuid = UUID.fromString(tag.getString("Uuid"));
        } catch (IllegalArgumentException exception) {
            // Satellites saved before UUID identities were introduced receive a
            // stable identity the next time the world is saved.
            uuid = UUID.randomUUID();
        }
        return Optional.of(new ArtificialSatelliteData(
                uuid,
                system,
                planet,
                tag.getDouble("OrbitRadiusAu"),
                tag.getDouble("OrbitalPeriodSeconds"),
                tag.getDouble("PhaseRadians"),
                tag.getLong(tag.contains("AstronomicalRdu") ? "AstronomicalRdu" : "DataBytes"),
                tag.getString("CustomName")
        ));
    }

    public ArtificialSatelliteData withAstronomicalRdu(long amount) {
        return new ArtificialSatelliteData(
                this.uuid,
                this.systemName,
                this.planetName,
                this.orbitRadiusAu,
                this.orbitalPeriodSeconds,
                this.phaseRadians,
                amount,
                this.customName
        );
    }

    public ArtificialSatelliteData withCustomName(String name) {
        return new ArtificialSatelliteData(
                this.uuid,
                this.systemName,
                this.planetName,
                this.orbitRadiusAu,
                this.orbitalPeriodSeconds,
                this.phaseRadians,
                this.astronomicalRdu,
                name
        );
    }

    public static ArtificialSatelliteData create(
            String systemName,
            String planetName,
            double radiusEarths,
            BigInteger massKilograms,
            net.minecraft.util.RandomSource random
    ) {
        return create(systemName, planetName, radiusEarths, massKilograms, 0, random);
    }

    /** Creates a satellite in one of the three orbital bands around its launch body. */
    public static ArtificialSatelliteData create(
            String systemName,
            String planetName,
            double radiusEarths,
            BigInteger massKilograms,
            int orbitBand,
            net.minecraft.util.RandomSource random
    ) {
        double bodyRadiusKm = Math.max(1.0D, radiusEarths) * EARTH_RADIUS_KILOMETERS;
        // Keep the satellite safely outside the body while retaining a compact,
        // readable orbit on the observatory's physically-scaled map.
        double baseOrbitRadiusKm = Math.max(bodyRadiusKm * 6.6D, bodyRadiusKm + 10_000.0D);
        int band = Math.max(0, Math.min(ORBIT_BAND_MULTIPLIERS.length - 1, orbitBand));
        double orbitRadiusKm = baseOrbitRadiusKm * ORBIT_BAND_MULTIPLIERS[band];
        double orbitRadiusMeters = orbitRadiusKm * 1_000.0D;
        double mass = Math.max(1.0D, CelestialMass.sanitize(massKilograms).doubleValue());
        double period = 2.0D * Math.PI
                * Math.sqrt((orbitRadiusMeters * orbitRadiusMeters * orbitRadiusMeters)
                / (GRAVITATIONAL_CONSTANT * mass));
        return new ArtificialSatelliteData(
                UUID.randomUUID(),
                systemName,
                planetName,
                orbitRadiusKm / AU_KILOMETERS,
                period,
                random == null ? 0.0D : random.nextDouble() * Math.PI * 2.0D,
                0L,
                ""
        );
    }

    private static String sanitizeName(String name) {
        if (name == null) {
            return "";
        }
        String trimmed = name.trim();
        return trimmed.length() <= 64 ? trimmed : trimmed.substring(0, 64);
    }

    /** Resolves the catalog identity of the body a rocket is launched from. */
    public static Optional<BodyIdentity> bodyAtDimension(MinecraftServer server, ResourceKey<Level> dimension) {
        if (server == null || dimension == null) return Optional.empty();
        var anchor = OrbitDimensions.find(server, dimension);
        if (anchor == null) return Optional.empty();
        var moon = anchor.moon();
        return Optional.of(new BodyIdentity(anchor.system(), anchor.name(),
                moon == null ? anchor.planet().radiusEarths() : moon.radiusEarths(),
                moon == null ? anchor.planet().massKilograms() : moon.massKilograms()));
    }

    private static double normalizeRadians(double radians) {
        if (!Double.isFinite(radians)) return 0.0D;
        double result = radians % (Math.PI * 2.0D);
        return result < 0.0D ? result + Math.PI * 2.0D : result;
    }

    public record BodyIdentity(
            String systemName,
            String planetName,
            double radiusEarths,
            BigInteger massKilograms
    ) {
    }

}
