package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.entity.GuidanceComputerBlockEntity;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.registry.NFContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

public final class GuidanceComputerBlock extends BaseEntityBlock {
    private static final MapCodec<GuidanceComputerBlock> CODEC = simpleCodec(GuidanceComputerBlock::new);

    public GuidanceComputerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends GuidanceComputerBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GuidanceComputerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> blockEntityType
    ) {
        return null;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hit
    ) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof GuidanceComputerBlockEntity computer) {
            ItemStack linker = computer.removeItemNoUpdate(0);
            if (!linker.isEmpty()) {
                computer.setChanged();
                if (!player.addItem(linker)) player.drop(linker, false);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            net.minecraft.world.InteractionHand hand,
            BlockHitResult hit
    ) {
        if (!(stack.getItem() instanceof RocketLinkerItem)
                || !(level.getBlockEntity(pos) instanceof GuidanceComputerBlockEntity computer)
                || !computer.getItem(0).isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            computer.setItem(0, stack.copyWithCount(1));
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        return blockEntity instanceof GuidanceComputerBlockEntity computer
                ? BlockEntityDropUtil.selfWithBlockEntityData(state, params, computer)
                : super.getDrops(state, params);
    }
}
