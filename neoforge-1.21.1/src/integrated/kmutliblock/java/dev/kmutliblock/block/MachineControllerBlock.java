package dev.kmutliblock.block;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.registry.ApiContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionResultHolder;
import org.jetbrains.annotations.Nullable;

public class MachineControllerBlock extends BaseEntityBlock implements MultiblockController {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE = BlockStateProperties.LIT;
    private final net.minecraft.resources.ResourceLocation machineId;
    private final java.util.function.Supplier<BlockEntityType<ApiMachineControllerBlockEntity>> controllerType;
    private final MapCodec<MachineControllerBlock> codec;

    public MachineControllerBlock(BlockBehaviour.Properties properties, net.minecraft.resources.ResourceLocation machineId,
            java.util.function.Supplier<BlockEntityType<ApiMachineControllerBlockEntity>> controllerType) {
        super(properties);
        this.machineId = machineId;
        this.controllerType = controllerType;
        this.codec = simpleCodec(newProperties -> new MachineControllerBlock(newProperties, machineId, controllerType));
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(ACTIVE, false));
    }

    public MachineControllerBlock(BlockBehaviour.Properties properties, net.minecraft.resources.ResourceLocation machineId) {
        this(properties, machineId, ApiContent.MACHINE_CONTROLLER_BLOCK_ENTITY::get);
    }

    public MachineControllerBlock(BlockBehaviour.Properties properties) {
        this(properties, null);
    }

    @Nullable
    public net.minecraft.resources.ResourceLocation machineId() {
        return this.machineId;
    }

    @Override
    protected MapCodec<? extends MachineControllerBlock> codec() {
        return this.codec;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(ACTIVE, false);
        return state;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ApiMachineControllerBlockEntity(this.controllerType.get(), pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> blockEntityType
    ) {
        return level.isClientSide()
                ? null
                : createTickerHelper(
                blockEntityType,
                this.controllerType.get(),
                ApiMachineControllerBlockEntity::serverTick
        );
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity controller) {
            if (controller.drone != null && level instanceof ServerLevel server) controller.drone.destroy(server);
            controller.clearConnectedParts(level);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        openControllerMenu(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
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
        // Shift-right-clicking with a block should follow vanilla block placement behavior.
        if (stack.getItem() instanceof BlockItem) {
            if (player.isSecondaryUseActive()) {
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            openControllerMenu(level, pos, player);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!player.getCooldowns().isOnCooldown(stack.getItem())) {
            // Give items with a block interaction (for example, a tool or bucket) their usual action first.
            InteractionResult itemOnBlock = stack.getItem().useOn(new UseOnContext(level, player, hand, stack, hitResult));
            if (itemOnBlock.consumesAction()) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (itemOnBlock == InteractionResult.FAIL) {
                return ItemInteractionResult.FAIL;
            }

            // Also honor held-item actions such as eating or drinking before opening the controller.
            InteractionResultHolder<ItemStack> itemUse = stack.use(level, player, hand);
            if (itemUse.getResult().consumesAction()) {
                if (itemUse.getObject() != stack) {
                    player.setItemInHand(hand, itemUse.getObject());
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (itemUse.getResult() == InteractionResult.FAIL) {
                return ItemInteractionResult.FAIL;
            }
        }

        openControllerMenu(level, pos, player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    protected void openControllerMenu(Level level, BlockPos pos, Player player) {
        if (level instanceof ServerLevel serverLevel
                && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity controller) {
            controller.refreshStructure(serverLevel);
            if (controller.drone != null) dev.oriontech.neoforge.drone.DroneMenu.open(serverPlayer, controller);
            else serverPlayer.openMenu(controller);
        }
    }
}
