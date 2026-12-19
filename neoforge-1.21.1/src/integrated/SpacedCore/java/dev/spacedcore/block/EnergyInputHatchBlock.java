package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
import dev.spacedcore.block.entity.EnergyInputHatchBlockEntity;
import dev.spacedcore.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

public final class EnergyInputHatchBlock extends BaseEntityBlock {
    private final NFVoltageTier tier;
    private final MapCodec<EnergyInputHatchBlock> codec;

    public EnergyInputHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier) {
        super(properties);
        this.tier = tier;
        this.codec = simpleCodec(newProperties -> new EnergyInputHatchBlock(newProperties, tier));
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(MachinePartStateProperties.MACHINE_SKIN, MachinePartSkin.NONE));
    }

    public NFVoltageTier tier() {
        return this.tier;
    }

    @Override
    protected MapCodec<? extends EnergyInputHatchBlock> codec() {
        return this.codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(MachinePartStateProperties.MACHINE_SKIN, FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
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
        return new EnergyInputHatchBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (level instanceof ServerLevel
                && level.getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity hatch) {
            player.openMenu(hatch);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (blockEntity instanceof EnergyInputHatchBlockEntity energyHatch) {
            return BlockEntityDropUtil.selfWithBlockEntityData(state, params, energyHatch);
        }
        return super.getDrops(state, params);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
