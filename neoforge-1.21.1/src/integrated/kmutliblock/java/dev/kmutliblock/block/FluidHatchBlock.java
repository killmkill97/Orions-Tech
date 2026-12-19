package dev.kmutliblock.block;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

public final class FluidHatchBlock extends BaseEntityBlock {
    private final NFVoltageTier tier;
    private final PartRole role;
    private final long capacity;
    private final MapCodec<FluidHatchBlock> codec;

    public FluidHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, PartRole role) {
        this(properties, tier, role, capacityMb(tier));
    }

    public FluidHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, PartRole role, long capacity) {
        super(properties);
        this.capacity = capacity;
        this.tier = tier;
        this.role = role;
        this.registerDefaultState(this.stateDefinition.any().setValue(MachinePartStateProperties.FACING, Direction.NORTH));
        this.codec = simpleCodec(newProperties -> new FluidHatchBlock(newProperties, tier, role, capacity));
    }

    public NFVoltageTier tier() {
        return this.tier;
    }

    public PartRole role() {
        return this.role;
    }

    public long capacityMb() {
        return this.capacity;
    }

    public static long capacityMb(NFVoltageTier tier) {
        long capacity = 8_000L;
        for (int index = 0; index < tier.ordinal(); index++) {
            capacity = capacity > Long.MAX_VALUE / 4L ? Long.MAX_VALUE : capacity * 4L;
        }
        return capacity;
    }

    @Override
    protected MapCodec<? extends FluidHatchBlock> codec() {
        return this.codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(MachinePartStateProperties.FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(MachinePartStateProperties.FACING,
                context.getNearestLookingDirection().getOpposite());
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
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        dev.oriontech.neoforge.hatch.HatchAutomation.tick(level, pos);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidHatchBlockEntity(pos, state);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (blockEntity instanceof FluidHatchBlockEntity fluidHatch) {
            return BlockEntityDropUtil.selfWithBlockEntityData(state, params, fluidHatch);
        }
        return super.getDrops(state, params);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (!level.isClientSide()
                && level.getBlockEntity(pos) instanceof FluidHatchBlockEntity fluidHatch) {
            player.openMenu(fluidHatch);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
