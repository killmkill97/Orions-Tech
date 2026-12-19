package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.entity.EnergyInputHatchBlockEntity;
import dev.spacedcore.block.entity.FluidHatchBlockEntity;
import dev.spacedcore.block.entity.ItemBusBlockEntity;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * A directional shell bridge. Its front is the output face; every other face is input-only.
 * The same block implementation hosts item, fluid, and tiered GE-power bridge variants.
 */
public final class RoomBridgeBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    private final Kind kind;
    private final NFVoltageTier tier;
    private final MapCodec<RoomBridgeBlock> codec;

    public RoomBridgeBlock(BlockBehaviour.Properties properties, Kind kind, NFVoltageTier tier) {
        super(properties);
        this.kind = kind;
        this.tier = tier;
        this.codec = simpleCodec(newProperties -> new RoomBridgeBlock(newProperties, kind, tier));
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public Kind kind() {
        return this.kind;
    }

    public NFVoltageTier tier() {
        return this.tier;
    }

    public static Direction front(BlockState state) {
        return state.hasProperty(FACING) ? state.getValue(FACING) : Direction.NORTH;
    }

    @Override
    protected MapCodec<? extends RoomBridgeBlock> codec() {
        return this.codec;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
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
        return switch (this.kind) {
            case ITEM -> new ItemBusBlockEntity(pos, state);
            case FLUID -> new FluidHatchBlockEntity(pos, state);
            case ENERGY -> new EnergyInputHatchBlockEntity(pos, state);
        };
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> blockEntityType
    ) {
        if (level.isClientSide) {
            return null;
        }
        return switch (this.kind) {
            case ITEM -> createTickerHelper(
                    blockEntityType,
                    NFContent.ITEM_BUS_BLOCK_ENTITY.get(),
                    ItemBusBlockEntity::serverTickBridge
            );
            case FLUID -> createTickerHelper(
                    blockEntityType,
                    NFContent.FLUID_HATCH_BLOCK_ENTITY.get(),
                    FluidHatchBlockEntity::serverTickBridge
            );
            case ENERGY -> createTickerHelper(
                    blockEntityType,
                    NFContent.ENERGY_INPUT_HATCH_BLOCK_ENTITY.get(),
                    EnergyInputHatchBlockEntity::serverTickBridge
            );
        };
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                Direction[] directions = Direction.values();
                Direction current = state.getValue(FACING);
                Direction next = directions[(current.ordinal() + 1) % directions.length];
                level.setBlock(pos, state.setValue(FACING, next), Block.UPDATE_ALL);
                player.displayClientMessage(
                        Component.translatable("message.spaced_core.bridge.facing", next.getName()),
                        true
                );
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (level instanceof ServerLevel
                && level.getBlockEntity(pos) instanceof MenuProvider provider) {
            player.openMenu(provider);
        } else if (level instanceof ServerLevel
                && level.getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity energy) {
            player.displayClientMessage(Component.translatable(
                    "message.spaced_core.bridge_energy_hatch.status",
                    energy.storedEnergy(),
                    energy.capacity()
            ), false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (blockEntity != null) {
            return BlockEntityDropUtil.selfWithBlockEntityData(state, params, blockEntity);
        }
        return super.getDrops(state, params);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    public enum Kind {
        ITEM,
        FLUID,
        ENERGY
    }
}
