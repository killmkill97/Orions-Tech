package dev.oriontech.neoforge.substation.block;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.substation.block.entity.SubstationCoolantPortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Substation chemical coolant port.
 */
public final class SubstationChemicalCoolantPortBlock extends BaseEntityBlock {
    public static final MapCodec<SubstationChemicalCoolantPortBlock> CODEC =
            simpleCodec(SubstationChemicalCoolantPortBlock::new);

    public SubstationChemicalCoolantPortBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends SubstationChemicalCoolantPortBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SubstationCoolantPortBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
