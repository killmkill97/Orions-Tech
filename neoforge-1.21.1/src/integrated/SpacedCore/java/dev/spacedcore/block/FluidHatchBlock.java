package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
import dev.spacedcore.block.entity.FluidHatchBlockEntity;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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

public final class FluidHatchBlock extends BaseEntityBlock {
    private final NFVoltageTier tier;
    private final PartRole role;
    private final MapCodec<FluidHatchBlock> codec;

    public FluidHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, PartRole role) {
        super(properties);
        this.tier = tier;
        this.role = role;
        this.codec = simpleCodec(newProperties -> new FluidHatchBlock(newProperties, tier, role));
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(MachinePartStateProperties.MACHINE_SKIN, MachinePartSkin.NONE));
    }

    public NFVoltageTier tier() {
        return this.tier;
    }

    public PartRole role() {
        return this.role;
    }

    public long capacityMb() {
        return capacityMb(this.tier);
    }

    public static long capacityMb(NFVoltageTier tier) {
        return 32_000L;
    }

    @Override
    protected MapCodec<? extends FluidHatchBlock> codec() {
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
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit
    ) {
        return stack.is(NFContent.SPACE_SUIT_CHEST_PLATE.get())
                ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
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
