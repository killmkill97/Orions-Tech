package dev.spacedcore.space;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Server-authoritative orbital infrastructure, bulk storage, mining, and cargo transport state. */
public final class SpaceIndustryData {
    public static final BigInteger CARGO_SHIP_CAPACITY_KILOGRAMS = BigInteger.valueOf(4_000_000_000L);
    public static final double CARGO_SHIP_SPEED_AU_PER_SECOND = 0.1D;
    public static final double ASTRONOMICAL_UNITS_PER_LIGHT_YEAR = 63_241.07708426628D;
    public static final long CARGO_DOCK_TICKS = 20L;
    public static final long CREATIVE_TRANSPORT_TICKS = 200L;
    /** Legacy fixed trip duration, retained only as a safe fallback for old saves. */
    public static final long PROTOTYPE_TRANSPORT_TICKS = 220L;

    private final Map<String, PlanetMiningSite> miningSites = new LinkedHashMap<>();
    private final Map<String, OrbitalResourceStore> logisticsCenters = new LinkedHashMap<>();
    private final OrbitalResourceStore solarStorage = new OrbitalResourceStore();
    private boolean solarLogisticsInstalled;
    private int cargoShips;
    private CargoTransport transport = CargoTransport.empty();

    public boolean installMiningSite(PlanetData planet) {
        if (planet == null || this.miningSites.containsKey(planet.name())
                || planet.generationSettings().type().getPath().equals("gas_giant")) {
            return false;
        }
        this.miningSites.put(planet.name(), PlanetMiningSite.create(planet));
        return true;
    }

    public boolean installLogisticsCenter(PlanetData planet) {
        if (planet == null || this.logisticsCenters.containsKey(planet.name())) {
            return false;
        }
        this.logisticsCenters.put(planet.name(), new OrbitalResourceStore());
        return true;
    }

    public boolean installSolarLogisticsCenter() {
        if (this.solarLogisticsInstalled) {
            return false;
        }
        this.solarLogisticsInstalled = true;
        return true;
    }

    public boolean launchCargoShip() {
        if (this.cargoShips >= 1) {
            return false;
        }
        this.cargoShips = 1;
        return true;
    }

    public boolean startTransport(
            String targetSystem,
            String targetPlanet,
            String resource,
            BigInteger requestedKilograms,
            double distanceLightYears,
            boolean creative
    ) {
        OrbitalResourceStore source = this.logisticsCenters.get(targetPlanet);
        BigInteger requested = CelestialMass.sanitize(requestedKilograms).min(CARGO_SHIP_CAPACITY_KILOGRAMS);
        if (source == null || !this.solarLogisticsInstalled || this.cargoShips <= 0
                || this.transport.active || requested.signum() <= 0 || source.amount(resource).compareTo(requested) < 0) {
            return false;
        }
        long durationTicks = creative
                ? CREATIVE_TRANSPORT_TICKS
                : transportDurationTicks(distanceLightYears);
        // The cargo stays in the remote logistics center until the ship actually docks.
        this.transport = new CargoTransport(
                true, targetSystem, targetPlanet, resource, requested, false, 0L, durationTicks,
                false, 0L, 0L
        );
        return true;
    }

    /** Turns an outbound shipment around at its current traveled distance. */
    public boolean cancelTransport() {
        if (!this.transport.active || this.transport.cancelled || this.transport.returning()) {
            return false;
        }
        long outbound = outboundTicks(this.transport.durationTicks);
        long returnDistanceTicks = this.transport.progressTicks < outbound
                ? Math.max(1L, this.transport.progressTicks)
                : outbound;
        this.transport = this.transport.cancel(returnDistanceTicks);
        return true;
    }

    /** Round-trip time at the configured AU/s speed, including one second dock time. */
    public static long transportDurationTicks(double distanceLightYears) {
        double safeDistance = Double.isFinite(distanceLightYears) ? Math.max(0.0D, distanceLightYears) : 0.0D;
        double oneWayTicks = safeDistance * ASTRONOMICAL_UNITS_PER_LIGHT_YEAR
                / CARGO_SHIP_SPEED_AU_PER_SECOND * 20.0D;
        long maximumOneWay = (Long.MAX_VALUE - CARGO_DOCK_TICKS) / 2L;
        long travelTicks = oneWayTicks >= maximumOneWay
                ? maximumOneWay
                : Math.max(1L, (long) Math.ceil(oneWayTicks));
        return travelTicks * 2L + CARGO_DOCK_TICKS;
    }

    public static long outboundTicks(long durationTicks) {
        return Math.max(1L, (Math.max(3L, durationTicks) - CARGO_DOCK_TICKS) / 2L);
    }

    public static long returnStartTick(long durationTicks) {
        return Math.min(Math.max(1L, durationTicks - 1L), outboundTicks(durationTicks) + CARGO_DOCK_TICKS);
    }

    public PlanetMiningSite miningSite(String planetName) {
        return this.miningSites.get(planetName);
    }

    public OrbitalResourceStore logisticsCenter(String planetName) {
        return this.logisticsCenters.get(planetName);
    }

    public OrbitalResourceStore solarStorage() {
        return this.solarStorage;
    }

    public boolean solarLogisticsInstalled() {
        return this.solarLogisticsInstalled;
    }

    public int cargoShips() {
        return this.cargoShips;
    }

    /** Advances all virtual facilities by one server tick. */
    public boolean tick(SpaceSavedData space) {
        boolean changed = false;
        for (StarSystemData system : space.systems()) {
            for (PlanetData planet : system.planets()) {
                OrbitalResourceStore orbitStorage = this.logisticsCenters.get(planet.name());
                PlanetMiningSite site = this.miningSites.get(planet.name());
                if (site == null) {
                    continue;
                }
                changed |= site.tick();
                if (orbitStorage != null && !site.internalStorage().contents().isEmpty()) {
                    site.internalStorage().moveAllTo(orbitStorage);
                    changed = true;
                }
            }
        }
        if (this.transport.active) {
            this.transport = this.transport.advance();
            changed = true;
            if (!this.transport.cancelled && !this.transport.loaded
                    && this.transport.progressTicks >= outboundTicks(this.transport.durationTicks)) {
                OrbitalResourceStore source = this.logisticsCenters.get(this.transport.targetPlanet);
                BigInteger loaded = source == null
                        ? BigInteger.ZERO
                        : source.remove(this.transport.resource, this.transport.kilograms);
                this.transport = this.transport.withLoadedCargo(loaded);
            }
            if (this.transport.complete()) {
                if (this.transport.loaded && this.transport.kilograms.signum() > 0) {
                    this.solarStorage.add(this.transport.resource, this.transport.kilograms);
                }
                this.transport = CargoTransport.empty();
            }
        }
        return changed;
    }

    public SpaceIndustrySnapshot snapshot() {
        Map<String, SpaceIndustrySnapshot.MiningSiteSnapshot> mining = new LinkedHashMap<>();
        this.miningSites.forEach((planet, site) -> mining.put(planet, new SpaceIndustrySnapshot.MiningSiteSnapshot(
                site.active(), site.initialPlanetMassKilograms(), site.remainingPlanetMassKilograms(),
                site.internalStorage().contents()
        )));
        Map<String, SpaceIndustrySnapshot.LogisticsCenterSnapshot> logistics = new LinkedHashMap<>();
        this.logisticsCenters.forEach((system, storage) -> logistics.put(
                system, new SpaceIndustrySnapshot.LogisticsCenterSnapshot(storage.contents())
        ));
        return new SpaceIndustrySnapshot(
                mining,
                logistics,
                this.solarLogisticsInstalled,
                this.solarStorage.contents(),
                this.cargoShips,
                this.transport.snapshot()
        );
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag miningTag = new ListTag();
        this.miningSites.values().stream().map(PlanetMiningSite::save).forEach(miningTag::add);
        tag.put("MiningSites", miningTag);
        ListTag logisticsTag = new ListTag();
        this.logisticsCenters.forEach((system, storage) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("System", system);
            entry.put("Storage", storage.save());
            logisticsTag.add(entry);
        });
        tag.put("LogisticsCenters", logisticsTag);
        tag.putBoolean("SolarLogisticsInstalled", this.solarLogisticsInstalled);
        tag.put("SolarStorage", this.solarStorage.save());
        tag.putInt("CargoShips", this.cargoShips);
        tag.put("Transport", this.transport.save());
        return tag;
    }

    public static SpaceIndustryData load(CompoundTag tag) {
        SpaceIndustryData data = new SpaceIndustryData();
        ListTag miningTag = tag.getList("MiningSites", Tag.TAG_COMPOUND);
        for (int index = 0; index < miningTag.size(); index++) {
            PlanetMiningSite site = PlanetMiningSite.load(miningTag.getCompound(index));
            if (!site.planetName().isBlank()) {
                data.miningSites.put(site.planetName(), site);
            }
        }
        ListTag logisticsTag = tag.getList("LogisticsCenters", Tag.TAG_COMPOUND);
        for (int index = 0; index < logisticsTag.size(); index++) {
            CompoundTag entry = logisticsTag.getCompound(index);
            String system = entry.getString("System");
            if (!system.isBlank()) {
                data.logisticsCenters.put(system, OrbitalResourceStore.load(entry.getCompound("Storage")));
            }
        }
        data.solarLogisticsInstalled = tag.getBoolean("SolarLogisticsInstalled");
        OrbitalResourceStore loadedSolar = OrbitalResourceStore.load(tag.getCompound("SolarStorage"));
        loadedSolar.moveAllTo(data.solarStorage);
        data.cargoShips = Math.max(0, Math.min(1, tag.getInt("CargoShips")));
        data.transport = CargoTransport.load(tag.getCompound("Transport"));
        return data;
    }

    private record CargoTransport(
            boolean active,
            String targetSystem,
            String targetPlanet,
            String resource,
            BigInteger kilograms,
            boolean loaded,
            long progressTicks,
            long durationTicks,
            boolean cancelled,
            long cancelStartTick,
            long cancelReturnTicks
    ) {
        private static CargoTransport empty() {
            return new CargoTransport(
                    false, "", "", "", BigInteger.ZERO, false, 0L, PROTOTYPE_TRANSPORT_TICKS,
                    false, 0L, 0L
            );
        }

        private CargoTransport advance() {
            long completionTick = this.completionTick();
            return this.active
                    ? new CargoTransport(
                            true, this.targetSystem, this.targetPlanet, this.resource, this.kilograms, this.loaded,
                            Math.min(completionTick, this.progressTicks + 1L), this.durationTicks,
                            this.cancelled, this.cancelStartTick, this.cancelReturnTicks
                    )
                    : this;
        }

        private CargoTransport withLoadedCargo(BigInteger loadedKilograms) {
            return new CargoTransport(
                    this.active,
                    this.targetSystem,
                    this.targetPlanet,
                    this.resource,
                    CelestialMass.sanitize(loadedKilograms),
                    true,
                    this.progressTicks,
                    this.durationTicks,
                    this.cancelled,
                    this.cancelStartTick,
                    this.cancelReturnTicks
            );
        }

        private CargoTransport cancel(long returnTicks) {
            return new CargoTransport(
                    true, this.targetSystem, this.targetPlanet, this.resource, this.kilograms, this.loaded,
                    this.progressTicks, this.durationTicks, true, this.progressTicks, Math.max(1L, returnTicks)
            );
        }

        private boolean returning() {
            return this.progressTicks >= returnStartTick(this.durationTicks);
        }

        private long completionTick() {
            if (!this.cancelled) {
                return this.durationTicks;
            }
            return this.cancelStartTick > Long.MAX_VALUE - this.cancelReturnTicks
                    ? Long.MAX_VALUE
                    : this.cancelStartTick + this.cancelReturnTicks;
        }

        private boolean complete() {
            return this.active && this.progressTicks >= this.completionTick();
        }

        private SpaceIndustrySnapshot.CargoTransportSnapshot snapshot() {
            return new SpaceIndustrySnapshot.CargoTransportSnapshot(
                    this.active, this.targetSystem, this.targetPlanet, this.resource, this.kilograms, this.loaded,
                    this.progressTicks, this.durationTicks, this.cancelled, this.cancelStartTick, this.cancelReturnTicks
            );
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("Active", this.active);
            tag.putString("TargetSystem", this.targetSystem);
            tag.putString("TargetPlanet", this.targetPlanet);
            tag.putString("Resource", this.resource);
            tag.putString("Kilograms", this.kilograms.toString());
            tag.putBoolean("Loaded", this.loaded);
            tag.putLong("Progress", this.progressTicks);
            tag.putLong("Duration", this.durationTicks);
            tag.putBoolean("Cancelled", this.cancelled);
            tag.putLong("CancelStart", this.cancelStartTick);
            tag.putLong("CancelReturn", this.cancelReturnTicks);
            return tag;
        }

        private static CargoTransport load(CompoundTag tag) {
            boolean legacy = !tag.contains("TargetPlanet") && tag.contains("SourceSystem");
            String targetPlanet = legacy ? tag.getString("SourceSystem") : tag.getString("TargetPlanet");
            return new CargoTransport(
                    tag.getBoolean("Active"),
                    tag.getString("TargetSystem"),
                    targetPlanet,
                    tag.getString("Resource"),
                    CelestialMass.parseKilograms(tag.getString("Kilograms")),
                    legacy || tag.getBoolean("Loaded"),
                    Math.max(0L, tag.getLong("Progress")),
                    Math.max(1L, tag.contains("Duration") ? tag.getLong("Duration") : PROTOTYPE_TRANSPORT_TICKS),
                    tag.getBoolean("Cancelled"),
                    Math.max(0L, tag.getLong("CancelStart")),
                    Math.max(0L, tag.getLong("CancelReturn"))
            );
        }
    }
}
