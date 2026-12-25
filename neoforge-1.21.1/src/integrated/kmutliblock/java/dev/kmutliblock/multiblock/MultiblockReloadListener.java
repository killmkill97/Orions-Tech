package dev.kmutliblock.multiblock;

import dev.oriontech.neoforge.pressure.PressureRequirement;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.kmutliblock.Kmutliblock;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
    private static final String DIRECTORY = "kmutliblock/multiblocks";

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
                        Kmutliblock.LOGGER.error("Failed to load multiblock definition {}", entry.getKey(), exception);
                    }
                });
        MultiblockDefinitions.replaceData(definitions);
        Kmutliblock.LOGGER.info("Loaded {} Kmutliblock multiblock definition(s)", definitions.size());
    }

    public static MachineDefinition parseDefinition(ResourceLocation id, JsonElement element) {
        JsonObject json = GsonHelper.convertToJsonObject(element, "multiblock definition");
        String machineNbt = GsonHelper.getAsString(json, "machine_nbt", id.toString());
        ResourceLocation controllerMachineId = ResourceLocation.tryParse(machineNbt);
        if (controllerMachineId == null) {
            throw new IllegalArgumentException("Invalid machine_nbt value: " + machineNbt);
        }
        if (!machineNbt.contains(":")) {
            controllerMachineId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), controllerMachineId.getPath());
        }
        Component displayName = Component.literal(GsonHelper.getAsString(json, "display_name", id.toString()));
        Map<String, StructureDefinition> structures = new LinkedHashMap<>();
        if (json.has("structures")) {
            JsonObject structureJson = GsonHelper.getAsJsonObject(json, "structures");
            for (Map.Entry<String, JsonElement> entry : structureJson.entrySet()) {
                structures.put(entry.getKey(), parseStructure(entry.getKey(),
                        GsonHelper.convertToJsonObject(entry.getValue(), "structure " + entry.getKey())));
            }
        } else {
            structures.put("main", parseStructure("main", json));
        }
        if (structures.isEmpty()) throw new IllegalArgumentException("multiblock must define at least one structure");
        Map<String, VariableDefinition> variables = parseVariables(GsonHelper.getAsJsonObject(json, "variables", new JsonObject()));
        ResourceLocation machineFront = parseOptionalTexture(json, "machine_front");
        ResourceLocation machineBase = parseOptionalTexture(json, "machine_base");
        return new MachineDefinition(id, controllerMachineId, displayName, structures, variables,
                machineFront, machineBase, PressureRequirement.read(json),
                GsonHelper.getAsInt(json, "heat_capacity", 0),
                json.has("heat_per_fe") ? json.get("heat_per_fe").getAsBigDecimal().movePointRight(6).longValueExact() : 0);
    }

    private static ResourceLocation parseOptionalTexture(JsonObject json, String field) {
        if (!json.has(field) || json.get(field).isJsonNull() || json.get(field).getAsString().isBlank()) return null;
        String value = json.get(field).getAsString().trim();
        ResourceLocation texture = ResourceLocation.tryParse(value);
        if (texture == null) throw new IllegalArgumentException("Invalid " + field + " texture resource: " + value);
        return texture;
    }

    private static MachineDefinition parse(ResourceLocation id, JsonElement element) {
        return parseDefinition(id, element);
    }

    public static StructureDefinition parseStructure(String id, JsonObject json) {
        ResourceLocation casing = null;
        if (json.has("casing")) {
            String casingValue = GsonHelper.getAsString(json, "casing");
            casing = ResourceLocation.tryParse(casingValue);
            if (casing == null) throw new IllegalArgumentException("Invalid casing block id: " + casingValue);
        }
        BlockPos controllerOffset = parseBlockPos(GsonHelper.getAsJsonArray(json, "controller_offset"));
        List<List<String>> layers = parseLayers(GsonHelper.getAsJsonArray(json, "layers"));
        Map<Character, KeyDefinition> keys = parseKeys(GsonHelper.getAsJsonObject(json, "keys"));
        JsonObject parts = GsonHelper.getAsJsonObject(json, "parts", new JsonObject());
        Set<Character> replaceableKeys = parseCharacterSet(GsonHelper.getAsJsonArray(parts, "replaceable_keys", new JsonArray()));
        Set<PartRole> allowedParts = parseRoleSet(GsonHelper.getAsJsonArray(parts, "allowed", new JsonArray()));
        Map<Character, Set<PartRole>> keyAllowedParts = parseKeyAllowedParts(GsonHelper.getAsJsonObject(parts, "key_allowed", new JsonObject()));
        Map<Character, VoltageTierRange> keyVoltageRanges = parseKeyVoltageRanges(GsonHelper.getAsJsonObject(parts, "key_voltage_ranges", new JsonObject()));
        Map<Character, Integer> minimumBlocks = parseMinimumBlocks(GsonHelper.getAsJsonObject(parts, "minimum_blocks", new JsonObject()));
        Map<PartRole, Integer> minimumParts = parseMinimumParts(GsonHelper.getAsJsonObject(parts, "minimum", new JsonObject()));
        Map<PartRole, Integer> maximumParts = parseMaximumParts(GsonHelper.getAsJsonObject(parts, "maximum", new JsonObject()));
        return new StructureDefinition(id, casing, controllerOffset, layers, keys, replaceableKeys, allowedParts,
                keyAllowedParts, keyVoltageRanges, minimumBlocks, minimumParts, maximumParts);
    }

    private static Map<String, VariableDefinition> parseVariables(JsonObject json) {
        Map<String, VariableDefinition> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            JsonObject variable = GsonHelper.convertToJsonObject(entry.getValue(), "variable " + entry.getKey());
            VariableType type = VariableType.parse(GsonHelper.getAsString(variable, "type"));
            JsonElement defaultValue = variable.get("default");
            if (defaultValue == null) throw new IllegalArgumentException("Variable " + entry.getKey() + " requires a default value");
            values.put(entry.getKey(), new VariableDefinition(entry.getKey(), type, switch (type) {
                case BOOLEAN -> defaultValue.getAsBoolean();
                case INT -> defaultValue.getAsInt();
                case LONG -> defaultValue.getAsLong();
                case DOUBLE -> defaultValue.getAsDouble();
                case STRING -> defaultValue.getAsString();
            }));
        }
        return Map.copyOf(values);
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
            Direction facing = null;
            if (json.has("facing")) {
                facing = Direction.byName(GsonHelper.getAsString(json, "facing"));
                if (facing == null) throw new IllegalArgumentException("Invalid facing in key " + entry.getKey());
            }
            keys.put(
                    entry.getKey().charAt(0),
                    new KeyDefinition(
                            Set.copyOf(blocks),
                            Set.copyOf(tags),
                            GsonHelper.getAsBoolean(json, "air", false),
                            GsonHelper.getAsBoolean(json, "controller", false),
                            facing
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
                            dev.kmutliblock.voltage.NFVoltageTier.byId(GsonHelper.getAsString(range, "min", "lv")),
                            dev.kmutliblock.voltage.NFVoltageTier.byId(GsonHelper.getAsString(range, "max", "luv"))
                    )
            );
        }
        return Map.copyOf(values);
    }

    private static Map<Character, Integer> parseMinimumBlocks(JsonObject json) {
        Map<Character, Integer> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (entry.getKey().length() != 1) {
                throw new IllegalArgumentException("minimum_blocks keys must be one character");
            }
            int count = entry.getValue().getAsInt();
            if (count < 0) throw new IllegalArgumentException("minimum_blocks values must not be negative");
            values.put(entry.getKey().charAt(0), count);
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

}
