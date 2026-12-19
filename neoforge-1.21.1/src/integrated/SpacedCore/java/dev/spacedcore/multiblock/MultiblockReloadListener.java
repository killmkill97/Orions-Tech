package dev.spacedcore.multiblock;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.spacedcore.SpacedCore;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

public final class MultiblockReloadListener extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new Gson();
    // Keep the definition directory distinct from Spaced Out 2's reload listener.
    private static final String DIRECTORY = "spaced_core/multiblocks";

    private MultiblockReloadListener() {
        super(GSON, DIRECTORY);
    }

    public static void register(AddReloadListenerEvent event) {
        event.addListener(new MultiblockReloadListener());
    }

    @Override
    protected void apply(
            Map<ResourceLocation, JsonElement> entries,
            ResourceManager resourceManager,
            ProfilerFiller profiler
    ) {
        Map<ResourceLocation, MachineDefinition> definitions = new LinkedHashMap<>();
        entries.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    try {
                        definitions.put(entry.getKey(), parse(entry.getKey(), entry.getValue()));
                    } catch (RuntimeException exception) {
                        SpacedCore.LOGGER.error("Failed to load multiblock definition {}", entry.getKey(), exception);
                    }
                });
        MultiblockDefinitions.replace(definitions);
        SpacedCore.LOGGER.info("Loaded {} SpacedCore multiblock definition(s)", definitions.size());
    }

    private static MachineDefinition parse(ResourceLocation id, JsonElement element) {
        JsonObject json = GsonHelper.convertToJsonObject(element, "multiblock definition");
        Component displayName = Component.literal(GsonHelper.getAsString(json, "display_name", id.toString()));
        BlockPos controllerOffset = parseBlockPos(GsonHelper.getAsJsonArray(json, "controller_offset"));
        List<List<String>> layers = parseLayers(GsonHelper.getAsJsonArray(json, "layers"));
        Map<Character, KeyDefinition> keys = parseKeys(GsonHelper.getAsJsonObject(json, "keys"));

        JsonObject parts = GsonHelper.getAsJsonObject(json, "parts", new JsonObject());
        Set<Character> replaceableKeys = parseCharacterSet(GsonHelper.getAsJsonArray(parts, "replaceable_keys", new JsonArray()));
        Set<PartRole> allowedParts = parseRoleSet(GsonHelper.getAsJsonArray(parts, "allowed", new JsonArray()));
        Map<Character, Set<PartRole>> keyAllowedParts = parseKeyAllowedParts(GsonHelper.getAsJsonObject(parts, "key_allowed", new JsonObject()));
        Map<Character, VoltageTierRange> keyVoltageRanges = parseKeyVoltageRanges(GsonHelper.getAsJsonObject(parts, "key_voltage_ranges", new JsonObject()));
        Map<PartRole, Integer> minimumParts = parseMinimumParts(GsonHelper.getAsJsonObject(parts, "minimum", new JsonObject()));
        Map<PartRole, Integer> maximumParts = parseMaximumParts(GsonHelper.getAsJsonObject(parts, "maximum", new JsonObject()));

        validateRectangular(layers);
        return new MachineDefinition(
                id,
                displayName,
                controllerOffset,
                layers,
                keys,
                replaceableKeys,
                allowedParts,
                keyAllowedParts,
                keyVoltageRanges,
                minimumParts,
                maximumParts
        );
    }

    private static BlockPos parseBlockPos(JsonArray array) {
        if (array.size() != 3) {
            throw new IllegalArgumentException("controller_offset must contain exactly three integers");
        }
        return new BlockPos(array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt());
    }

    private static List<List<String>> parseLayers(JsonArray layers) {
        return layers.asList().stream()
                .map(layer -> GsonHelper.convertToJsonArray(layer, "layer").asList().stream()
                        .map(JsonElement::getAsString)
                        .toList())
                .toList();
    }

    private static Map<Character, KeyDefinition> parseKeys(JsonObject keysJson) {
        Map<Character, KeyDefinition> keys = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : keysJson.entrySet()) {
            if (entry.getKey().length() != 1) {
                throw new IllegalArgumentException("Pattern key must be one character: " + entry.getKey());
            }

            JsonObject json = GsonHelper.convertToJsonObject(entry.getValue(), "key definition");
            Set<ResourceLocation> blocks = new LinkedHashSet<>();
            JsonArray blockArray = GsonHelper.getAsJsonArray(json, "blocks", new JsonArray());
            for (JsonElement blockElement : blockArray) {
                ResourceLocation blockId = ResourceLocation.tryParse(blockElement.getAsString());
                if (blockId == null) {
                    throw new IllegalArgumentException("Invalid block id in key " + entry.getKey());
                }
                blocks.add(blockId);
            }
            Set<TagKey<Block>> tags = new LinkedHashSet<>();
            JsonArray tagArray = GsonHelper.getAsJsonArray(json, "tags", new JsonArray());
            for (JsonElement tagElement : tagArray) {
                ResourceLocation tagId = ResourceLocation.tryParse(tagElement.getAsString());
                if (tagId == null) {
                    throw new IllegalArgumentException("Invalid block tag id in key " + entry.getKey());
                }
                tags.add(TagKey.create(Registries.BLOCK, tagId));
            }
            keys.put(
                    entry.getKey().charAt(0),
                    new KeyDefinition(
                            Set.copyOf(blocks),
                            Set.copyOf(tags),
                            GsonHelper.getAsBoolean(json, "air", false),
                            GsonHelper.getAsBoolean(json, "controller", false)
                    )
            );
        }
        return keys;
    }

    private static Set<Character> parseCharacterSet(JsonArray array) {
        Set<Character> values = new LinkedHashSet<>();
        for (JsonElement element : array) {
            String value = element.getAsString();
            if (value.length() != 1) {
                throw new IllegalArgumentException("replaceable_keys entries must be one character");
            }
            values.add(value.charAt(0));
        }
        return Set.copyOf(values);
    }

    private static Set<PartRole> parseRoleSet(JsonArray array) {
        Set<PartRole> roles = new LinkedHashSet<>();
        for (JsonElement element : array) {
            roles.add(PartRole.byId(element.getAsString()));
        }
        return Set.copyOf(roles);
    }

    private static Map<Character, Set<PartRole>> parseKeyAllowedParts(JsonObject json) {
        Map<Character, Set<PartRole>> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (entry.getKey().length() != 1) {
                throw new IllegalArgumentException("key_allowed entries must be one character");
            }
            values.put(
                    entry.getKey().charAt(0),
                    parseRoleSet(GsonHelper.convertToJsonArray(entry.getValue(), "key_allowed entry"))
            );
        }
        return Map.copyOf(values);
    }

    private static Map<Character, VoltageTierRange> parseKeyVoltageRanges(JsonObject json) {
        Map<Character, VoltageTierRange> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (entry.getKey().length() != 1) {
                throw new IllegalArgumentException("key_voltage_ranges entries must be one character");
            }
            JsonObject range = GsonHelper.convertToJsonObject(entry.getValue(), "key_voltage_ranges entry");
            values.put(
                    entry.getKey().charAt(0),
                    new VoltageTierRange(
                            dev.spacedcore.voltage.NFVoltageTier.byId(GsonHelper.getAsString(range, "min", "lv")),
                            dev.spacedcore.voltage.NFVoltageTier.byId(GsonHelper.getAsString(range, "max", "ulv"))
                    )
            );
        }
        return Map.copyOf(values);
    }

    private static Map<PartRole, Integer> parseMinimumParts(JsonObject json) {
        Map<PartRole, Integer> parts = new EnumMap<>(PartRole.class);
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            parts.put(PartRole.byId(entry.getKey()), Math.max(0, entry.getValue().getAsInt()));
        }
        return Map.copyOf(parts);
    }

    private static Map<PartRole, Integer> parseMaximumParts(JsonObject json) {
        Map<PartRole, Integer> parts = new EnumMap<>(PartRole.class);
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            parts.put(PartRole.byId(entry.getKey()), Math.max(0, entry.getValue().getAsInt()));
        }
        return Map.copyOf(parts);
    }

    private static void validateRectangular(List<List<String>> layers) {
        if (layers.isEmpty() || layers.get(0).isEmpty()) {
            throw new IllegalArgumentException("multiblock pattern must not be empty");
        }
        int depth = layers.get(0).size();
        int width = layers.get(0).get(0).length();
        for (List<String> layer : layers) {
            if (layer.size() != depth) {
                throw new IllegalArgumentException("all layers must have the same depth");
            }
            for (String row : layer) {
                if (row.length() != width) {
                    throw new IllegalArgumentException("all pattern rows must have the same width");
                }
            }
        }
    }
}
