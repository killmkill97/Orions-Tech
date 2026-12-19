package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.entity.RocketCargoBayBlockEntity;
import dev.spacedcore.registry.NFContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

public final class RocketCargoBayBlock extends BaseEntityBlock {
    private static final MapCodec<RocketCargoBayBlock> CODEC = simpleCodec(RocketCargoBayBlock::new);

    public RocketCargoBayBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends RocketCargoBayBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RocketCargoBayBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        return blockEntity instanceof RocketCargoBayBlockEntity cargoBay
                ? BlockEntityDropUtil.selfWithBlockEntityData(state, params, cargoBay)
                : super.getDrops(state, params);
    }
}
