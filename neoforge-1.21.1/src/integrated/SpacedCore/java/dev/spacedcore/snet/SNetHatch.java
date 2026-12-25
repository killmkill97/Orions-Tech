package dev.spacedcore.snet;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.spacedcore.block.entity.ObservatoryBlockEntity;
import dev.spacedcore.multiblock.MultiblockPart;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.voltage.NFVoltageTier;
import java.lang.ref.WeakReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

public final class SNetHatch extends DirectionalBlock implements EntityBlock {
    public SNetHatch(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<SNetHatch> codec() { return simpleCodec(SNetHatch::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Entity(pos, state); }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart {
        // Rebuilt by structure validation. Never keep a neighboring controller chunk alive.
        private WeakReference<ObservatoryBlockEntity> owner = new WeakReference<>(null);

        public Entity(BlockPos pos, BlockState state) {
            super(NFContent.SNET_HATCH_ENTITY.get(), pos, state);
        }
        @Override public PartRole role() { return PartRole.SNET; }
        @Override public NFVoltageTier tier() { return NFVoltageTier.LV; }
        @Override public BlockPos partPos() { return worldPosition; }

        ObservatoryBlockEntity controller() {
            var current = owner.get();
            return current == null || current.isRemoved() ? null : current;
        }

        public void bind(ObservatoryBlockEntity controller, boolean formed) {
            if (formed) {
                if (owner.get() == controller) return;
                owner = new WeakReference<>(controller);
            } else {
                if (owner.get() != controller) return;
                owner.clear();
            }
            SNet.changed(level, worldPosition);
        }

        @Override public void onLoad() {
            super.onLoad();
            SNet.changed(level, worldPosition);
        }

        @Override public void setRemoved() {
            owner.clear();
            SNet.changed(level, worldPosition);
            super.setRemoved();
        }
    }
}
