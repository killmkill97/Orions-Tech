package dev.spacedcore.space;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardCopyOption;
import dev.spacedcore.SpacedCore;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLPaths;

/** Only new discoveries use the current server's configuration. */
public record AsteroidConfig(int maxAsteroids, int travelTicks, int miningTicks, List<Type> types, List<Size> sizes) {
    static final Gson GSON = new Gson();
    private static AsteroidConfig current;

    public record Drop(String item, double chance, int count) {
        public Item material() {
            return BuiltInRegistries.ITEM.get(ResourceLocation.parse(item));
        }

        void validate() {
            if (material() == Items.AIR || !Double.isFinite(chance) || chance < 0 || chance > 100
                    || count < 1 || count > 64) throw new IllegalArgumentException("Invalid asteroid drop " + item);
        }
    }

    public record Type(String id, int weight, List<Drop> drops) {
        void validate() {
            validateId(id);
            if (drops.isEmpty() || drops.size() > 16 || drops.stream().noneMatch(d -> d.chance > 0)) {
                throw new IllegalArgumentException("Invalid drops for " + id);
            }
            drops.forEach(Drop::validate);
        }
    }

    public record Size(String id, int weight, int min, int max) { }

    private static String bundled(String path) throws IOException {
        try (var in = Objects.requireNonNull(AsteroidConfig.class.getResourceAsStream(path), path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static AsteroidConfig previousDefaults() throws IOException {
        return GSON.fromJson(bundled("/migration/orionstech/asteroids-v1.json"), AsteroidConfig.class);
    }

    public static void load() {
        var file = FMLPaths.CONFIGDIR.get().resolve("orionstech/asteroids.json");
        current = null;
        try {
            boolean fresh = Files.notExists(file);
            var json = JsonParser.parseString(fresh ? bundled("/defaults/orionstech/asteroids.json") : Files.readString(file));
            // Replace only the unmodified stock table. Keep custom timing, sizes and extra fields.
            boolean legacy = !fresh && GSON.toJsonTree(previousDefaults().types()).equals(json.getAsJsonObject().get("types"));
            var previousTypes = JsonParser.parseString(bundled("/migration/orionstech/asteroids-v2.json")).getAsJsonObject().get("types");
            boolean upgrade = legacy || !fresh && previousTypes.equals(json.getAsJsonObject().get("types"));
            if (upgrade) {
                var defaults = JsonParser.parseString(bundled("/defaults/orionstech/asteroids.json")).getAsJsonObject();
                json.getAsJsonObject().add("types", defaults.get("types"));
            }
            var config = GSON.fromJson(json, AsteroidConfig.class);
            config.validate();
            if (fresh || upgrade) {
                Files.createDirectories(file.getParent());
                var backup = file.resolveSibling(legacy ? "asteroids-v1.json.bak" : "asteroids-v2.json.bak");
                if (upgrade && Files.notExists(backup)) Files.copy(file, backup);
                var temp = Files.createTempFile(file.getParent(), "asteroids-", ".tmp");
                try {
                    Files.writeString(temp, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
            current = config;
        } catch (IOException | RuntimeException error) {
            SpacedCore.LOGGER.error("Cannot load {}. New asteroid discoveries disabled. File left unchanged.", file, error);
        }
    }

    public static List<Type> configuredTypes() { return current == null ? List.of() : List.copyOf(current.types); }
    public static List<Type> defaultTypes() {
        try { return List.copyOf(GSON.fromJson(bundled("/defaults/orionstech/asteroids.json"), AsteroidConfig.class).types); }
        catch (IOException | RuntimeException error) { SpacedCore.LOGGER.error("Cannot read bundled asteroid display table", error); return List.of(); }
    }

    public static int limit() { return current == null ? 0 : current.maxAsteroids; }

    private static void validateId(String id) {
        if (id == null || id.isBlank() || id.length() > 32) throw new IllegalArgumentException("Invalid asteroid id");
    }

    private void validate() {
        if (maxAsteroids < 1 || maxAsteroids > 1024 || travelTicks < 1 || miningTicks < 1) {
            throw new IllegalArgumentException("Expected maxAsteroids 1..1024 and positive durations");
        }
        types.forEach(Type::validate);
        for (Size size : sizes) {
            validateId(size.id);
            if (size.min < 1 || size.max < size.min) throw new IllegalArgumentException("Invalid range " + size.id);
        }
        weightSum(types, Type::weight);
        weightSum(sizes, Size::weight);
    }

    private static <T> int weightSum(List<T> list, ToIntFunction<T> weight) {
        int sum = 0;
        for (T value : list) {
            int w = weight.applyAsInt(value);
            if (w < 0) throw new IllegalArgumentException("Negative discovery weight");
            sum = Math.addExact(sum, w);
        }
        if (sum == 0) throw new IllegalArgumentException("No positive discovery weight");
        return sum;
    }

    private static <T> T pick(List<T> list, ToIntFunction<T> weight, RandomSource random) {
        int roll = random.nextInt(weightSum(list, weight));
        for (T value : list) if ((roll -= weight.applyAsInt(value)) < 0) return value;
        throw new IllegalStateException("Invalid discovery weight");
    }

    public static List<String> typeIds() {
        return current == null ? List.of() : current.types.stream().map(Type::id).distinct().toList();
    }

    static AsteroidBelt.Body discover(RandomSource random) { return discover(random, null); }

    static AsteroidBelt.Body discover(RandomSource random, java.util.UUID source) {
        Type type = pick(current.types, Type::weight, random);
        Size size = pick(current.sizes, Size::weight, random);
        int total = size.min + random.nextInt(size.max - size.min + 1);
        return new AsteroidBelt.Body(java.util.UUID.randomUUID(), type, size.id, total, total,
                current.travelTicks, current.miningTicks, false, source);
    }
}
