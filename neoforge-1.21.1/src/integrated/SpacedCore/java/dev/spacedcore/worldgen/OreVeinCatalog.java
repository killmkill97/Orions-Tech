package dev.spacedcore.worldgen;

import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.space.PlanetOreVein.Rarity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/** Shared vein catalog used by real dimensions and generated planets. */
public final class OreVeinCatalog {
    private static final Set<String> INDIRECT_RARE_EARTHS = Set.of(
            "neodymium",
            "lanthanum",
            "samarium",
            "yttrium"
    );
    private static final List<OreVeinDefinition> DEFINITIONS = List.of(
            vein("iron_copper", Rarity.COMMON, "iron", "copper"),
            vein("nickel", Rarity.COMMON, "nickel"),
            vein("tin", Rarity.COMMON, "tin"),
            vein("lead_silver", Rarity.COMMON, "lead", "silver"),
            vein("gold_iron", Rarity.COMMON, "gold", "iron"),

            vein("aluminum_titanium", Rarity.UNCOMMON, "aluminum", "titanium"),
            vein("platinum_copper", Rarity.UNCOMMON, "platinum", "copper"),
            vein("uranium_lead", Rarity.UNCOMMON, "uranium", "lead"),
            vein("chromium_redstone", Rarity.UNCOMMON, "chromium", "redstone"),
            vein("niobium_tantalum", Rarity.UNCOMMON, "niobium", "tantalum"),
            vein("manganese", Rarity.UNCOMMON, "manganese"),

            vein("tungsten_platinum", Rarity.RARE, "tungsten", "platinum"),
            vein("beryllium_lithium", Rarity.RARE, "beryllium", "lithium"),
            vein("neodymium_iridium_postium", Rarity.RARE, "neodymium", "iridium", "postium"),
            vein("iridium_osmium", Rarity.RARE, "iridium", "osmium"),
            vein("monazite_rare_earths", Rarity.RARE, "monazite", "lanthanum", "samarium", "yttrium"),

            vein("telluriconium_aremisium", Rarity.VERY_RARE, "telluriconium", "aremisium"),
            vein("ohmstronium_osmium", Rarity.VERY_RARE, "ohmstronium", "osmium"),
            vein("tetrium_magnexium", Rarity.VERY_RARE, "tetrium", "magnexium")
    );

    private OreVeinCatalog() {
    }

    public static List<OreVeinDefinition> definitions() {
        return DEFINITIONS;
    }

    public static boolean containsMaterial(String materialId) {
        return DEFINITIONS.stream().anyMatch(definition -> definition.materials().contains(materialId));
    }

    public static boolean isDirectOreMaterial(String materialId) {
        return containsMaterial(materialId) && !INDIRECT_RARE_EARTHS.contains(materialId);
    }

    public static Optional<OreVeinDefinition> select(RandomSource random, ResourceLocation profile) {
        List<OreVeinDefinition> available = DEFINITIONS.stream()
                .filter(definition -> !supportedMaterials(definition).isEmpty())
                .toList();
        if (available.isEmpty()) {
            return Optional.empty();
        }

        String profilePath = profile == null ? "balanced" : profile.getPath();
        int totalWeight = available.stream().mapToInt(definition -> weight(definition, profilePath)).sum();
        int roll = random.nextInt(Math.max(1, totalWeight));
        for (OreVeinDefinition definition : available) {
            roll -= weight(definition, profilePath);
            if (roll < 0) {
                return Optional.of(definition);
            }
        }
        return Optional.of(available.getLast());
    }

    public static Optional<OreVeinDefinition> select(RandomSource random, Map<String, Integer> placementShares) {
        List<OreVeinDefinition> available = DEFINITIONS.stream()
                .filter(definition -> placementShares.getOrDefault(definition.id(), 0) > 0)
                .filter(definition -> !supportedMaterials(definition).isEmpty())
                .toList();
        int totalWeight = available.stream()
                .mapToInt(definition -> placementShares.getOrDefault(definition.id(), 0))
                .sum();
        if (available.isEmpty() || totalWeight <= 0) {
            return Optional.empty();
        }
        int roll = random.nextInt(totalWeight);
        for (OreVeinDefinition definition : available) {
            roll -= placementShares.getOrDefault(definition.id(), 0);
            if (roll < 0) {
                return Optional.of(definition);
            }
        }
        return Optional.of(available.getLast());
    }

    public static List<NFMaterial> supportedMaterials(OreVeinDefinition definition) {
        List<NFMaterial> materials = new ArrayList<>();
        for (String id : definition.materials()) {
            Arrays.stream(NFMaterial.values())
                    .filter(material -> material.id().equals(id))
                    .filter(material -> isDirectOreMaterial(material.id()))
                    .findFirst()
                    .ifPresent(materials::add);
        }
        return List.copyOf(materials);
    }

    private static int weight(OreVeinDefinition definition, String profilePath) {
        int base = switch (definition.rarity()) {
            case COMMON -> 60;
            case UNCOMMON -> 28;
            case RARE -> 9;
            case VERY_RARE -> 3;
        };
        if (profilePath.endsWith("_rich")) {
            String richMaterial = profilePath.substring(0, profilePath.length() - "_rich".length());
            if (definition.materials().contains(richMaterial)) {
                return base * 4;
            }
        }
        return base;
    }

    private static OreVeinDefinition vein(String id, Rarity rarity, String... materials) {
        return new OreVeinDefinition(id, rarity, List.of(materials));
    }
}
