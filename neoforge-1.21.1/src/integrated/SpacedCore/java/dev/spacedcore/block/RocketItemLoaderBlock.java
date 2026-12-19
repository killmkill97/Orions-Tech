package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import java.util.List;
import dev.spacedcore.block.BlockEntityDropUtil;
import dev.spacedcore.block.entity.RocketItemLoaderBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

public final class RocketItemLoaderBlock extends RocketLoaderBlock {
    private static final MapCodec<RocketItemLoaderBlock> CODEC = simpleCodec(RocketItemLoaderBlock::new);

    public RocketItemLoaderBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends RocketItemLoaderBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RocketItemLoaderBlockEntity(pos, state);
    }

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
                        dev.spacedcore.registry.NFContent.ROCKET_ITEM_LOADER_BLOCK_ENTITY.get(),
                        RocketItemLoaderBlockEntity::serverTick
                );
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        return blockEntity instanceof RocketItemLoaderBlockEntity loader
                ? BlockEntityDropUtil.selfWithBlockEntityData(state, params, loader)
                : super.getDrops(state, params);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                BlockState next = toggleMode(state);
                level.setBlock(pos, next, Block.UPDATE_ALL);
                player.displayClientMessage(
                        Component.translatable(
                                "message.spaced_core.rocket.loader_mode",
                                Component.translatable(isLoading(next)
                                        ? "message.spaced_core.rocket.loader_mode.load"
                                        : "message.spaced_core.rocket.loader_mode.unload")
                        ),
                        true
                );
            }
        } else if (!level.isClientSide && level.getBlockEntity(pos) instanceof RocketItemLoaderBlockEntity loader) {
            player.openMenu(loader);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
