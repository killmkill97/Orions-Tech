package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.entity.FluidPipeBlockEntity;
import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

/** Storage-free fluid pipe. The block state only describes visible/usable connections. */
public final class FluidPipeBlock extends BaseEntityBlock {
    public static final BooleanProperty DOWN = BooleanProperty.create("down");
    public static final BooleanProperty UP = BooleanProperty.create("up");
    public static final BooleanProperty NORTH = BooleanProperty.create("north");
    public static final BooleanProperty SOUTH = BooleanProperty.create("south");
    public static final BooleanProperty WEST = BooleanProperty.create("west");
    public static final BooleanProperty EAST = BooleanProperty.create("east");
    private static final VoxelShape CENTER = Block.box(5.0D, 5.0D, 5.0D, 11.0D, 11.0D, 11.0D);
    private static final VoxelShape DOWN_SHAPE = Block.box(5.0D, 0.0D, 5.0D, 11.0D, 5.0D, 11.0D);
    private static final VoxelShape UP_SHAPE = Block.box(5.0D, 11.0D, 5.0D, 11.0D, 16.0D, 11.0D);
    private static final VoxelShape NORTH_SHAPE = Block.box(5.0D, 5.0D, 0.0D, 11.0D, 11.0D, 5.0D);
    private static final VoxelShape SOUTH_SHAPE = Block.box(5.0D, 5.0D, 11.0D, 11.0D, 11.0D, 16.0D);
    private static final VoxelShape WEST_SHAPE = Block.box(0.0D, 5.0D, 5.0D, 5.0D, 11.0D, 11.0D);
    private static final VoxelShape EAST_SHAPE = Block.box(11.0D, 5.0D, 5.0D, 16.0D, 11.0D, 11.0D);
    public static final int CONNECTION_GRID_SIZE = 6;
    public static final int CONNECTION_CENTER_START = 1;
    public static final int CONNECTION_CENTER_END = 5;
    public static final long STEEL_TRANSFER_MB_PER_TICK = 1_000L;
    public static final long TITANIUM_TRANSFER_MB_PER_TICK = 2_000L;
    private static final TagKey<Item> WRENCHES = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("orionstech", "wrenches")
    );
    private final NFMaterial material;
    private final long transferRateMbPerTick;
    private final MapCodec<FluidPipeBlock> codec;

    public FluidPipeBlock(BlockBehaviour.Properties properties, NFMaterial material, long transferRateMbPerTick) {
        super(properties);
        this.material = material;
        this.transferRateMbPerTick = transferRateMbPerTick;
        this.codec = simpleCodec(newProperties -> new FluidPipeBlock(newProperties, material, transferRateMbPerTick));
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(DOWN, false)
                .setValue(UP, false)
                .setValue(NORTH, false)
                .setValue(SOUTH, false)
                .setValue(WEST, false)
                .setValue(EAST, false));
    }

    @Override
    protected MapCodec<? extends FluidPipeBlock> codec() {
        return this.codec;
    }

    public long transferRateMbPerTick() {
        return this.transferRateMbPerTick;
    }

    public int tintColor() {
        return this.material.color();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DOWN, UP, NORTH, SOUTH, WEST, EAST);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> blockEntityType
    ) {
        return level.isClientSide
                ? null
                : createTickerHelper(blockEntityType, NFContent.FLUID_PIPE_BLOCK_ENTITY.get(), FluidPipeBlockEntity::serverTick);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!state.is(oldState.getBlock())) {
            updateConnectionState(level, pos);
            for (Direction direction : Direction.values()) {
                updateConnectionState(level, pos.relative(direction));
            }
        }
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
        updateConnectionState(level, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        if (!stack.is(WRENCHES)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        Direction target = directionForHit(pos, hitResult.getLocation(), hitResult.getDirection(), player.getDirection());
        if (!level.isClientSide) {
            PipeConnectionMode mode = toggleActualConnection(level, state, pos, target);
            player.displayClientMessage(
                    Component.translatable(
                            "message.spaced_core.fluid_pipe.connection_mode",
                            Component.translatable("direction.minecraft." + target.getName()),
                            Component.translatable("pipe_connection_mode.spaced_core." + mode.id())
                    ),
                    true
            );
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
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
        if (level instanceof Level realLevel) {
            return state.setValue(property(direction), canConnect(realLevel, pos, direction));
        }
        return state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (isWrenchSelectionContext(context)) {
            return Shapes.block();
        }
        VoxelShape shape = CENTER;
        if (state.getValue(DOWN)) {
            shape = Shapes.joinUnoptimized(shape, DOWN_SHAPE, BooleanOp.OR);
        }
        if (state.getValue(UP)) {
            shape = Shapes.joinUnoptimized(shape, UP_SHAPE, BooleanOp.OR);
        }
        if (state.getValue(NORTH)) {
            shape = Shapes.joinUnoptimized(shape, NORTH_SHAPE, BooleanOp.OR);
        }
        if (state.getValue(SOUTH)) {
            shape = Shapes.joinUnoptimized(shape, SOUTH_SHAPE, BooleanOp.OR);
        }
        if (state.getValue(WEST)) {
            shape = Shapes.joinUnoptimized(shape, WEST_SHAPE, BooleanOp.OR);
        }
        if (state.getValue(EAST)) {
            shape = Shapes.joinUnoptimized(shape, EAST_SHAPE, BooleanOp.OR);
        }
        return shape.optimize();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    public static BooleanProperty property(Direction direction) {
        return switch (direction) {
            case DOWN -> DOWN;
            case UP -> UP;
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
        };
    }

    public static void updateConnectionState(Level level, BlockPos pos) {
        if (level.isClientSide || !(level.getBlockState(pos).getBlock() instanceof FluidPipeBlock)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        BlockState updated = state;
        for (Direction direction : Direction.values()) {
            updated = updated.setValue(property(direction), canConnect(level, pos, direction));
        }
        if (updated != state) {
            level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
        }
    }

    public static PipeConnectionMode toggleActualConnection(Level level, BlockState state, BlockPos pos, Direction direction) {
        boolean currentlyConnected = state.hasProperty(property(direction)) && state.getValue(property(direction));
        PipeConnectionMode next = currentlyConnected
                ? PipeConnectionMode.DISCONNECTED
                : hasConnectionTarget(level, pos, direction)
                        ? PipeConnectionMode.CONNECTED
                        : PipeConnectionMode.EXTENDED;
        setConnectionMode(level, pos, direction, next);

        BlockPos neighborPos = pos.relative(direction);
        if (level.getBlockState(neighborPos).getBlock() instanceof FluidPipeBlock
                && next != PipeConnectionMode.EXTENDED) {
            setConnectionMode(level, neighborPos, direction.getOpposite(), next);
        }

        updateConnectionState(level, pos);
        updateConnectionState(level, neighborPos);
        return next;
    }

    private static boolean hasConnectionTarget(Level level, BlockPos pos, Direction direction) {
        BlockPos neighborPos = pos.relative(direction);
        if (level.getBlockState(neighborPos).getBlock() instanceof FluidPipeBlock) {
            return true;
        }
        return level.getCapability(Capabilities.FluidHandler.BLOCK, neighborPos, direction.getOpposite()) != null;
    }

    private static void setConnectionMode(Level level, BlockPos pos, Direction direction, PipeConnectionMode mode) {
        if (level.getBlockEntity(pos) instanceof FluidPipeBlockEntity pipe) {
            pipe.setConnectionMode(direction, mode);
        }
    }

    public static boolean canConnect(LevelReader level, BlockPos pos, Direction direction) {
        PipeConnectionMode mode = connectionMode(level, pos, direction);
        if (mode == PipeConnectionMode.DISCONNECTED) {
            return false;
        }
        if (mode == PipeConnectionMode.EXTENDED) {
            return true;
        }

        BlockPos neighborPos = pos.relative(direction);
        BlockState neighborState = level.getBlockState(neighborPos);
        if (neighborState.getBlock() instanceof FluidPipeBlock) {
            return connectionMode(level, neighborPos, direction.getOpposite()) != PipeConnectionMode.DISCONNECTED;
        }
        if (level instanceof Level realLevel) {
            return realLevel.getCapability(Capabilities.FluidHandler.BLOCK, neighborPos, direction.getOpposite()) != null;
        }
        return false;
    }

    public static PipeConnectionMode connectionMode(LevelReader level, BlockPos pos, Direction direction) {
        if (level instanceof Level realLevel
                && realLevel.getBlockEntity(pos) instanceof FluidPipeBlockEntity pipe) {
            return pipe.connectionMode(direction);
        }
        return PipeConnectionMode.CONNECTED;
    }

    public static boolean isConnectionEnabledForWrenchUi(LevelReader level, BlockPos pos, Direction direction) {
        return level.getBlockState(pos).getBlock() instanceof FluidPipeBlock
                && level.getBlockState(pos).hasProperty(property(direction))
                && level.getBlockState(pos).getValue(property(direction));
    }

    public static Direction directionForHit(
            BlockPos pos,
            Vec3 hitLocation,
            Direction clickedFace,
            @Nullable Direction playerFacing
    ) {
        FaceAxes axes = axes(clickedFace, playerFacing);
        Vec3 relative = hitLocation.subtract(Vec3.atCenterOf(pos));
        double x = 0.5D + dot(relative, axes.right());
        double y = 0.5D + dot(relative, axes.up());
        int column = clampCell((int)Math.floor(x * CONNECTION_GRID_SIZE));
        int row = clampCell((int)Math.floor((1.0D - y) * CONNECTION_GRID_SIZE));
        boolean left = column < CONNECTION_CENTER_START;
        boolean right = column >= CONNECTION_CENTER_END;
        boolean top = row < CONNECTION_CENTER_START;
        boolean bottom = row >= CONNECTION_CENTER_END;

        if ((left || right) && (top || bottom)) {
            return axes.back();
        }
        if (!left && !right && !top && !bottom) {
            return axes.front();
        }
        if (top) {
            return axes.up();
        }
        if (bottom) {
            return axes.down();
        }
        return left ? axes.left() : axes.right();
    }

    public static FaceAxes axes(Direction clickedFace, @Nullable Direction playerFacing) {
        if (clickedFace.getAxis().isHorizontal()) {
            return new FaceAxes(
                    clickedFace,
                    clickedFace.getOpposite(),
                    Direction.UP,
                    Direction.DOWN,
                    clickedFace.getClockWise(),
                    clickedFace.getCounterClockWise()
            );
        }

        Direction up = playerFacing != null && playerFacing.getAxis().isHorizontal()
                ? playerFacing
                : Direction.NORTH;
        Direction right = up.getClockWise();
        return new FaceAxes(
                clickedFace,
                clickedFace.getOpposite(),
                up,
                up.getOpposite(),
                right.getOpposite(),
                right
        );
    }

    public static Vec3 point(BlockPos pos, FaceAxes axes, double x, double y, double normalOffset) {
        Vec3 center = Vec3.atCenterOf(pos);
        return center
                .add(vector(axes.front(), normalOffset))
                .add(vector(axes.right(), x - 0.5D))
                .add(vector(axes.up(), y - 0.5D));
    }

    private static int clampCell(int value) {
        return Math.max(0, Math.min(CONNECTION_GRID_SIZE - 1, value));
    }

    private static double dot(Vec3 vector, Direction direction) {
        return vector.x * direction.getStepX()
                + vector.y * direction.getStepY()
                + vector.z * direction.getStepZ();
    }

    private static Vec3 vector(Direction direction, double scale) {
        return new Vec3(
                direction.getStepX() * scale,
                direction.getStepY() * scale,
                direction.getStepZ() * scale
        );
    }

    private static boolean isWrenchSelectionContext(CollisionContext context) {
        if (context instanceof EntityCollisionContext entityContext) {
            Entity entity = entityContext.getEntity();
            return entity instanceof Player player
                    && (player.getMainHandItem().is(WRENCHES) || player.getOffhandItem().is(WRENCHES));
        }
        return false;
    }

    public record FaceAxes(
            Direction front,
            Direction back,
            Direction up,
            Direction down,
            Direction left,
            Direction right
    ) {
    }
}
