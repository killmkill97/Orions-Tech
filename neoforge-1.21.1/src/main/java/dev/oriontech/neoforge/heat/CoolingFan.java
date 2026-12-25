package dev.oriontech.neoforge.heat;

import dev.gridengineering.energy.*;
import dev.oriontech.neoforge.machine.MachineDestruction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

public final class CoolingFan extends BaseEntityBlock {
    private final PowerTier tier;
    static int lanes(PowerTier tier) { return 1 << (tier.ordinal() * 2); }
    static final int BASE_REMOVAL = 100;
    static final double BASE_COEFFICIENT = 2.5;

    public CoolingFan(PowerTier tier) {
        super(Properties.of().strength(3.5F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops());
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(BlockStateProperties.LIT, false));
    }

    public PowerTier tier() { return tier; }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new CoolingFan(tier));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.LIT);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Entity fan) player.openMenu(fan);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Entity extends BlockEntity implements MenuProvider, InternalPowerEndpoint,
            VoltageAwarePowerSink, VoltageLimitedPowerSink {
        final PowerTier tier;
        final int parallel;
        long energy, removed;
        private long lastInput = Long.MIN_VALUE, used;
        HeatNetworks.Node contact;
        int status;

        public Entity(BlockPos pos, BlockState state) {
            super(Heat.FAN.get(), pos, state);
            tier = ((CoolingFan)state.getBlock()).tier;
            parallel = lanes(tier);
        }
        @Override public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server) HeatNetworks.fanLoaded(server,this);
        }
        @Override public void setBlockState(BlockState state) {
            boolean rotated = state.getValue(BlockStateProperties.HORIZONTAL_FACING) != getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            super.setBlockState(state);
            if (rotated && level instanceof ServerLevel server) HeatNetworks.changed(server,worldPosition);
        }
        @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
        @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new HeatMenu(id,this); }
        private Direction front() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
        @Override public boolean canReceiveInternalPower(Direction side) { return !isRemoved() && side != front(); }
        @Override public boolean canExtractInternalPower(Direction side) { return false; }
        @Override public long extractInternalPower(Direction side, long amount, boolean simulate) { return 0; }
        @Override public long maximumInputVoltage(Direction side) { return tier.voltage(); }
        @Override public void failFromInputOvervoltage(Direction side, long voltage) {
            if (canReceiveInternalPower(side) && voltage > tier.voltage()) MachineDestruction.destroy(this);
        }
        @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
            return receiveInternalPower(side,amount,tier.voltage(),simulate);
        }
        @Override public long receiveInternalPower(Direction side, long amount, long voltage, boolean simulate) {
            if (!(level instanceof ServerLevel server) || !canReceiveInternalPower(side) || amount <= 0
                    || voltage <= 0 || voltage > tier.voltage()) return 0;
            long now = server.getGameTime();
            long spent = now == lastInput ? used : 0;
            long accepted = Math.min(Math.min(amount,tier.capacity()-energy), (tier.voltage()*2-spent)*voltage/tier.voltage());
            if (!simulate && accepted > 0) {
                lastInput = now;
                used = spent + Math.ceilDiv(accepted*tier.voltage(),voltage);
                energy += accepted;
                setChanged();
                dev.oriontech.neoforge.machine.MachineHazards.received(this,accepted,voltage);
            }
            return accepted;
        }

        void cool(ServerLevel server) {
            removed = 0;
            var target = contact == null ? null : contact.active();
            var air = worldPosition.relative(front());
            if (target == null) status = 0;
            else if (!server.hasChunkAt(air) || !server.getBlockState(air).isAir()) status = 1;
            else if (target.heat() == 0) status = 2;
            else if (energy < tier.voltage()) status = 3;
            else {
                removed = target.cool(BASE_REMOVAL * parallel, BASE_COEFFICIENT * parallel, ThermalBody.AMBIENT, 1);
                status = removed > 0 ? 4 : 2;
                if (removed > 0) {
                    energy -= tier.voltage();
                    setChanged();
                }
            }
            var state=getBlockState();
            if (state.getValue(BlockStateProperties.LIT) != (removed > 0))
                server.setBlock(worldPosition,state.setValue(BlockStateProperties.LIT,removed > 0),Block.UPDATE_CLIENTS);
        }
        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putLong("Energy",energy);
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            energy = Math.clamp(tag.getLong("Energy"),0L,tier.capacity());
        }
    }
}
