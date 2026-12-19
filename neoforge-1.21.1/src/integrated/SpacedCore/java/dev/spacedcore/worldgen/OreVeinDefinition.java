package dev.spacedcore.worldgen;

import dev.spacedcore.space.PlanetOreVein.Rarity;
import java.util.List;

/** One GregTech-style grouped ore vein definition. */
public record OreVeinDefinition(String id, Rarity rarity, List<String> materials) {
    public OreVeinDefinition {
        id = id == null || id.isBlank() ? "unknown" : id;
        rarity = rarity == null ? Rarity.COMMON : rarity;
        materials = List.copyOf(materials == null ? List.of() : materials);
    }
}
