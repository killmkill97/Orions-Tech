package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.PlanetEnvironment;
import dev.spacedcore.space.PlanetSnapshot;
import dev.spacedcore.space.MoonSnapshot;
import dev.spacedcore.space.SpaceCatalogSnapshot;
import dev.spacedcore.space.StarSystemSnapshot;
import dev.spacedcore.space.StarType;
import dev.spacedcore.space.CelestialMass;
import dev.spacedcore.space.PlanetOreProfile;
import dev.spacedcore.space.PlanetOreVein;
import dev.spacedcore.space.SpaceIndustrySnapshot;
import dev.spacedcore.space.ArtificialSatelliteData;
import dev.spacedcore.space.SolarSystemCatalog;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Sends all discovered orbital map entries to an observatory client. */
public record SpaceCatalogPayload(SpaceCatalogSnapshot catalog) implements CustomPacketPayload {
    public static final Type<SpaceCatalogPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "space_catalog")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, SpaceCatalogPayload> STREAM_CODEC =
            StreamCodec.of(SpaceCatalogPayload::write, SpaceCatalogPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, SpaceCatalogPayload payload) {
        List<StarSystemSnapshot> systems = payload.catalog.systems();
        buffer.writeVarInt(systems.size());
        for (StarSystemSnapshot system : systems) {
            buffer.writeVarInt(system.serverIndex() + 1);
            buffer.writeUtf(system.name(), 64);
            buffer.writeUtf(system.customName(), 64);
            buffer.writeUtf(system.fixedCatalogId(), 64);
            buffer.writeDouble(system.mapXLightYears());
            buffer.writeDouble(system.mapYLightYears());
            buffer.writeDouble(system.distanceFromEarthLightYears());
            buffer.writeDouble(system.starRadiusEarths());
            buffer.writeUtf(system.massKilograms().toString(), 128);
            buffer.writeDouble(system.starMassSolar());
            buffer.writeInt(system.starColor());
            buffer.writeUtf(system.starType().id(), 32);
            buffer.writeVarInt(system.starComposition().size());
            for (Map.Entry<String, Integer> component : system.starComposition().entrySet()) {
                buffer.writeUtf(component.getKey(), 48);
                buffer.writeVarInt(component.getValue());
            }
            buffer.writeBoolean(system.solar());
            buffer.writeVarInt(system.planets().size());
            for (PlanetSnapshot planet : system.planets()) {
                buffer.writeUtf(planet.name(), 64);
                buffer.writeUtf(planet.customName(), 64);
                buffer.writeUtf(planet.parentStar(), 64);
                buffer.writeDouble(planet.radiusEarths());
                buffer.writeUtf(planet.massKilograms().toString(), 128);
                buffer.writeDouble(planet.orbitalDistanceAu());
                buffer.writeDouble(planet.orbitalSpeedKmPerSecond());
                buffer.writeDouble(planet.orbitalPhaseRadians());
                buffer.writeInt(planet.mapColor());
                buffer.writeUtf(planet.planetType(), 128);
                buffer.writeUtf(planet.oreProfile(), 128);
                buffer.writeVarInt(planet.environment().ordinal());
                buffer.writeVarInt(planet.gravityMilliG());
                buffer.writeInt(planet.temperatureCelsius());
                buffer.writeVarInt(planet.oxygenPermille());
                buffer.writeBoolean(planet.explored());
                buffer.writeVarInt(planet.iron());
                buffer.writeVarInt(planet.gold());
                buffer.writeVarInt(planet.titanium());
                buffer.writeVarInt(planet.lithium());
                writeOreProfile(buffer, planet.oreVeinProfile());
                buffer.writeVarInt(planet.moons().size());
                for (MoonSnapshot moon : planet.moons()) {
                    buffer.writeUtf(moon.name(), 64);
                    buffer.writeUtf(moon.customName(), 64);
                    buffer.writeUtf(moon.parentPlanet(), 64);
                    buffer.writeDouble(moon.radiusEarths());
                    buffer.writeUtf(moon.massKilograms().toString(), 128);
                    buffer.writeDouble(moon.orbitalDistanceAu());
                    buffer.writeDouble(moon.orbitalSpeedKmPerSecond());
                    buffer.writeDouble(moon.orbitalPhaseRadians());
                    buffer.writeInt(moon.mapColor());
                }
            }
        }
        buffer.writeVarInt(payload.catalog.solarPlanetRevealMask());
        List<ArtificialSatelliteData> satellites = payload.catalog.satellites();
        buffer.writeVarInt(Math.min(8_192, satellites.size()));
        for (ArtificialSatelliteData satellite : satellites) {
            buffer.writeUtf(satellite.uuid().toString(), 36);
            buffer.writeUtf(satellite.systemName(), 64);
            buffer.writeUtf(satellite.planetName(), 64);
            buffer.writeDouble(satellite.orbitRadiusAu());
            buffer.writeDouble(satellite.orbitalPeriodSeconds());
            buffer.writeDouble(satellite.phaseRadians());
            buffer.writeLong(satellite.astronomicalRdu());
            buffer.writeUtf(satellite.customName(), 64);
        }
        writeIndustry(buffer, payload.catalog.industry());
    }

    private static SpaceCatalogPayload read(RegistryFriendlyByteBuf buffer) {
        int systemCount = Math.min(16_384, Math.max(0, buffer.readVarInt()));
        List<StarSystemSnapshot> systems = new ArrayList<>(systemCount);
        for (int systemIndex = 0; systemIndex < systemCount; systemIndex++) {
            int serverIndex = buffer.readVarInt() - 1;
            String name = buffer.readUtf(64);
            String customName = buffer.readUtf(64);
            String fixedCatalogId = buffer.readUtf(64);
            double x = buffer.readDouble();
            double y = buffer.readDouble();
            double distanceFromEarthLightYears = buffer.readDouble();
            double radius = buffer.readDouble();
            java.math.BigInteger massKilograms = CelestialMass.parseKilograms(buffer.readUtf(128));
            double mass = buffer.readDouble();
            int color = buffer.readInt();
            StarType starType = StarType.byId(buffer.readUtf(32));
            int componentCount = Math.min(32, Math.max(0, buffer.readVarInt()));
            Map<String, Integer> composition = new LinkedHashMap<>();
            for (int componentIndex = 0; componentIndex < componentCount; componentIndex++) {
                composition.put(buffer.readUtf(48), Math.max(0, Math.min(100, buffer.readVarInt())));
            }
            boolean solar = buffer.readBoolean();
            int planetCount = Math.min(26, Math.max(0, buffer.readVarInt()));
            List<PlanetSnapshot> planets = new ArrayList<>(planetCount);
            for (int planetIndex = 0; planetIndex < planetCount; planetIndex++) {
                String planetName = buffer.readUtf(64);
                String planetCustomName = buffer.readUtf(64);
                String parentStar = buffer.readUtf(64);
                double planetRadius = buffer.readDouble();
                java.math.BigInteger planetMassKilograms = CelestialMass.parseKilograms(buffer.readUtf(128));
                double orbitalDistance = buffer.readDouble();
                double orbitalSpeed = buffer.readDouble();
                double orbitalPhase = buffer.readDouble();
                int planetColor = buffer.readInt();
                String planetType = buffer.readUtf(128);
                String oreProfile = buffer.readUtf(128);
                PlanetEnvironment environment = PlanetEnvironment.byOrdinal(buffer.readVarInt());
                int gravity = buffer.readVarInt();
                int temperature = buffer.readInt();
                int oxygen = buffer.readVarInt();
                boolean explored = buffer.readBoolean();
                int iron = buffer.readVarInt();
                int gold = buffer.readVarInt();
                int titanium = buffer.readVarInt();
                int lithium = buffer.readVarInt();
                PlanetOreProfile oreVeinProfile = readOreProfile(buffer);
                int moonCount = Math.min(32, Math.max(0, buffer.readVarInt()));
                List<MoonSnapshot> moons = new ArrayList<>(moonCount);
                for (int moonIndex = 0; moonIndex < moonCount; moonIndex++) {
                    moons.add(new MoonSnapshot(
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readDouble(),
                            CelestialMass.parseKilograms(buffer.readUtf(128)),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readInt()
                    ));
                }
                planets.add(new PlanetSnapshot(
                        planetName,
                        planetCustomName,
                        parentStar,
                        planetRadius,
                        planetMassKilograms,
                        orbitalDistance,
                        orbitalSpeed,
                        orbitalPhase,
                        planetColor,
                        planetType,
                        oreProfile,
                        environment,
                        gravity,
                        temperature,
                        oxygen,
                        explored,
                        iron,
                        gold,
                        titanium,
                        lithium,
                        oreVeinProfile,
                        moons
                ));
            }
            systems.add(new StarSystemSnapshot(
                    serverIndex,
                    name,
                    customName,
                    fixedCatalogId,
                    x,
                    y,
                    distanceFromEarthLightYears,
                    radius,
                    massKilograms,
                    mass,
                    color,
                    starType,
                    composition,
                    solar,
                    planets
            ));
        }
        int solarPlanetRevealMask = SolarSystemCatalog.sanitizeRevealMask(buffer.readVarInt());
        int satelliteCount = Math.min(8_192, Math.max(0, buffer.readVarInt()));
        List<ArtificialSatelliteData> satellites = new ArrayList<>(satelliteCount);
        for (int index = 0; index < satelliteCount; index++) {
            UUID uuid;
            try {
                uuid = UUID.fromString(buffer.readUtf(36));
            } catch (IllegalArgumentException exception) {
                uuid = UUID.randomUUID();
            }
            satellites.add(new ArtificialSatelliteData(
                    uuid,
                    buffer.readUtf(64),
                    buffer.readUtf(64),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readLong(),
                    buffer.readUtf(64)
            ));
        }
        return new SpaceCatalogPayload(new SpaceCatalogSnapshot(
                systems,
                readIndustry(buffer),
                solarPlanetRevealMask,
                satellites
        ));
    }

    private static void writeIndustry(RegistryFriendlyByteBuf buffer, SpaceIndustrySnapshot industry) {
        buffer.writeVarInt(industry.miningSites().size());
        for (Map.Entry<String, SpaceIndustrySnapshot.MiningSiteSnapshot> entry : industry.miningSites().entrySet()) {
            buffer.writeUtf(entry.getKey(), 64);
            SpaceIndustrySnapshot.MiningSiteSnapshot site = entry.getValue();
            buffer.writeBoolean(site.active());
            writeBigInteger(buffer, site.initialPlanetMassKilograms());
            writeBigInteger(buffer, site.remainingPlanetMassKilograms());
            writeResourceMap(buffer, site.storage());
        }
        buffer.writeVarInt(industry.logisticsCenters().size());
        for (Map.Entry<String, SpaceIndustrySnapshot.LogisticsCenterSnapshot> entry : industry.logisticsCenters().entrySet()) {
            buffer.writeUtf(entry.getKey(), 64);
            writeResourceMap(buffer, entry.getValue().storage());
        }
        buffer.writeBoolean(industry.solarLogisticsInstalled());
        writeResourceMap(buffer, industry.solarStorage());
        buffer.writeVarInt(industry.cargoShips());
        SpaceIndustrySnapshot.CargoTransportSnapshot transport = industry.transport();
        buffer.writeBoolean(transport.active());
        buffer.writeUtf(transport.targetSystem(), 64);
        buffer.writeUtf(transport.targetPlanet(), 64);
        buffer.writeUtf(transport.resource(), 48);
        writeBigInteger(buffer, transport.kilograms());
        buffer.writeBoolean(transport.loaded());
        buffer.writeVarLong(transport.progressTicks());
        buffer.writeVarLong(transport.durationTicks());
        buffer.writeBoolean(transport.cancelled());
        buffer.writeVarLong(transport.cancelStartTick());
        buffer.writeVarLong(transport.cancelReturnTicks());
    }

    private static SpaceIndustrySnapshot readIndustry(RegistryFriendlyByteBuf buffer) {
        int miningCount = Math.min(4_096, Math.max(0, buffer.readVarInt()));
        Map<String, SpaceIndustrySnapshot.MiningSiteSnapshot> mining = new LinkedHashMap<>();
        for (int index = 0; index < miningCount; index++) {
            mining.put(buffer.readUtf(64), new SpaceIndustrySnapshot.MiningSiteSnapshot(
                    buffer.readBoolean(), readBigInteger(buffer), readBigInteger(buffer), readResourceMap(buffer)
            ));
        }
        int logisticsCount = Math.min(16_384, Math.max(0, buffer.readVarInt()));
        Map<String, SpaceIndustrySnapshot.LogisticsCenterSnapshot> logistics = new LinkedHashMap<>();
        for (int index = 0; index < logisticsCount; index++) {
            logistics.put(buffer.readUtf(64), new SpaceIndustrySnapshot.LogisticsCenterSnapshot(readResourceMap(buffer)));
        }
        boolean solarInstalled = buffer.readBoolean();
        Map<String, BigInteger> solarStorage = readResourceMap(buffer);
        int ships = Math.max(0, buffer.readVarInt());
        SpaceIndustrySnapshot.CargoTransportSnapshot transport = new SpaceIndustrySnapshot.CargoTransportSnapshot(
                buffer.readBoolean(), buffer.readUtf(64), buffer.readUtf(64), buffer.readUtf(48), readBigInteger(buffer),
                buffer.readBoolean(), buffer.readVarLong(), buffer.readVarLong(), buffer.readBoolean(),
                buffer.readVarLong(), buffer.readVarLong()
        );
        return new SpaceIndustrySnapshot(mining, logistics, solarInstalled, solarStorage, ships, transport);
    }

    private static void writeResourceMap(RegistryFriendlyByteBuf buffer, Map<String, BigInteger> resources) {
        buffer.writeVarInt(resources.size());
        for (Map.Entry<String, BigInteger> entry : resources.entrySet()) {
            buffer.writeUtf(entry.getKey(), 48);
            writeBigInteger(buffer, entry.getValue());
        }
    }

    private static Map<String, BigInteger> readResourceMap(RegistryFriendlyByteBuf buffer) {
        int count = Math.min(128, Math.max(0, buffer.readVarInt()));
        Map<String, BigInteger> resources = new LinkedHashMap<>();
        for (int index = 0; index < count; index++) {
            resources.put(buffer.readUtf(48), readBigInteger(buffer));
        }
        return resources;
    }

    private static void writeBigInteger(RegistryFriendlyByteBuf buffer, BigInteger value) {
        buffer.writeUtf(CelestialMass.sanitize(value).toString(), 128);
    }

    private static BigInteger readBigInteger(RegistryFriendlyByteBuf buffer) {
        return CelestialMass.parseKilograms(buffer.readUtf(128));
    }

    private static void writeOreProfile(RegistryFriendlyByteBuf buffer, PlanetOreProfile profile) {
        buffer.writeUtf(profile.totalReserveKilograms().toString(), 128);
        buffer.writeVarInt(profile.veins().size());
        for (PlanetOreVein vein : profile.veins()) {
            buffer.writeUtf(vein.id(), 64);
            buffer.writeUtf(vein.rarity().id(), 24);
            buffer.writeVarInt(vein.shareBasisPoints());
            buffer.writeUtf(vein.massKilograms().toString(), 128);
            buffer.writeVarInt(vein.materials().size());
            for (String material : vein.materials()) {
                buffer.writeUtf(material, 48);
            }
        }
    }

    private static PlanetOreProfile readOreProfile(RegistryFriendlyByteBuf buffer) {
        java.math.BigInteger totalReserve = CelestialMass.parseKilograms(buffer.readUtf(128));
        int veinCount = Math.min(32, Math.max(0, buffer.readVarInt()));
        List<PlanetOreVein> veins = new ArrayList<>(veinCount);
        for (int veinIndex = 0; veinIndex < veinCount; veinIndex++) {
            String id = buffer.readUtf(64);
            PlanetOreVein.Rarity rarity = PlanetOreVein.Rarity.byId(buffer.readUtf(24));
            int shareBasisPoints = buffer.readVarInt();
            java.math.BigInteger mass = CelestialMass.parseKilograms(buffer.readUtf(128));
            int materialCount = Math.min(8, Math.max(0, buffer.readVarInt()));
            List<String> materials = new ArrayList<>(materialCount);
            for (int materialIndex = 0; materialIndex < materialCount; materialIndex++) {
                materials.add(buffer.readUtf(48));
            }
            veins.add(new PlanetOreVein(id, rarity, materials, shareBasisPoints, mass));
        }
        return new PlanetOreProfile(totalReserve, veins);
    }
}
