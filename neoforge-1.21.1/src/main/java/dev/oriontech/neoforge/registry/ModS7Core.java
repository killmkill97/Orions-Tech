package dev.oriontech.neoforge.registry;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class ModS7Core {
    private static final String ID = "matryoshka_void_bubble_s7_intelligence_core";
    public static final DeferredBlock<CoreBlock> BLOCK = ModBlocks.BLOCKS.register(ID, CoreBlock::new);
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(ID, () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoreEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register(ID, () -> BlockEntityType.Builder.of(CoreEntity::new, BLOCK.get()).build(null));

    public static final class CoreBlock extends Block implements EntityBlock {
        CoreBlock() {
            super(Properties.of().strength(3F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion());
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new CoreEntity(pos, state);
        }
    }

    public static final class CoreEntity extends BlockEntity {
        private static final Set<CoreEntity> CLIENT = Collections.newSetFromMap(new WeakHashMap<>());
        private static final Set<CoreEntity> VIEW = Collections.unmodifiableSet(CLIENT);

        CoreEntity(BlockPos pos, BlockState state) { super(ENTITY.get(), pos, state); }
        public static Set<CoreEntity> clientInstances() { return VIEW; }
        @Override public void onLoad() {
            super.onLoad();
            if (level != null && level.isClientSide) CLIENT.add(this);
        }
        @Override public void setRemoved() {
            if (level != null && level.isClientSide) CLIENT.remove(this);
            super.setRemoved();
        }
    }

    public static void initialize() {}
    private ModS7Core() {}
}
