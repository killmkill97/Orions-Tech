package dev.oriontech.neoforge.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** Laser safety glass and precision laser construction blocks. */
public final class ModLaserPrecisionBlocks {
    public static final DeferredBlock<LaserSafetyGlassBlock> LASER_SAFETY_GLASS = ModBlocks.BLOCKS.register(
            "laser_safety_glass", () -> new LaserSafetyGlassBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS)
                    .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(1.5F, 6.0F).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> LASER_SAFETY_GLASS_ITEM = item("laser_safety_glass", LASER_SAFETY_GLASS);

    public static final DeferredBlock<PrecisionLaserEmitterBlock> PRECISION_LASER_EMITTER = ModBlocks.BLOCKS.register(
            "precision_laser_emitter", () -> new PrecisionLaserEmitterBlock(metalProperties()));
    public static final DeferredItem<BlockItem> PRECISION_LASER_EMITTER_ITEM = item("precision_laser_emitter", PRECISION_LASER_EMITTER);

    public static final DeferredBlock<Block> PRECISION_PEDESTAL = ModBlocks.BLOCKS.register(
            "precision_pedestal", () -> new Block(metalProperties()));
    public static final DeferredItem<BlockItem> PRECISION_PEDESTAL_ITEM = item("precision_pedestal", PRECISION_PEDESTAL);

    private static BlockBehaviour.Properties metalProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F)
                .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion();
    }

    private static DeferredItem<BlockItem> item(String id, DeferredBlock<? extends Block> block) {
        return ModItems.ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    public static void initialize() {}

    private ModLaserPrecisionBlocks() {}

    public static final class LaserSafetyGlassBlock extends Block {
        private LaserSafetyGlassBlock(Properties properties) {
            super(properties);
        }

        @Override
        public boolean skipRendering(BlockState state, BlockState adjacent, Direction side) {
            return adjacent.is(this) || super.skipRendering(state, adjacent, side);
        }
    }

    public static final class PrecisionLaserEmitterBlock extends Block {
        public static final DirectionProperty FACING = BlockStateProperties.FACING;

        private PrecisionLaserEmitterBlock(Properties properties) {
            super(properties);
            // Structure previews use the block's default state. Manual placement still follows the player.
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.DOWN));
        }

        @Override
        protected MapCodec<? extends Block> codec() {
            return BlockBehaviour.simpleCodec(PrecisionLaserEmitterBlock::new);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
    }
}
