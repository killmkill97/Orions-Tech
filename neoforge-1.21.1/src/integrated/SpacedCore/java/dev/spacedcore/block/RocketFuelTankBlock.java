package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.entity.RocketFuelTankBlockEntity;
import dev.spacedcore.registry.NFContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Decorative fuel tank whose cap geometry follows the rocket stack around it. */
public final class RocketFuelTankBlock extends BaseEntityBlock {
    public static final EnumProperty<Segment> SEGMENT = EnumProperty.create("segment", Segment.class);
    public static final BooleanProperty CAMO = BooleanProperty.create("camo");
    private static final TagKey<Item> WRENCHES = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath("orionstech", "wrenches")
    );
    private static final MapCodec<RocketFuelTankBlock> CODEC = simpleCodec(RocketFuelTankBlock::new);

    public RocketFuelTankBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(SEGMENT, Segment.NONE)
                .setValue(CAMO, false));
    }

    @Override
    protected MapCodec<? extends RocketFuelTankBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SEGMENT, CAMO);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RocketFuelTankBlockEntity(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return stateFor(this.defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction direction,
            BlockState neighborState,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos
    ) {
        if (direction == Direction.UP || direction == Direction.DOWN) {
            return stateFor(state, level, pos);
        }
        return state;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!state.is(oldState.getBlock())) {
            updateSegment(level, pos);
            updateSegment(level, pos.above());
            updateSegment(level, pos.below());
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit
    ) {
        if (player.isShiftKeyDown() && stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() != this
                && !stack.is(WRENCHES)) {
            BlockState camoState = blockItem.getBlock().defaultBlockState();
            if (level.getBlockEntity(pos) instanceof RocketFuelTankBlockEntity tank) {
                if (!level.isClientSide) {
                    if (tank.setCamoState(camoState)) {
                        if (!player.getAbilities().instabuild) stack.shrink(1);
                        player.displayClientMessage(Component.translatable(
                                "message.spaced_core.rocket_fuel_tank.camo_applied",
                                camoState.getBlock().getName()), true);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /**
     * Sneaking with a block item normally bypasses the target block's
     * {@code useItemOn} method so that the held block can be placed.  Handle
     * camo at the interaction event phase as well, before that placement path
     * runs.
     */
    public static void handleRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.isSpectator() || !player.isShiftKeyDown()
                || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof RocketFuelTankBlock)) {
            return;
        }

        ItemStack stack = player.getItemInHand(event.getHand());
        if (!(stack.getItem() instanceof BlockItem blockItem)
                || blockItem.getBlock() instanceof RocketFuelTankBlock
                || stack.is(WRENCHES)) {
            return;
        }

        if (!event.getLevel().isClientSide
                && event.getLevel().getBlockEntity(event.getPos()) instanceof RocketFuelTankBlockEntity tank
                && tank.setCamoState(blockItem.getBlock().defaultBlockState())) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.displayClientMessage(Component.translatable(
                    "message.spaced_core.rocket_fuel_tank.camo_applied",
                    blockItem.getBlock().getName()), true);
        }

        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit
    ) {
        if (player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof RocketFuelTankBlockEntity tank
                && tank.hasCamo()) {
            if (!level.isClientSide) {
                tank.clearCamoState();
                player.displayClientMessage(Component.translatable(
                        "message.spaced_core.rocket_fuel_tank.camo_removed"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block block,
            BlockPos fromPos,
            boolean isMoving
    ) {
        updateSegment(level, pos);
    }

    private static void updateSegment(LevelAccessor level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!NFContent.isRocketTank(state)) {
            return;
        }
        BlockState updated = stateFor(state, level, pos);
        if (updated != state) {
            level.setBlock(pos, updated, Block.UPDATE_ALL);
        }
    }

    private static boolean joins(BlockState state, BlockState other) {
        var oxidizer = NFContent.ROCKET_OXIDIZER_TANK.get();
        return NFContent.isRocketTank(other) && state.is(oxidizer) == other.is(oxidizer);
    }

    private static BlockState stateFor(BlockState state, LevelReader level, BlockPos pos) {
        if (!NFContent.isRocketTank(state)) {
            return state;
        }

        boolean tankAbove = joins(state, level.getBlockState(pos.above()));
        boolean tankBelow = joins(state, level.getBlockState(pos.below()));
        boolean engineBelow = NFContent.isRocketEngine(level.getBlockState(pos.below()));
        Segment segment;
        if (tankAbove && (tankBelow || engineBelow)) {
            segment = Segment.ALL;
        } else if (tankAbove) {
            segment = Segment.BOTTOM;
        } else if (engineBelow || tankBelow) {
            segment = Segment.TOP;
        } else {
            segment = Segment.NONE;
        }
        return state.setValue(SEGMENT, segment);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        return blockEntity instanceof RocketFuelTankBlockEntity tank
                ? BlockEntityDropUtil.selfWithBlockEntityData(state, params, tank)
                : super.getDrops(state, params);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    public static BlockState appearance(BlockGetter level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof RocketFuelTankBlock && state.getValue(CAMO)
                && level.getBlockEntity(pos) instanceof RocketFuelTankBlockEntity tank) {
            return tank.displayedState();
        }
        return state;
    }

    @Override
    public BlockState getAppearance(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side,
            BlockState queryState, BlockPos queryPos) {
        return appearance(level, pos, state);
    }

    @Override
    public boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state, BlockState neighbor, Direction side) {
        return state.getValue(CAMO) && neighbor.skipRendering(appearance(level, pos, state), side.getOpposite());
    }

    public enum Segment implements StringRepresentable {
        NONE("none"),
        TOP("top"),
        BOTTOM("bottom"),
        ALL("all");

        private final String serializedName;

        Segment(String serializedName) {
            this.serializedName = serializedName;
        }

        @Override
        public String getSerializedName() {
            return this.serializedName;
        }
    }
}
