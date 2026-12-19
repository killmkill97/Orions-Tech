package dev.oriontech.neoforge.registry;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
/** 전용 희귀 광석 등록. 후처리 형태는 ModOreProcessing의 공통 Source에 연결한다. */
public final class ModNeodymium {
 public static final DeferredBlock<Block> ORE=ModBlocks.BLOCKS.register("neodymium_ore",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.DIAMOND_ORE)));
 public static final DeferredBlock<Block> DEEPSLATE=ModBlocks.BLOCKS.register("deepslate_neodymium_ore",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_DIAMOND_ORE)));
 public static final DeferredItem<BlockItem> ORE_ITEM=ModItems.ITEMS.register("neodymium_ore",()->new BlockItem(ORE.get(),new Item.Properties()));
 public static final DeferredItem<BlockItem> DEEPSLATE_ITEM=ModItems.ITEMS.register("deepslate_neodymium_ore",()->new BlockItem(DEEPSLATE.get(),new Item.Properties()));
 public static void initialize(){}
 private ModNeodymium(){}
}
