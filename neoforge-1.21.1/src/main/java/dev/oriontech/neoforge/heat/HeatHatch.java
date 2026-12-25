package dev.oriontech.neoforge.heat;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.kmutliblock.multiblock.*;
import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;

public final class HeatHatch extends DirectionalBlock implements EntityBlock {
    public HeatHatch() {
        super(Properties.of().strength(3.5F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops());
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }
    @Override protected MapCodec<HeatHatch> codec() { return simpleCodec(properties -> new HeatHatch()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING,r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Entity(pos,state); }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Entity hatch) player.openMenu(hatch);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart, MenuProvider {
        public MachineHeat owner;
        long flow;
        HeatNetworks.Node contact;
        ThermalBody.Link link;
        void disconnect() { flow=0; contact=null; link=null; }
        public Entity(BlockPos pos, BlockState state) { super(Heat.PORT.get(),pos,state); }
        @Override public PartRole role() { return PartRole.HEAT; }
        @Override public NFVoltageTier tier() { return NFVoltageTier.EV; }
        @Override public BlockPos partPos() { return worldPosition; }
        @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
        @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new HeatMenu(id,this); }
        @Override public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server) HeatNetworks.changed(server,worldPosition);
        }
        @Override public void setBlockState(BlockState state) {
            boolean changed = getBlockState() != state;
            super.setBlockState(state);
            if (changed && level instanceof ServerLevel server) HeatNetworks.changed(server,worldPosition);
        }
    }
}
