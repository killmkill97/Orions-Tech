package dev.kmutliblock.block;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.kmutliblock.menu.EnergyInputHatchMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

/** GE-native output point fed by a formed power-producing multiblock. */
public class EnergyOutputHatchBlock extends BaseEntityBlock {
    private final NFVoltageTier tier;
    private final long outputAmps;
    private final MapCodec<EnergyOutputHatchBlock> codec;

    public EnergyOutputHatchBlock(BlockBehaviour.Properties properties, NFVoltageTier tier, long outputAmps) {
        super(properties);
        this.tier = tier;
        this.outputAmps = Math.max(1L, outputAmps);
        this.registerDefaultState(this.stateDefinition.any().setValue(MachinePartStateProperties.FACING, Direction.NORTH));
        this.codec = simpleCodec(newProperties -> new EnergyOutputHatchBlock(newProperties, tier, outputAmps));
    }

    public NFVoltageTier tier() {
        return this.tier;
    }

    public long outputAmps() {
        return this.outputAmps;
    }

    public long maximumOutputPower() {
        return this.tier.voltage() > Long.MAX_VALUE / this.outputAmps
                ? Long.MAX_VALUE
                : this.tier.voltage() * this.outputAmps;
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
        return new EnergyOutputHatchBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof EnergyOutputHatchBlockEntity hatch) || hatch.isLaserOutput())
            return InteractionResult.PASS;
        if (player instanceof ServerPlayer server)
            server.openMenu(new SimpleMenuProvider((id, inv, p) -> new EnergyInputHatchMenu(id, inv, hatch), getName()),
                    buf -> { buf.writeVarInt(tier.ordinal()); buf.writeBoolean(false); });
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (blockEntity instanceof EnergyOutputHatchBlockEntity hatch) {
            return BlockEntityDropUtil.selfWithBlockEntityData(state, params, hatch);
        }
        return super.getDrops(state, params);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
