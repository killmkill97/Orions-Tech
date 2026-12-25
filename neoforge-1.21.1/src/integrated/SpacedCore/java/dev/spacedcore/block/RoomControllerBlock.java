package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.entity.RoomControllerBlockEntity;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Controller block shared by clean rooms and future environmental room types. */
public final class RoomControllerBlock extends BaseEntityBlock implements dev.kmutliblock.block.MultiblockController {
    @Override
    public ResourceLocation machineId() {
        return this.roomTypeId;
    }

    private final ResourceLocation roomTypeId;
    private final MapCodec<RoomControllerBlock> codec;

    public RoomControllerBlock(BlockBehaviour.Properties properties, ResourceLocation roomTypeId) {
        super(properties);
        this.roomTypeId = roomTypeId;
        this.codec = simpleCodec(newProperties -> new RoomControllerBlock(newProperties, roomTypeId));
    }

    public ResourceLocation roomTypeId() {
        return this.roomTypeId;
    }

    @Override
    protected MapCodec<? extends RoomControllerBlock> codec() {
        return this.codec;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RoomControllerBlockEntity(pos, state);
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
                : createTickerHelper(
                        blockEntityType,
                        NFContent.ROOM_CONTROLLER_BLOCK_ENTITY.get(),
                        RoomControllerBlockEntity::serverTick
                );
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof RoomControllerBlockEntity controller) {
            controller.validateNow(serverLevel);
            player.displayClientMessage(controller.statusMessage(), false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof RoomControllerBlockEntity controller) {
            controller.unregisterRoom();
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
