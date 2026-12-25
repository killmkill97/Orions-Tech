package dev.spacedcore.space;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.generation.PlanetGenerationSettings;
import dev.spacedcore.space.generation.PlanetTypeDefinition;
import dev.spacedcore.space.generation.PlanetTypes;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * World-shared space catalog. Prefix families, independent counters, discovered systems,
 * planet metadata, exploration coordinates, and mining totals all live here.
 */
public final class SpaceSavedData extends SavedData {
    public static final int INITIAL_PREFIX_COUNT = 3;
    public static final int MAX_SYSTEM_NUMBER = 99_999_999;
    public static final int MAX_SATELLITES_PER_BODY = 3;
    private static final String DATA_NAME = "spaced_core_space";
    private static final double MINIMUM_DISTANCE_FROM_SOL_LIGHT_YEARS = 12.0D;
    private static final double MINIMUM_SYSTEM_SEPARATION_LIGHT_YEARS = 3.0D;
    private static final SavedData.Factory<SpaceSavedData> FACTORY =
            new SavedData.Factory<>(SpaceSavedData::new, SpaceSavedData::load);
    private static final List<String> MINERALS = List.of("iron", "gold", "titanium", "lithium");

    private final List<String> activePrefixes = new ArrayList<>();
    private final Map<String, Integer> prefixCounters = new LinkedHashMap<>();
    private final Set<String> usedPrefixes = new LinkedHashSet<>();
    private final List<StarSystemData> systems = new ArrayList<>();
    private SpaceIndustryData industry = new SpaceIndustryData();
    private int solarPlanetRevealMask = SolarSystemCatalog.DEFAULT_REVEALED_PLANET_MASK;
    public final AsteroidBelt asteroids = new AsteroidBelt(this::setDirty);
    private final List<ArtificialSatelliteData> artificialSatellites = new ArrayList<>();
    private final Set<String> analyzedTargets = new LinkedHashSet<>();
    /** IDs of physical bodies already materialized in the space-travel world. */
    private final Set<String> materializedCelestialBodies = new LinkedHashSet<>();

    private static SpaceSavedData stored(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    /** Mining does not need to rebuild the star catalog's names or positions. */
    public static AsteroidBelt asteroidBelt(ServerLevel level) {
        return stored(level).asteroids;
    }

    public static SpaceSavedData get(ServerLevel level) {
        SpaceSavedData data = stored(level);
        data.ensureInitialPrefixes(level.getRandom());
        data.ensureUniqueSystems();
        data.ensurePrefixCountersFromSystems();
        data.ensureSystemPositions(level.getRandom());
        data.ensureSolarPlanetRevealMask();
        return data;
    }

    public List<String> activePrefixes() {
        return List.copyOf(this.activePrefixes);
    }

    public List<StarSystemData> systems() {
        return List.copyOf(this.systems);
    }

    public SpaceIndustryData industry() {
        return this.industry;
    }

    public int solarPlanetRevealMask() {
        return SolarSystemCatalog.sanitizeRevealMask(this.solarPlanetRevealMask);
    }

    public List<ArtificialSatelliteData> satellites() {
        return List.copyOf(this.artificialSatellites);
    }

    public boolean isCelestialBodyMaterialized(String id) {
        return id != null && this.materializedCelestialBodies.contains(id);
    }

    public void markCelestialBodyMaterialized(String id) {
        if (id != null && !id.isBlank() && this.materializedCelestialBodies.add(id)) {
            this.setDirty();
        }
    }

    public boolean isAnalyzed(String systemName, String planetName, String moonName) {
        return this.analyzedTargets.contains(analysisKey(systemName, planetName, moonName));
    }

    public void markAnalyzed(String systemName, String planetName, String moonName) {
        if (systemName == null || planetName == null || systemName.isBlank() || planetName.isBlank()) {
            return;
        }
        if (this.analyzedTargets.add(analysisKey(systemName, planetName, moonName))) {
            this.setDirty();
        }
    }

    private static String analysisKey(String systemName, String planetName, String moonName) {
        return (systemName == null ? "" : systemName) + "\u0000"
                + (planetName == null ? "" : planetName) + "\u0000"
                + (moonName == null ? "" : moonName);
    }

    /** Resolves a deployed satellite by the UUID carried by a rocket linker. */
    public java.util.Optional<ArtificialSatelliteData> findSatellite(UUID uuid) {
        if (uuid == null) return java.util.Optional.empty();
        return this.artificialSatellites.stream()
                .filter(satellite -> satellite.uuid().equals(uuid))
                .findFirst();
    }

    /** Returns how many artificial satellites currently orbit the given body. */
    public int satelliteCount(String systemName, String planetName) {
        int count = 0;
        for (ArtificialSatelliteData satellite : this.artificialSatellites) {
            if (satellite.systemName().equals(systemName) && satellite.planetName().equals(planetName)) {
                count++;
            }
        }
        return count;
    }

    /** Adds one RDU-A per second to every deployed satellite. */
    public void tickSatelliteData() {
        if (this.artificialSatellites.isEmpty()) {
            return;
        }
        for (int index = 0; index < this.artificialSatellites.size(); index++) {
            ArtificialSatelliteData satellite = this.artificialSatellites.get(index);
            long amount = satellite.astronomicalRdu() == Long.MAX_VALUE
                    ? Long.MAX_VALUE
                    : satellite.astronomicalRdu() + 1L;
            this.artificialSatellites.set(index, satellite.withAstronomicalRdu(amount));
        }
        this.setDirty();
    }

    public long satelliteRdu(String systemName, String planetName) {
        long total = 0L;
        for (ArtificialSatelliteData satellite : this.artificialSatellites) {
            if (!satellite.systemName().equals(systemName) || !satellite.planetName().equals(planetName)) {
                continue;
            }
            if (Long.MAX_VALUE - total < satellite.astronomicalRdu()) {
                return Long.MAX_VALUE;
            }
            total += satellite.astronomicalRdu();
        }
        return total;
    }

    /** Removes up to {@code amount} buffered RDU-A from satellites around one body. */
    public long drainSatelliteData(String systemName, String planetName, long amount) {
        if (amount <= 0L) {
            return 0L;
        }
        long remaining = amount;
        long moved = 0L;
        for (int index = 0; index < this.artificialSatellites.size() && remaining > 0L; index++) {
            ArtificialSatelliteData satellite = this.artificialSatellites.get(index);
            if (!satellite.systemName().equals(systemName) || !satellite.planetName().equals(planetName)) {
                continue;
            }
            long taken = Math.min(remaining, satellite.astronomicalRdu());
            if (taken <= 0L) {
                continue;
            }
            this.artificialSatellites.set(index, satellite.withAstronomicalRdu(satellite.astronomicalRdu() - taken));
            moved += taken;
            remaining -= taken;
        }
        if (moved > 0L) {
            this.setDirty();
        }
        return moved;
    }

    /** Removes up to {@code amount} buffered RDU-A from one UUID-linked satellite. */
    public long drainSatelliteData(UUID uuid, long amount) {
        if (uuid == null || amount <= 0L) {
            return 0L;
        }
        for (int index = 0; index < this.artificialSatellites.size(); index++) {
            ArtificialSatelliteData satellite = this.artificialSatellites.get(index);
            if (!satellite.uuid().equals(uuid)) {
                continue;
            }
            long moved = Math.min(amount, satellite.astronomicalRdu());
            if (moved > 0L) {
                this.artificialSatellites.set(index, satellite.withAstronomicalRdu(satellite.astronomicalRdu() - moved));
                this.setDirty();
            }
            return moved;
        }
        return 0L;
    }

    public ArtificialSatelliteData installSatellite(
            String systemName,
            String planetName,
            double radiusEarths,
            BigInteger massKilograms,
            RandomSource random
    ) {
        if (systemName == null || systemName.isBlank() || planetName == null || planetName.isBlank()) {
            return null;
        }
        int orbitBand = this.satelliteCount(systemName, planetName);
        if (orbitBand >= MAX_SATELLITES_PER_BODY) {
            return null;
        }
        ArtificialSatelliteData satellite = ArtificialSatelliteData.create(
                systemName, planetName, radiusEarths, massKilograms, orbitBand, random
        );
        this.artificialSatellites.add(satellite);
        this.setDirty();
        return satellite;
    }

    /** Removes one matching satellite, or all matching satellites when index is negative. */
    public int removeSatellites(String systemName, String planetName, int index) {
        if (systemName == null || planetName == null) return 0;
        int removed = 0;
        int matchingIndex = 0;
        for (int cursor = 0; cursor < this.artificialSatellites.size(); cursor++) {
            ArtificialSatelliteData satellite = this.artificialSatellites.get(cursor);
            if (!satellite.systemName().equals(systemName) || !satellite.planetName().equals(planetName)) {
                continue;
            }
            if (index >= 0 && matchingIndex++ != index) {
                continue;
            }
            this.artificialSatellites.remove(cursor);
            removed++;
            if (index >= 0) break;
            cursor--;
        }
        if (removed > 0) this.setDirty();
        return removed;
    }

    public boolean isSolarPlanetRevealed(int planetIndex) {
        return SolarSystemCatalog.isPlanetRevealed(this.solarPlanetRevealMask, planetIndex);
    }

    public boolean hasUnrevealedSolarPlanet() {
        return this.nextSolarPlanetIndex() >= 0;
    }

    /** Reveals the nearest still-unknown solar planet and returns its catalog index. */
    public int revealNextSolarPlanet() {
        int nextIndex = this.nextSolarPlanetIndex();
        if (nextIndex < 0) {
            return -1;
        }
        this.solarPlanetRevealMask = SolarSystemCatalog.sanitizeRevealMask(
                this.solarPlanetRevealMask | (1 << nextIndex)
        );
        this.setDirty();
        return nextIndex;
    }

    /** Called once per server tick from the overworld event hook. */
    public void tickIndustry() {
        if (this.industry.tick(this)) {
            this.setDirty();
        }
    }

    public StarSystemData system(int index) {
        return index >= 0 && index < this.systems.size() ? this.systems.get(index) : null;
    }

    public boolean renameSystem(int systemIndex, String customName) {
        StarSystemData system = this.system(systemIndex);
        if (!isRenameableSystem(system)) {
            return false;
        }
        system.setCustomName(customName);
        this.setDirty();
        return true;
    }

    public boolean renamePlanet(int systemIndex, int planetIndex, String customName) {
        StarSystemData system = this.system(systemIndex);
        if (!isRenameableSystem(system)) {
            return false;
        }
        PlanetData planet = system == null ? null : system.planet(planetIndex);
        if (planet == null) {
            return false;
        }
        planet.setCustomName(customName);
        this.setDirty();
        return true;
    }

    public boolean renameMoon(int systemIndex, int planetIndex, int moonIndex, String customName) {
        StarSystemData system = this.system(systemIndex);
        if (!isRenameableSystem(system)) {
            return false;
        }
        PlanetData planet = system == null ? null : system.planet(planetIndex);
        if (planet == null || !planet.setMoonCustomName(moonIndex, customName)) {
            return false;
        }
        this.setDirty();
        return true;
    }

    public boolean renameSatellite(UUID uuid, String customName) {
        if (uuid == null) {
            return false;
        }
        for (int index = 0; index < this.artificialSatellites.size(); index++) {
            ArtificialSatelliteData satellite = this.artificialSatellites.get(index);
            if (!satellite.uuid().equals(uuid)) {
                continue;
            }
            this.artificialSatellites.set(index, satellite.withCustomName(customName));
            this.setDirty();
            return true;
        }
        return false;
    }

    /** Real catalog objects keep their canonical names; only procedural systems are renameable. */
    private static boolean isRenameableSystem(StarSystemData system) {
        return system != null
                && system.fixedCatalogId().isBlank()
                && !FixedCelestialCatalog.isFixedId(system.name());
    }

    /**
     * Discovers a real catalog object or a procedural system. While undiscovered catalog
     * entries remain, each completed observation has an even chance to choose either pool.
     */
    public StarSystemData discoverSystem(RandomSource random) {
        List<FixedCelestialCatalog.Definition> remainingFixed = this.remainingFixedDefinitions();
        if (!remainingFixed.isEmpty() && random.nextBoolean()) {
            return this.discoverFixedSystem(remainingFixed.get(random.nextInt(remainingFixed.size())));
        }
        return this.discoverProceduralSystem(random);
    }

    public StarSystemData discoverProceduralSystem(RandomSource random) {
        this.ensureInitialPrefixes(random);
        int prefixIndex = random.nextInt(this.activePrefixes.size());
        String prefix = this.activePrefixes.get(prefixIndex);
        int current = this.prefixCounters.getOrDefault(prefix, 0);
        if (current >= MAX_SYSTEM_NUMBER) {
            prefix = this.generateUniquePrefix(random);
            this.activePrefixes.set(prefixIndex, prefix);
            this.prefixCounters.put(prefix, 0);
        }
        int number = this.prefixCounters.getOrDefault(prefix, 0) + 1;
        String systemName = prefix + String.format(java.util.Locale.ROOT, "%08d", number);
        while (number < MAX_SYSTEM_NUMBER && this.hasSystemName(systemName)) {
            number++;
            systemName = prefix + String.format(java.util.Locale.ROOT, "%08d", number);
        }
        if (this.hasSystemName(systemName)) {
            prefix = this.generateUniquePrefix(random);
            this.activePrefixes.set(prefixIndex, prefix);
            number = 1;
            systemName = prefix + "00000001";
        }
        this.prefixCounters.put(prefix, number);

        SystemPlacement placement = this.findSystemPlacement(random);
        StarType starType = StarType.random(random);
        double starMassSolar = starType.randomMassSolar(random);
        double starRadiusEarths = starType.randomRadiusEarths(random);
        int starColor = starType.randomColor(random);
        Map<String, Integer> starComposition = starType.randomComposition(random);
        int planetCount = starType.supportsPlanets() ? 2 + random.nextInt(7) : 0;
        List<PlanetData> planets = new ArrayList<>(planetCount);
        double previousDistance = 0.12D + random.nextDouble() * 0.35D;
        for (int index = 0; index < planetCount; index++) {
            String planetName = systemName + (char) ('a' + index);
            PlanetEnvironment environment = PlanetEnvironment.values()[random.nextInt(PlanetEnvironment.values().length)];
            int gravity = 250 + random.nextInt(1_751);
            int temperature = -180 + random.nextInt(501);
            int oxygen = random.nextInt(351);
            Map<String, Integer> minerals = new LinkedHashMap<>();
            for (String mineral : MINERALS) {
                int abundance = random.nextInt(101);
                if (abundance >= 20) {
                    minerals.put(mineral, abundance);
                }
            }
            if (minerals.isEmpty()) {
                minerals.put(MINERALS.get(random.nextInt(MINERALS.size())), 30 + random.nextInt(71));
            }
            double distance = index == 0
                    ? previousDistance
                    : previousDistance * (1.45D + random.nextDouble() * 0.65D);
            previousDistance = distance;
            double radiusEarths = 0.25D + random.nextDouble() * (index > 2 ? 14.0D : 4.0D);
            double orbitalSpeed = 29.78D * Math.sqrt(starMassSolar / Math.max(0.01D, distance));
            PlanetTypeDefinition planetType = PlanetTypes.randomLandable(random, environment);
            PlanetGenerationSettings generation = PlanetGenerationSettings.random(
                    random,
                    planetType,
                    gravity,
                    temperature,
                    oxygen,
                    minerals
            );
            planets.add(new PlanetData(
                    planetName,
                    environment,
                    gravity,
                    temperature,
                    oxygen,
                    minerals,
                    systemName,
                    radiusEarths,
                    distance,
                    orbitalSpeed,
                    random.nextDouble() * Math.PI * 2.0D,
                    randomPlanetColor(random),
                    generation
            ));
        }
        StarSystemData system = new StarSystemData(
                systemName,
                planets,
                placement.xLightYears(),
                placement.yLightYears(),
                starRadiusEarths,
                starMassSolar,
                starColor,
                starType,
                starComposition
        );
        this.systems.add(system);
        this.setDirty();
        return system;
    }

    private List<FixedCelestialCatalog.Definition> remainingFixedDefinitions() {
        Set<String> discovered = new LinkedHashSet<>();
        for (StarSystemData system : this.systems) {
            if (!system.fixedCatalogId().isBlank()) {
                discovered.add(system.fixedCatalogId());
            }
            if (FixedCelestialCatalog.isFixedId(system.name())) {
                discovered.add(system.name());
            }
        }
        return FixedCelestialCatalog.definitions().stream()
                .filter(definition -> !discovered.contains(definition.id()))
                .toList();
    }

    public StarSystemData discoverRandomFixedSystem(RandomSource random) {
        List<FixedCelestialCatalog.Definition> remaining = this.remainingFixedDefinitions();
        return remaining.isEmpty() ? null : this.discoverFixedSystem(remaining.get(random.nextInt(remaining.size())));
    }

    public StarSystemData discoverFixedSystem(String id) {
        FixedCelestialCatalog.Definition definition = FixedCelestialCatalog.definition(id).orElse(null);
        if (definition == null || this.systems.stream().anyMatch(system ->
                definition.id().equals(system.fixedCatalogId()) || definition.id().equals(system.name()))) {
            return null;
        }
        return this.discoverFixedSystem(definition);
    }

    private StarSystemData discoverFixedSystem(FixedCelestialCatalog.Definition definition) {
        FixedCelestialCatalog.SkyPosition projected = FixedCelestialCatalog.projectedPosition(definition);
        SystemPlacement placement = this.findFixedPlacement(projected.x(), projected.y());
        StarSystemData system = FixedCelestialCatalog.createSystem(
                definition,
                placement.xLightYears(),
                placement.yLightYears()
        );
        this.systems.add(system);
        this.setDirty();
        return system;
    }

    /** Keeps close real objects close while applying only the minimum nudge needed for selection. */
    private SystemPlacement findFixedPlacement(double projectedX, double projectedY) {
        if (this.isSystemPositionClear(projectedX, projectedY, null)) {
            return new SystemPlacement(projectedX, projectedY);
        }
        for (int attempt = 1; attempt <= 64; attempt++) {
            double offset = 0.6D + attempt * 0.12D;
            double angle = attempt * 2.399963229728653D;
            double x = projectedX + Math.cos(angle) * offset;
            double y = projectedY + Math.sin(angle) * offset;
            if (this.isSystemPositionClear(x, y, null)) {
                return new SystemPlacement(x, y);
            }
        }
        return new SystemPlacement(projectedX, projectedY);
    }

    /** Marks a planet for its own dynamic dimension on the first exploration request. */
    public PlanetData prepareExploration(int systemIndex, int planetIndex) {
        StarSystemData system = this.system(systemIndex);
        PlanetData planet = system == null ? null : system.planet(planetIndex);
        if (planet == null) {
            return planet;
        }
        // Old prototype saves stored shared-dimension region coordinates. Resetting
        // them to zero migrates those planets into their new dedicated dimensions.
        if (!planet.explored() || planet.arrivalX() != 0 || planet.arrivalZ() != 0) {
            planet.markExplored(0, 0);
            this.setDirty();
        }
        return planet;
    }

    /** Produces a simple 30-second prototype mining result and stores it on the parent system. */
    public Map<String, Integer> minePlanet(int systemIndex, int planetIndex, RandomSource random) {
        StarSystemData system = this.system(systemIndex);
        PlanetData planet = system == null ? null : system.planet(planetIndex);
        if (planet == null || !planet.explored()) {
            return Map.of();
        }
        Map<String, Integer> result = new LinkedHashMap<>();
        for (String mineral : MINERALS) {
            int abundance = planet.mineralAbundance(mineral);
            if (abundance <= 0) {
                continue;
            }
            int amount = Math.max(1, abundance * (2 + random.nextInt(4)) / 2);
            result.put(mineral, amount);
        }
        system.addMined(result);
        this.setDirty();
        return Map.copyOf(result);
    }

    private void ensureInitialPrefixes(RandomSource random) {
        boolean changed = false;
        while (this.activePrefixes.size() < INITIAL_PREFIX_COUNT) {
            String prefix = this.generateUniquePrefix(random);
            this.activePrefixes.add(prefix);
            this.prefixCounters.putIfAbsent(prefix, 0);
            changed = true;
        }
        if (changed) {
            this.setDirty();
            SpacedCore.LOGGER.info("Initialized SpacedCore star-system prefixes: {}", this.activePrefixes);
        }
    }

    private int nextSolarPlanetIndex() {
        List<PlanetSnapshot> planets = SolarSystemCatalog.snapshot().planets();
        int nearestIndex = -1;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int index = 0; index < planets.size(); index++) {
            PlanetSnapshot planet = planets.get(index);
            if (this.isSolarPlanetRevealed(index) || planet.orbitalDistanceAu() >= nearestDistance) {
                continue;
            }
            nearestIndex = index;
            nearestDistance = planet.orbitalDistanceAu();
        }
        return nearestIndex;
    }

    private void ensureSolarPlanetRevealMask() {
        int normalized = SolarSystemCatalog.sanitizeRevealMask(this.solarPlanetRevealMask);
        if (normalized != this.solarPlanetRevealMask) {
            this.solarPlanetRevealMask = normalized;
            this.setDirty();
        }
    }

    private boolean hasSystemName(String name) {
        return this.systems.stream().anyMatch(system -> system.name().equals(name));
    }

    /** Removes duplicate catalog entries already present in older or interrupted saves. */
    private void ensureUniqueSystems() {
        Set<String> seen = new LinkedHashSet<>();
        boolean changed = this.systems.removeIf(system -> {
            String fixedId = system.fixedCatalogId().isBlank() && FixedCelestialCatalog.isFixedId(system.name())
                    ? system.name()
                    : system.fixedCatalogId();
            String key = fixedId.isBlank() ? system.name() : "fixed:" + fixedId;
            return !seen.add(key);
        });
        if (changed) {
            this.setDirty();
            SpacedCore.LOGGER.warn("Removed duplicate SpacedCore celestial catalog entries from the world save");
        }
    }

    /** Repairs stale prefix counters so a procedural system ID can never be issued twice. */
    private void ensurePrefixCountersFromSystems() {
        boolean changed = false;
        for (StarSystemData system : this.systems) {
            String name = system.name();
            if (name.length() != 10) {
                continue;
            }
            String prefix = normalizePrefix(name.substring(0, 2));
            if (prefix == null) {
                continue;
            }
            try {
                int number = Integer.parseInt(name.substring(2));
                if (number > this.prefixCounters.getOrDefault(prefix, 0)) {
                    this.prefixCounters.put(prefix, Math.min(number, MAX_SYSTEM_NUMBER));
                    this.usedPrefixes.add(prefix);
                    changed = true;
                }
            } catch (NumberFormatException ignored) {
                // Fixed catalog IDs and malformed legacy names do not own a procedural counter.
            }
        }
        if (changed) {
            this.setDirty();
        }
    }

    private void ensureSystemPositions(RandomSource random) {
        boolean changed = false;
        for (StarSystemData system : this.systems) {
            if (!system.hasMapPosition()) {
                SystemPlacement placement = this.findSystemPlacement(random, system);
                system.setMapPosition(placement.xLightYears(), placement.yLightYears());
                changed = true;
            }
        }
        if (changed) {
            this.setDirty();
        }
    }

    private SystemPlacement findSystemPlacement(RandomSource random) {
        return this.findSystemPlacement(random, null);
    }

    private SystemPlacement findSystemPlacement(RandomSource random, StarSystemData ignoredSystem) {
        double outerRadius = 45.0D + Math.sqrt(this.systems.size() + 1.0D) * 12.0D;
        for (int attempt = 0; attempt < 4_096; attempt++) {
            double radius = MINIMUM_DISTANCE_FROM_SOL_LIGHT_YEARS
                    + random.nextDouble() * (outerRadius - MINIMUM_DISTANCE_FROM_SOL_LIGHT_YEARS);
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double x = Math.cos(angle) * radius;
            double y = Math.sin(angle) * radius;
            if (this.isSystemPositionClear(x, y, ignoredSystem)) {
                return new SystemPlacement(x, y);
            }
        }
        double radius = outerRadius + (this.systems.size() + 1.0D) * MINIMUM_SYSTEM_SEPARATION_LIGHT_YEARS;
        double angle = this.systems.size() * 2.399963229728653D;
        return new SystemPlacement(Math.cos(angle) * radius, Math.sin(angle) * radius);
    }

    private boolean isSystemPositionClear(double x, double y, StarSystemData ignoredSystem) {
        if (Math.hypot(x, y) < MINIMUM_DISTANCE_FROM_SOL_LIGHT_YEARS) {
            return false;
        }
        for (StarSystemData system : this.systems) {
            if (system == ignoredSystem || !system.hasMapPosition()) {
                continue;
            }
            if (Math.hypot(x - system.mapXLightYears(), y - system.mapYLightYears())
                    < MINIMUM_SYSTEM_SEPARATION_LIGHT_YEARS) {
                return false;
            }
        }
        return true;
    }

    private static int randomPlanetColor(RandomSource random) {
        int[] colors = {0xA9A9A9, 0xD9B48F, 0x6FA8DC, 0xC96F4A, 0xD9C29C, 0xD8C78B, 0x78B9C6, 0x547EC7};
        return colors[random.nextInt(colors.length)];
    }

    private String generateUniquePrefix(RandomSource random) {
        for (int attempt = 0; attempt < 2_048; attempt++) {
            String prefix = "" + (char) ('a' + random.nextInt(26)) + (char) ('a' + random.nextInt(26));
            if (this.usedPrefixes.add(prefix)) {
                return prefix;
            }
        }
        for (char first = 'a'; first <= 'z'; first++) {
            for (char second = 'a'; second <= 'z'; second++) {
                String prefix = "" + first + second;
                if (this.usedPrefixes.add(prefix)) {
                    return prefix;
                }
            }
        }
        throw new IllegalStateException("All two-letter SpacedCore star-system prefixes are exhausted");
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag activeTag = new ListTag();
        this.activePrefixes.stream().map(StringTag::valueOf).forEach(activeTag::add);
        tag.put("ActivePrefixes", activeTag);
        ListTag usedTag = new ListTag();
        this.usedPrefixes.stream().map(StringTag::valueOf).forEach(usedTag::add);
        tag.put("UsedPrefixes", usedTag);
        CompoundTag countersTag = new CompoundTag();
        this.prefixCounters.forEach(countersTag::putInt);
        tag.put("PrefixCounters", countersTag);
        ListTag systemsTag = new ListTag();
        this.systems.stream().map(StarSystemData::save).forEach(systemsTag::add);
        tag.put("Systems", systemsTag);
        tag.putInt("SolarPlanetRevealMask", this.solarPlanetRevealMask());
        tag.put("Industry", this.industry.save());
        tag.put("Asteroids", this.asteroids.save());
        tag.putInt("AsteroidCatalogVersion", 2);
        tag.put("AsteroidFlights", this.asteroids.saveFlights());
        ListTag satellitesTag = new ListTag();
        this.artificialSatellites.stream().map(ArtificialSatelliteData::save).forEach(satellitesTag::add);
        tag.put("ArtificialSatellites", satellitesTag);
        ListTag analyzedTag = new ListTag();
        this.analyzedTargets.stream().map(StringTag::valueOf).forEach(analyzedTag::add);
        tag.put("AnalyzedTargets", analyzedTag);
        ListTag celestialTag = new ListTag();
        this.materializedCelestialBodies.stream().map(StringTag::valueOf).forEach(celestialTag::add);
        tag.put("MaterializedCelestialBodies", celestialTag);
        return tag;
    }

    private static SpaceSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        SpaceSavedData data = new SpaceSavedData();
        ListTag activeTag = tag.getList("ActivePrefixes", Tag.TAG_STRING);
        for (int index = 0; index < activeTag.size(); index++) {
            String prefix = normalizePrefix(activeTag.getString(index));
            if (prefix != null && !data.activePrefixes.contains(prefix)) {
                data.activePrefixes.add(prefix);
            }
        }
        ListTag usedTag = tag.getList("UsedPrefixes", Tag.TAG_STRING);
        for (int index = 0; index < usedTag.size(); index++) {
            String prefix = normalizePrefix(usedTag.getString(index));
            if (prefix != null) {
                data.usedPrefixes.add(prefix);
            }
        }
        data.usedPrefixes.addAll(data.activePrefixes);
        CompoundTag countersTag = tag.getCompound("PrefixCounters");
        for (String prefix : countersTag.getAllKeys()) {
            String normalized = normalizePrefix(prefix);
            if (normalized != null) {
                data.prefixCounters.put(normalized, Math.max(0, Math.min(MAX_SYSTEM_NUMBER, countersTag.getInt(prefix))));
            }
        }
        data.activePrefixes.forEach(prefix -> data.prefixCounters.putIfAbsent(prefix, 0));
        ListTag systemsTag = tag.getList("Systems", Tag.TAG_COMPOUND);
        for (int index = 0; index < systemsTag.size(); index++) {
            CompoundTag systemTag = systemsTag.getCompound(index);
            StarSystemData system = StarSystemData.load(systemTag);
            if (!system.name().isBlank()) {
                data.systems.add(system);
                if (!system.starType().supportsPlanets()
                        && !systemTag.getList("Planets", Tag.TAG_COMPOUND).isEmpty()) {
                    data.setDirty();
                }
            }
        }
        data.industry = tag.contains("Industry", Tag.TAG_COMPOUND)
                ? SpaceIndustryData.load(tag.getCompound("Industry"))
                : new SpaceIndustryData();
        data.solarPlanetRevealMask = tag.contains("SolarPlanetRevealMask")
                ? SolarSystemCatalog.sanitizeRevealMask(tag.getInt("SolarPlanetRevealMask"))
                : SolarSystemCatalog.DEFAULT_REVEALED_PLANET_MASK;
        data.asteroids.load(tag.getList("Asteroids", Tag.TAG_STRING), tag.getList("AsteroidFlights", Tag.TAG_COMPOUND),
                tag.getInt("AsteroidCatalogVersion") < 2);
        ListTag satellitesTag = tag.getList("ArtificialSatellites", Tag.TAG_COMPOUND);
        for (int index = 0; index < Math.min(8_192, satellitesTag.size()); index++) {
            ArtificialSatelliteData.load(satellitesTag.getCompound(index)).ifPresent(data.artificialSatellites::add);
        }
        ListTag analyzedTag = tag.getList("AnalyzedTargets", Tag.TAG_STRING);
        for (int index = 0; index < Math.min(65_536, analyzedTag.size()); index++) {
            String key = analyzedTag.getString(index);
            if (!key.isBlank()) {
                data.analyzedTargets.add(key);
            }
        }
        ListTag celestialTag = tag.getList("MaterializedCelestialBodies", Tag.TAG_STRING);
        for (int index = 0; index < Math.min(65_536, celestialTag.size()); index++) {
            String id = celestialTag.getString(index);
            if (!id.isBlank()) {
                data.materializedCelestialBodies.add(id);
            }
        }
        return data;
    }

    private static String normalizePrefix(String prefix) {
        if (prefix == null || prefix.length() != 2) {
            return null;
        }
        String normalized = prefix.toLowerCase(java.util.Locale.ROOT);
        return normalized.chars().allMatch(character -> character >= 'a' && character <= 'z') ? normalized : null;
    }

    private record SystemPlacement(double xLightYears, double yLightYears) {
    }
}
