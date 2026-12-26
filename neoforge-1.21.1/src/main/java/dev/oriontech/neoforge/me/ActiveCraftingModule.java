package dev.oriontech.neoforge.me;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Passive casing replacement. Selection and execution stay with the controller. */
public final class ActiveCraftingModule extends DirectionalBlock implements EntityBlock {
    public ActiveCraftingModule(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<ActiveCraftingModule> codec() { return simpleCodec(ActiveCraftingModule::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Entity(pos, state); }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart {
        public Entity(BlockPos pos, BlockState state) { super(MeHatches.ACTIVE_MODULE_ENTITY.get(), pos, state); }
        @Override public PartRole role() { return PartRole.ACTIVE_CRAFTING; }
        @Override public NFVoltageTier tier() { return NFVoltageTier.EV; }
        @Override public BlockPos partPos() { return worldPosition; }
    }
}
