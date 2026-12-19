package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.wormhole.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;

public final class ModWormholes {
    public static final DeferredBlock<WormholeBlock> BLOCK=ModBlocks.BLOCKS.register("wormhole",()->new WormholeBlock(BlockBehaviour.Properties.of().strength(2,1200).noOcclusion().noLootTable().isRedstoneConductor((s,l,p)->false)));
    public static final DeferredItem<WormholeItem> ITEM=ModItems.ITEMS.register("wormhole",()->new WormholeItem(new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<WormholeBlockEntity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("wormhole",()->BlockEntityType.Builder.of(WormholeBlockEntity::new,BLOCK.get()).build(null));
    public static void initialize(){}
    private ModWormholes(){}
}
