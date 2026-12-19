package dev.kmutliblock.block;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.ParallelHatchBlockEntity;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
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

/**
 * A tiered multiblock part that caps the number of recipes processed at once.
 */
public final class ParallelHatchBlock extends BaseEntityBlock {
    private final NFVoltageTier tier;
    private final int maxCores;
    private final MapCodec<ParallelHatchBlock> codec;

    public ParallelHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier) {
        super(properties);
        if (tier.ordinal() < NFVoltageTier.IV.ordinal()) {
            throw new IllegalArgumentException("Parallel hatches require IV or higher: " + tier);
        }
        this.tier = tier;
        this.maxCores = maxCoresForTier(tier);
        this.registerDefaultState(this.stateDefinition.any().setValue(MachinePartStateProperties.FACING, Direction.NORTH));
        this.codec = simpleCodec(newProperties -> new ParallelHatchBlock(newProperties, tier));
    }

    public NFVoltageTier tier() {
        return this.tier;
    }

    public int maxCores() {
        return this.maxCores;
    }

    public static int maxCoresForTier(NFVoltageTier tier) {
        int levels = tier.ordinal() - NFVoltageTier.IV.ordinal();
        if (levels < 0) {
            return 0;
        }
        return 1 << (2 * (levels + 1));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ParallelHatchBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        tooltipComponents.add(Component.translatable(
                "tooltip.kmutliblock.parallel_hatch.max_cores",
                this.maxCores
        ).withStyle(ChatFormatting.GRAY));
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
                && level.getBlockEntity(pos) instanceof ParallelHatchBlockEntity hatch) {
            player.openMenu(hatch);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (blockEntity instanceof ParallelHatchBlockEntity hatch) {
            return BlockEntityDropUtil.selfWithBlockEntityData(state, params, hatch);
        }
        return super.getDrops(state, params);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
