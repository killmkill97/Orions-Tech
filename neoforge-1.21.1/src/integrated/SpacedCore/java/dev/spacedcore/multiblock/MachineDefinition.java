package dev.spacedcore.multiblock;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public record MachineDefinition(
        ResourceLocation id,
        Component displayName,
        BlockPos controllerOffset,
        List<List<String>> layers,
        Map<Character, KeyDefinition> keys,
        Set<Character> replaceableKeys,
        Set<PartRole> allowedParts,
        Map<Character, Set<PartRole>> keyAllowedParts,
        Map<Character, VoltageTierRange> keyVoltageRanges,
        Map<PartRole, Integer> minimumParts,
        Map<PartRole, Integer> maximumParts
) {
    public int height() {
        return this.layers.size();
    }

    public int depth() {
        return this.layers.isEmpty() ? 0 : this.layers.get(0).size();
    }

    public int width() {
        return this.depth() == 0 ? 0 : this.layers.get(0).get(0).length();
    }

    public char keyAt(int x, int y, int z) {
        return this.layers.get(y).get(z).charAt(x);
    }
}
