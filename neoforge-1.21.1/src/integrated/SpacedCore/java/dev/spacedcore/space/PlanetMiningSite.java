package dev.spacedcore.space;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;

/** Persistent virtual megastructure occupying one of a planet's unlimited prototype orbit slots. */
public final class PlanetMiningSite {
    /** 125,000 t/min converted to an integer per-tick rate. */
    public static final BigInteger MINING_RATE_KILOGRAMS_PER_TICK = BigInteger.valueOf(104_167L);
    public static final long MINING_RATE_TONNES_PER_MINUTE = 125_000L;

    private final String planetName;
    private final BigInteger initialPlanetMassKilograms;
    private BigInteger remainingPlanetMassKilograms;
    private final Map<String, BigInteger> remainingByResource = new LinkedHashMap<>();
    private final OrbitalResourceStore internalStorage;
    private boolean active = true;
    private int cursor;

    private PlanetMiningSite(
            String planetName,
            BigInteger initialPlanetMassKilograms,
            BigInteger remainingPlanetMassKilograms,
            Map<String, BigInteger> remainingByResource,
            OrbitalResourceStore internalStorage
    ) {
        this.planetName = planetName == null ? "" : planetName;
        this.initialPlanetMassKilograms = CelestialMass.sanitize(initialPlanetMassKilograms);
        this.remainingPlanetMassKilograms = CelestialMass.sanitize(remainingPlanetMassKilograms)
                .min(this.initialPlanetMassKilograms);
        remainingByResource.forEach((resource, amount) -> {
            BigInteger clean = CelestialMass.sanitize(amount);
            if (clean.signum() > 0) {
                this.remainingByResource.put(resource, clean);
            }
        });
        this.internalStorage = internalStorage == null ? new OrbitalResourceStore() : internalStorage;
    }

    public static PlanetMiningSite create(PlanetData planet) {
        Map<String, BigInteger> reserves = new LinkedHashMap<>();
        BigInteger planetMass = planet.massKilograms();
        for (PlanetOreVein vein : planet.oreVeinProfile().veins()) {
            if (vein.materials().isEmpty()) {
                continue;
            }
            // A megastructure processes the whole planet, not only conventional minable crustal reserves.
            BigInteger processableMass = planetMass
                    .multiply(BigInteger.valueOf(vein.shareBasisPoints()))
                    .divide(BigInteger.valueOf(10_000L));
            BigInteger[] division = processableMass.divideAndRemainder(BigInteger.valueOf(vein.materials().size()));
            for (int index = 0; index < vein.materials().size(); index++) {
                BigInteger share = division[0].add(index == 0 ? division[1] : BigInteger.ZERO);
                reserves.merge(vein.materials().get(index), share, BigInteger::add);
            }
        }
        return new PlanetMiningSite(
                planet.name(),
                planetMass,
                planetMass,
                reserves,
                new OrbitalResourceStore()
        );
    }

    public String planetName() {
        return this.planetName;
    }

    public boolean active() {
        return this.active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public BigInteger initialPlanetMassKilograms() {
        return this.initialPlanetMassKilograms;
    }

    public BigInteger remainingPlanetMassKilograms() {
        return this.remainingPlanetMassKilograms;
    }

    public OrbitalResourceStore internalStorage() {
        return this.internalStorage;
    }

    public Map<String, BigInteger> remainingByResource() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(this.remainingByResource));
    }

    public boolean tick() {
        if (!this.active || this.remainingByResource.isEmpty()) {
            return false;
        }
        var resources = new java.util.ArrayList<>(this.remainingByResource.keySet());
        this.cursor = Math.floorMod(this.cursor, resources.size());
        String resource = resources.get(this.cursor++);
        BigInteger remaining = this.remainingByResource.getOrDefault(resource, BigInteger.ZERO);
        BigInteger mined = remaining.min(MINING_RATE_KILOGRAMS_PER_TICK);
        if (mined.signum() <= 0) {
            this.remainingByResource.remove(resource);
            return false;
        }
        BigInteger next = remaining.subtract(mined);
        if (next.signum() == 0) {
            this.remainingByResource.remove(resource);
        } else {
            this.remainingByResource.put(resource, next);
        }
        this.internalStorage.add(resource, mined);
        this.remainingPlanetMassKilograms = this.remainingPlanetMassKilograms.subtract(mined).max(BigInteger.ZERO);
        return true;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Planet", this.planetName);
        tag.putString("InitialPlanetMassKg", this.initialPlanetMassKilograms.toString());
        tag.putString("RemainingPlanetMassKg", this.remainingPlanetMassKilograms.toString());
        tag.putBoolean("Active", this.active);
        tag.putInt("Cursor", this.cursor);
        CompoundTag remainingTag = new CompoundTag();
        this.remainingByResource.forEach((resource, amount) -> remainingTag.putString(resource, amount.toString()));
        tag.put("Remaining", remainingTag);
        tag.put("Storage", this.internalStorage.save());
        return tag;
    }

    public static PlanetMiningSite load(CompoundTag tag) {
        Map<String, BigInteger> remaining = new LinkedHashMap<>();
        CompoundTag remainingTag = tag.getCompound("Remaining");
        for (String resource : remainingTag.getAllKeys()) {
            remaining.put(resource, CelestialMass.parseKilograms(remainingTag.getString(resource)));
        }
        PlanetMiningSite site = new PlanetMiningSite(
                tag.getString("Planet"),
                CelestialMass.parseKilograms(tag.contains("InitialPlanetMassKg")
                        ? tag.getString("InitialPlanetMassKg")
                        : tag.getString("InitialReserveKg")),
                CelestialMass.parseKilograms(tag.contains("RemainingPlanetMassKg")
                        ? tag.getString("RemainingPlanetMassKg")
                        : tag.getString("InitialReserveKg")),
                remaining,
                OrbitalResourceStore.load(tag.getCompound("Storage"))
        );
        site.active = !tag.contains("Active") || tag.getBoolean("Active");
        site.cursor = Math.max(0, tag.getInt("Cursor"));
        return site;
    }
}
