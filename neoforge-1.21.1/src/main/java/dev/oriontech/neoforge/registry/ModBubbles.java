package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.bubble.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import java.util.List;

public final class ModBubbles {
    public static final DeferredBlock<VoidBubbleBlock> BUBBLE=ModBlocks.BLOCKS.register("void_bubble",()->
            new VoidBubbleBlock(BlockBehaviour.Properties.of().strength(2,6).noOcclusion().noCollission().sound(SoundType.GLASS)));
    public static final DeferredBlock<Block> RETURN=ModBlocks.BLOCKS.register("void_return",()->
            new Block(BlockBehaviour.Properties.of().strength(2,6).sound(SoundType.STONE)));
    public static final DeferredItem<Item> BUBBLE_ITEM=ModItems.ITEMS.register("void_bubble",()->new VoidBubbleItem(BUBBLE.get(),new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> RETURN_ITEM=ModItems.ITEMS.register("void_return",()->new BlockItem(RETURN.get(),new Item.Properties()));
    public static final List<DeferredItem<Item>> ITEMS=List.of(BUBBLE_ITEM,RETURN_ITEM);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<VoidBubbleBlockEntity>> BUBBLE_ENTITY=
            ModBlocks.BLOCK_ENTITIES.register("void_bubble",()->BlockEntityType.Builder.of(VoidBubbleBlockEntity::new,BUBBLE.get()).build(null));
    public static void initialize(){}
    private ModBubbles(){}
}
