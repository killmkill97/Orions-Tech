package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.material.MetalTints;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

public final class ModPlanetOres {
    public static final ResourceLocation MOON = ResourceLocation.parse("orionstech:moon");
    public static final ResourceLocation MARS = ResourceLocation.parse("orionstech:mars");

    public record Ore(ResourceLocation planet, String metal, int tint, int weight,
                      DeferredBlock<Block> block, DeferredItem<BlockItem> item) {}

    public static final List<Ore> ORES = List.of(
            ore(MOON, "aluminum", MetalTints.ALUMINUM, 1),
            ore(MOON, "iron", MetalTints.IRON, 2),
            ore(MOON, "ilmenite", MetalTints.ILMENITE, 1),
            ore(MOON, "magnesium", MetalTints.MAGNESIUM, 1),
            ore(MOON, "chromium", MetalTints.CHROMIUM, 1),
            ore(MOON, "gallium", MetalTints.GALLIUM, 1),
            ore(MARS, "iron", MetalTints.IRON, 3),
            ore(MARS, "sulfur", ModSulfurOre.TINT, 3),
            ore(MARS, "aluminum", MetalTints.ALUMINUM, 2),
            ore(MARS, "manganese", MetalTints.MANGANESE, 1));

    private static Ore ore(ResourceLocation planet, String metal, int tint, int weight) {
        String id = planet.getPath() + "_" + metal + "_ore";
        var block = ModBlocks.BLOCKS.register(id, () -> new Block(Block.Properties.ofFullCopy(Blocks.IRON_ORE)));
        return new Ore(planet, metal, tint, weight, block, ModItems.ITEMS.registerSimpleBlockItem(id, block));
    }

    public static void initialize() {}
    private ModPlanetOres() {}
}
