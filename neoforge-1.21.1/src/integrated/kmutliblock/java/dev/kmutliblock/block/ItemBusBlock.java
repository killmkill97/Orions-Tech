package dev.kmutliblock.block;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.Level;

public final class ItemBusBlock extends BaseEntityBlock {
    private final NFVoltageTier tier;
    private final PartRole role;
    private final int fixedGridSideLength;
    private final long fixedSlotCount;
    private final int bulkCapacity;
    private final MapCodec<ItemBusBlock> codec;

    public ItemBusBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, PartRole role) {
        this(properties, tier, role, -1, -1L);
    }

    public ItemBusBlock(
            BlockBehaviour.Properties properties,
            NFVoltageTier tier,
            PartRole role,
            int fixedGridSideLength,
            long fixedSlotCount
    ) {
        this(properties, tier, role, fixedGridSideLength, fixedSlotCount, 0);
    }

    public ItemBusBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, PartRole role, int bulkCapacity) {
        this(properties, tier, role, -1, -1L, bulkCapacity);
    }

    private ItemBusBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, PartRole role,
                         int fixedGridSideLength, long fixedSlotCount, int bulkCapacity) {
        super(properties);
        this.tier = tier;
        this.role = role;
        this.fixedGridSideLength = fixedGridSideLength;
        this.fixedSlotCount = fixedSlotCount;
        this.bulkCapacity = bulkCapacity;
        this.registerDefaultState(this.stateDefinition.any().setValue(MachinePartStateProperties.FACING, Direction.NORTH));
        this.codec = simpleCodec(newProperties -> new ItemBusBlock(
                newProperties,
                tier,
                role,
                fixedGridSideLength,
                fixedSlotCount,
                bulkCapacity
        ));
    }

    public int bulkCapacity() {
        return this.bulkCapacity;
    }

    public NFVoltageTier tier() {
        return this.tier;
    }

    public PartRole role() {
        return this.role;
    }

    public int gridSideLength() {
        if (this.fixedGridSideLength > 0) {
            return this.fixedGridSideLength;
        }
        return this.tier.ordinal() + 2;
    }

    public long virtualSlotCount() {
        if (this.fixedSlotCount > 0L) {
            return this.fixedSlotCount;
        }
        long side = this.gridSideLength();
        return side * side;
    }

    @Override
    protected MapCodec<? extends ItemBusBlock> codec() {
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
        return new ItemBusBlockEntity(pos, state);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (blockEntity instanceof ItemBusBlockEntity itemBus) {
            return BlockEntityDropUtil.selfWithBlockEntityData(state, params, itemBus);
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
                && level.getBlockEntity(pos) instanceof ItemBusBlockEntity itemBus) {
            player.openMenu(itemBus);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
