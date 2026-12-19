package dev.oriontech.neoforge.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.neoforge.registries.*;
import java.util.*;

/** 묘목/자연 생성은 같은 데이터 기반 configured feature를 사용한다. */
public final class ModRubberTrees {
    public static final ResourceKey<ConfiguredFeature<?,?>> TREE=ResourceKey.create(Registries.CONFIGURED_FEATURE,ResourceLocation.parse("orionstech:rubber_tree"));
    private static final TreeGrower GROWER=new TreeGrower("orionstech:rubber",Optional.empty(),Optional.of(TREE),Optional.empty());
    public static final DeferredBlock<RotatedPillarBlock> STRIPPED_LOG=ModBlocks.BLOCKS.register("stripped_rubber_log",()->new RotatedPillarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STRIPPED_OAK_LOG)));
    public static final DeferredBlock<RotatedPillarBlock> LOG=ModBlocks.BLOCKS.register("rubber_log",()->new dev.oriontech.neoforge.tree.RubberLogBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG)));
    public static final DeferredBlock<Block> PLANKS=ModBlocks.BLOCKS.register("rubber_planks",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    public static final DeferredBlock<LeavesBlock> LEAVES=ModBlocks.BLOCKS.register("rubber_leaves",()->new LeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)));
    public static final DeferredBlock<SaplingBlock> SAPLING=ModBlocks.BLOCKS.register("rubber_sapling",()->new SaplingBlock(GROWER,BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING)));
    public static final DeferredItem<BlockItem> LOG_ITEM=item("rubber_log",LOG),PLANKS_ITEM=item("rubber_planks",PLANKS),LEAVES_ITEM=item("rubber_leaves",LEAVES),SAPLING_ITEM=item("rubber_sapling",SAPLING);
    public static final DeferredItem<BlockItem> STRIPPED_LOG_ITEM=item("stripped_rubber_log",STRIPPED_LOG);
    public static final List<DeferredItem<BlockItem>> ITEMS=List.of(LOG_ITEM,STRIPPED_LOG_ITEM,PLANKS_ITEM,LEAVES_ITEM,SAPLING_ITEM);
    private static DeferredItem<BlockItem> item(String id,DeferredBlock<? extends Block> block){return ModItems.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()));}
    public static void initialize(){}
    public static void commonSetup(){
        var fire=(FireBlock)Blocks.FIRE;fire.setFlammable(LOG.get(),5,5);fire.setFlammable(STRIPPED_LOG.get(),5,5);fire.setFlammable(PLANKS.get(),5,20);fire.setFlammable(LEAVES.get(),30,60);
    }
    private ModRubberTrees(){}
}
