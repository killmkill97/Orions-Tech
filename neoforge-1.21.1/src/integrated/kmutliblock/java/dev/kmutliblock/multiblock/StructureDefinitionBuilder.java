package dev.kmutliblock.multiblock;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Defines a named multiblock pattern directly in Java. */
public final class StructureDefinitionBuilder {
    private final String id;
    private ResourceLocation casing;
    private BlockPos controllerOffset = BlockPos.ZERO;
    private final List<List<String>> layers = new ArrayList<>();
    private final Map<Character, KeyDefinition> keys = new LinkedHashMap<>();
    private final Map<Character, Set<PartRole>> allowedParts = new LinkedHashMap<>();
    private final Map<Character, VoltageTierRange> voltageRanges = new LinkedHashMap<>();
    private final Map<Character, Integer> minimumBlocks = new LinkedHashMap<>();
    private final Map<PartRole, Integer> minimumParts = new EnumMap<>(PartRole.class);
    private final Map<PartRole, Integer> maximumParts = new EnumMap<>(PartRole.class);

    public StructureDefinitionBuilder(String id) {
        this.id = id;
    }

    public StructureDefinitionBuilder casing(ResourceLocation blockId) {
        this.casing = blockId;
        return this;
    }

    public StructureDefinitionBuilder controllerOffset(int x, int y, int z) {
        this.controllerOffset = new BlockPos(x, y, z);
        return this;
    }

    public StructureDefinitionBuilder layer(String... rows) {
        this.layers.add(List.of(rows));
        return this;
    }

    public StructureDefinitionBuilder key(char key, KeyDefinition definition) {
        if (this.keys.putIfAbsent(key, definition) != null) {
            throw new IllegalArgumentException("Duplicate pattern key: " + key);
        }
        return this;
    }

    public StructureDefinitionBuilder controller(char key) {
        return this.key(key, new KeyDefinition(Set.of(), Set.of(), false, true));
    }

    public StructureDefinitionBuilder blocks(char key, ResourceLocation... blockIds) {
        return this.key(key, new KeyDefinition(Set.of(blockIds), Set.of(), false, false));
    }

    public StructureDefinitionBuilder tag(char key, ResourceLocation tagId) {
        return this.key(key, new KeyDefinition(Set.of(), Set.of(TagKey.create(Registries.BLOCK, tagId)), false, false));
    }

    public StructureDefinitionBuilder allowParts(char key, PartRole... roles) {
        this.allowedParts.put(key, Set.of(roles));
        return this;
    }

    public StructureDefinitionBuilder voltageRange(char key, VoltageTierRange range) {
        this.voltageRanges.put(key, range);
        return this;
    }

    public StructureDefinitionBuilder minimumBlocks(char key, int count) {
        this.minimumBlocks.put(key, count(count));
        return this;
    }

    public StructureDefinitionBuilder minimumParts(PartRole role, int count) {
        this.minimumParts.put(role, count(count));
        return this;
    }

    public StructureDefinitionBuilder maximumParts(PartRole role, int count) {
        this.maximumParts.put(role, count(count));
        return this;
    }

    public StructureDefinition build() {
        return new StructureDefinition(this.id, this.casing, this.controllerOffset, this.layers, this.keys,
                this.allowedParts.keySet(), Set.of(), this.allowedParts, this.voltageRanges, this.minimumBlocks,
                this.minimumParts, this.maximumParts);
    }

    private static int count(int count) {
        if (count < 0) throw new IllegalArgumentException("Pattern limits must not be negative");
        return count;
    }
}
