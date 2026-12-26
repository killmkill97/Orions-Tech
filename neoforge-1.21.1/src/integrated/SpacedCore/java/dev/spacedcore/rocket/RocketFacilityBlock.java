package dev.spacedcore.rocket;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.BlockEntityDropUtil;
import dev.spacedcore.block.FluidSideMode;
import dev.spacedcore.block.RocketLoaderBlock;
import dev.spacedcore.item.WrenchUtil;
import dev.spacedcore.network.SpaceNetwork;
import dev.spacedcore.registry.NFContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.minecraft.server.level.ServerPlayer;

public class RocketFacilityBlock extends RocketLoaderBlock {
    private static final MapCodec<RocketFacilityBlock> CODEC = simpleCodec(RocketFacilityBlock::new);

    final dev.oriontech.neoforge.machine.PowerTier powerTier;
    final int powerAmps;

    public RocketFacilityBlock(Properties properties) { this(properties, null, 0); }
    public RocketFacilityBlock(Properties properties, dev.oriontech.neoforge.machine.PowerTier tier, int amps) {
        super(properties);
        powerTier = tier;
        powerAmps = amps;
    }

    @Override
    protected MapCodec<? extends RocketFacilityBlock> codec() { return CODEC; }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this) && state.is(NFContent.ROCKET_ASSEMBLER.get())
                && level instanceof net.minecraft.server.level.ServerLevel server) {
            OrbitalStations.removeDock(server, pos);
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return RocketFacilityBlockEntity.create(pos, state); }
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, NFContent.ROCKET_FACILITY_BLOCK_ENTITY.get(), RocketFacilityBlockEntity::serverTick);
    }
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RocketFacilityBlockEntity facility) {
            facility.refreshScan();
            player.openMenu(facility);
            if (player instanceof ServerPlayer serverPlayer
                    && player.containerMenu instanceof RocketFacilityMenu menu) {
                SpaceNetwork.sendRocketStationName(serverPlayer, menu.containerId, facility.stationName());
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown() && WrenchUtil.isWrench(stack)
                && level.getBlockEntity(pos) instanceof RocketFacilityBlockEntity facility
                && facility.loader() && powerTier == null) {
            Direction side = hit.getDirection();
            if (!level.isClientSide) {
                FluidSideMode next = facility.toggleFluidOutput(side);
                player.displayClientMessage(Component.translatable(
                        "message.spaced_core.fluid_tank.side_mode",
                        Component.translatable("direction.minecraft." + side.getName()),
                        Component.translatable("creative_fluid_tank_side.spaced_core." + next.getSerializedName())
                ), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if ((state.is(NFContent.ROCKET_FUEL_LOADER.get()) || state.is(NFContent.ROCKET_OXIDIZER_LOADER.get())
                || state.is(NFContent.ROCKET_FLUID_LOADER.get()))
                && FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        return blockEntity instanceof RocketFacilityBlockEntity facility
                ? BlockEntityDropUtil.selfWithBlockEntityData(state, params, facility) : super.getDrops(state, params);
    }
}
