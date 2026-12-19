package dev.oriontech.neoforge.registry;

import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.registries.*;

/** 비금속 광석은 금속 원석/가공 자동 등록 목록과 분리한다. */
public final class ModSulfurOre {
    public static final int TINT=0xFFE5D452;
    public static final DeferredBlock<Block> STONE=ModBlocks.BLOCKS.register("sulfur_ore",()->new Block(Block.Properties.ofFullCopy(Blocks.IRON_ORE)));
    public static final DeferredBlock<Block> DEEPSLATE=ModBlocks.BLOCKS.register("deepslate_sulfur_ore",()->new Block(Block.Properties.ofFullCopy(Blocks.DEEPSLATE_IRON_ORE)));
    public static final DeferredItem<BlockItem> STONE_ITEM=ModItems.ITEMS.register("sulfur_ore",()->new BlockItem(STONE.get(),new Item.Properties()));
    public static final DeferredItem<BlockItem> DEEPSLATE_ITEM=ModItems.ITEMS.register("deepslate_sulfur_ore",()->new BlockItem(DEEPSLATE.get(),new Item.Properties()));
    public static void initialize(){}
    public static boolean isSulfur(Block block){return STONE.isBound()&&STONE.get()==block||DEEPSLATE.isBound()&&DEEPSLATE.get()==block;}
    private ModSulfurOre(){}
}
