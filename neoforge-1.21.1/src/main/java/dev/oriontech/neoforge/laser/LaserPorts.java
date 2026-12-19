package dev.oriontech.neoforge.laser;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.EnergyInputHatchBlock;
import dev.kmutliblock.block.EnergyOutputHatchBlock;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class LaserPorts {
    public static final Set<NFVoltageTier> TIERS = Set.of(NFVoltageTier.HV, NFVoltageTier.EV, NFVoltageTier.IV, NFVoltageTier.LUV);
    private LaserPorts() {}
    public interface Optical {}

    public static Direction placementFacing(BlockPlaceContext context) {
        return context.getPlayer() == null ? context.getClickedFace() : context.getNearestLookingDirection().getOpposite();
    }

    public static class Input extends EnergyInputHatchBlock implements Optical {
        public Input(Properties properties, NFVoltageTier tier, int amps) { super(properties, tier, amps); }
        @Override protected MapCodec<? extends EnergyInputHatchBlock> codec() {
            return simpleCodec(p -> new Input(p, tier(), inputAmps()));
        }
    }

    public static final class Collector extends Input {
        public Collector(Properties properties, NFVoltageTier tier, int amps) { super(properties, tier, amps); }
        @Override protected MapCodec<? extends EnergyInputHatchBlock> codec() {
            return simpleCodec(p -> new Collector(p, tier(), inputAmps()));
        }
    }

    public static final class Output extends EnergyOutputHatchBlock implements Optical {
        public Output(Properties properties, NFVoltageTier tier, long amps) { super(properties, tier, amps); }
        @Override protected MapCodec<Output> codec() {
            return simpleCodec(p -> new Output(p, tier(), outputAmps()));
        }
    }

    public static final class Distributor extends BaseEntityBlock {
        private static final MapCodec<Distributor> CODEC = simpleCodec(Distributor::new);
        public Distributor(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        }
        @Override protected MapCodec<Distributor> codec() { return CODEC; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.FACING);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(BlockStateProperties.FACING, placementFacing(context));
        }
        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(BlockStateProperties.FACING, rotation.rotate(state.getValue(BlockStateProperties.FACING)));
        }
        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.FACING)));
        }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SplitterEntity(pos, state); }
    }

    public static final class SplitterEntity extends BlockEntity implements BeamDisplay.Owner {
        private final BeamDisplay beams = new BeamDisplay();
        public SplitterEntity(BlockPos pos, BlockState state) { super(ApiContent.LASER_DISTRIBUTOR_ENTITY.get(), pos, state); }
        @Override public BeamDisplay beams() { return beams; }
        @Override public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
            return beams.write(super.getUpdateTag(registries));
        }
        @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }
        @Override public void handleUpdateTag(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            beams.read(tag);
        }
        @Override public void onDataPacket(net.minecraft.network.Connection connection,
                net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, net.minecraft.core.HolderLookup.Provider registries) {
            beams.read(packet.getTag());
        }
    }
}
