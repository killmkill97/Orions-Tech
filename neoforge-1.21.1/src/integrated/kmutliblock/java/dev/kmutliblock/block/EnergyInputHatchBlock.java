package dev.kmutliblock.block;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

public class EnergyInputHatchBlock extends BaseEntityBlock {
    private final NFVoltageTier tier;
    private final int inputAmps;
    private final MapCodec<EnergyInputHatchBlock> codec;

    public EnergyInputHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier) {
        this(properties, tier, 2);
    }

    public EnergyInputHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, int inputAmps) {
        super(properties);
        this.inputAmps = inputAmps;
        this.tier = tier;
        this.registerDefaultState(this.stateDefinition.any().setValue(MachinePartStateProperties.FACING, Direction.NORTH));
        this.codec = simpleCodec(newProperties -> new EnergyInputHatchBlock(newProperties, tier, inputAmps));
    }

    public int inputAmps() { return inputAmps; }

    public NFVoltageTier tier() {
        return this.tier;
    }

    @Override
    protected MapCodec<? extends EnergyInputHatchBlock> codec() {
        return this.codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(MachinePartStateProperties.FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(MachinePartStateProperties.FACING,
                this instanceof dev.oriontech.neoforge.laser.LaserPorts.Optical ? dev.oriontech.neoforge.laser.LaserPorts.placementFacing(context) : context.getNearestLookingDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(MachinePartStateProperties.FACING, rotation.rotate(state.getValue(MachinePartStateProperties.FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(MachinePartStateProperties.FACING)));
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
