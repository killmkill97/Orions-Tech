package dev.kmutliblock.multiblock;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** One named, independently scannable pattern belonging to a multiblock. */
public record StructureDefinition(
        String id,
        ResourceLocation casing,
        BlockPos controllerOffset,
        List<List<String>> layers,
        Map<Character, KeyDefinition> keys,
        Set<Character> replaceableKeys,
        Set<PartRole> allowedParts,
        Map<Character, Set<PartRole>> keyAllowedParts,
        Map<Character, VoltageTierRange> keyVoltageRanges,
        Map<Character, Integer> minimumBlocks,
        Map<PartRole, Integer> minimumParts,
        Map<PartRole, Integer> maximumParts
) {
    public StructureDefinition {
        layers = layers.stream().map(List::copyOf).toList();
        if (layers.isEmpty() || layers.getFirst().isEmpty() || layers.getFirst().getFirst().isEmpty()) {
            throw new IllegalArgumentException("Multiblock pattern must not be empty");
        }
        int depth = layers.getFirst().size();
        int width = layers.getFirst().getFirst().length();
        for (List<String> layer : layers) {
            if (layer.size() != depth) throw new IllegalArgumentException("All layers must have the same depth");
            for (String row : layer) {
                if (row.length() != width) throw new IllegalArgumentException("All pattern rows must have the same width");
            }
        }
        keys = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(keys));
        replaceableKeys = Set.copyOf(replaceableKeys);
        allowedParts = Set.copyOf(allowedParts);
        keyAllowedParts = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(keyAllowedParts));
        keyVoltageRanges = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(keyVoltageRanges));
        minimumBlocks = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(minimumBlocks));
        minimumParts = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(minimumParts));
        maximumParts = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(maximumParts));
    }

    public int height() { return this.layers.size(); }
    public int depth() { return this.layers.isEmpty() ? 0 : this.layers.getFirst().size(); }
    public int width() { return this.depth() == 0 ? 0 : this.layers.getFirst().getFirst().length(); }
    public char keyAt(int x, int y, int z) { return this.layers.get(y).get(z).charAt(x); }
}
