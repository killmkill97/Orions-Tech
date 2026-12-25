package dev.oriontech.neoforge.databank;

import dev.oriontech.neoforge.registry.ModDataBank;
import dev.oriontech.neoforge.optical.OpticalNetworks;
import dev.oriontech.neoforge.api.rdu.*;
import net.minecraft.nbt.CompoundTag;
import java.util.Optional;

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

public final class DataAccessHatch extends DirectionalBlock implements EntityBlock {
    public final boolean output;

    public PartRole role() { return output ? PartRole.DATA_ACCESS_OUTPUT : PartRole.DATA_ACCESS_INPUT; }
    public DataAccessHatch(boolean output) {
        super(Properties.of().strength(3.5F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops());
        this.output = output;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }
    @Override protected MapCodec<DataAccessHatch> codec() { return simpleCodec(properties -> new DataAccessHatch(output)); }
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

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart, MenuProvider, RduStorage {
        DataBank bank;
        RduStack selected;
        boolean maintain;
        long target = DataBank.LIMIT;

        public Entity(BlockPos pos, BlockState state) { super(ModDataBank.PORT.get(), pos, state); }
        public boolean output() { return getBlockState().is(ModDataBank.OUTPUT.get()); }
        @Override public PartRole role() { return ((DataAccessHatch)getBlockState().getBlock()).role(); }
        @Override public NFVoltageTier tier() { return NFVoltageTier.EV; }
        @Override public BlockPos partPos() { return worldPosition; }
        @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
        @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) { return new DataBankMenu(id, this, player); }
        @Override public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server) OpticalNetworks.changed(server, worldPosition);
        }
        @Override public void setRemoved() {
            bank = null;
            super.setRemoved();
            if (level instanceof ServerLevel server) OpticalNetworks.changed(server, worldPosition);
        }
        void wake() {
            if (level instanceof ServerLevel server && !isRemoved()) OpticalNetworks.wake(server, worldPosition);
        }
        public BlockPos node() { return bank == null ? worldPosition : bank.position(); }
        public long allowance(RduStorage destination) {
            if (!maintain) return Long.MAX_VALUE;
            return Math.max(0L, target - destination.contents().map(RduStack::amount).orElse(0L));
        }
        public void refund(RduStack data) {
            if (bank != null && output()) bank.insert(data, false);
        }
        private boolean online() { return !isRemoved() && bank != null && bank.online(); }
        @Override public long capacity() { return online() ? DataBank.LIMIT : 0; }
        @Override public Optional<RduStack> contents() {
            if (!online() || !output() || selected == null) return Optional.empty();
            return Optional.of(selected.withAmount(bank.count(selected)));
        }
        @Override public long insert(RduStack offered, boolean simulate) {
            return !online() || output() ? 0 : bank.insert(offered, simulate);
        }
        @Override public long extract(RduStack requested, boolean simulate) {
            return !online() || !output() || selected == null || !selected.matches(requested)
                    ? 0 : bank.extract(requested, simulate);
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.loadAdditional(tag, provider);
            selected = DataBank.read(tag.getCompound("DataSource"));
            maintain = tag.getBoolean("Maintain");
            target = tag.contains("TargetRdu") ? Math.max(0, tag.getLong("TargetRdu")) : DataBank.LIMIT;
        }
        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
            super.saveAdditional(tag, provider);
            if (selected != null) tag.put("DataSource", DataBank.write(selected));
            tag.putBoolean("Maintain", maintain);
            tag.putLong("TargetRdu", target);
        }
    }
}
