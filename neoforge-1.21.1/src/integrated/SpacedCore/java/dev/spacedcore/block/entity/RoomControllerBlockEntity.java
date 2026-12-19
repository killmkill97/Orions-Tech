package dev.spacedcore.block.entity;

import dev.oriontech.neoforge.laser.StoredHatchPower;

import dev.spacedcore.block.RoomControllerBlock;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.room.RoomApi;
import dev.spacedcore.room.RoomBounds;
import dev.spacedcore.room.RoomDefinition;
import dev.spacedcore.room.RoomPowerProfile;
import dev.spacedcore.room.RoomRegistry;
import dev.spacedcore.room.RoomValidationResult;
import dev.spacedcore.voltage.NFVoltageTier;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Generic room controller runtime. Structure definitions supply shape validation and a power
 * profile; this class owns cached bounds, room condition, and GE-native long energy storage.
 */
public final class RoomControllerBlockEntity extends BlockEntity {
    private static final long MICRO_AMPS_PER_AMP = 1_000_000L;
    private static final String ROOM_LEVEL_TAG = "RoomLevel";
    private static final String LEGACY_CLEANLINESS_TAG = "Cleanliness";
    private static final String CLEANING_TICKS_TAG = "CleaningTicks";
    private static final int VALIDATION_INTERVAL_TICKS = 20;

    private int roomLevel;
    private int cleaningTicks;
    private int tickCounter;
    private boolean formed;
    private boolean environmentReady;
    @Nullable
    private RoomBounds bounds;
    private List<BlockPos> energyBridgePositions = List.of();
    private Component validationError = Component.translatable("room.spaced_core.error.not_formed");

    public RoomControllerBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.ROOM_CONTROLLER_BLOCK_ENTITY.get(), pos, state);
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            RoomControllerBlockEntity controller
    ) {
        if (level instanceof ServerLevel serverLevel) {
            controller.serverTick(serverLevel);
        }
    }

    private void serverTick(ServerLevel level) {
        if (this.tickCounter++ % VALIDATION_INTERVAL_TICKS == 0) {
            this.validateNow(level);
        }

        RoomDefinition definition = this.definition();
        if (!this.formed || this.bounds == null || definition == null) {
            this.environmentReady = false;
            this.decayRoomLevel(definition);
            return;
        }

        RoomPowerProfile profile = definition.powerProfile();
        if (definition.environment().managesCondition()) {
            if (!this.consumeEnergy(profile.maintenanceEnergyPerTick())) {
                this.environmentReady = false;
                this.decayRoomLevel(definition);
            } else {
                this.environmentReady = definition.environment().tick(this, level);
            }
            return;
        }

        if (this.roomLevel >= profile.maximumLevel()) {
            if (!this.consumeEnergy(profile.maintenanceEnergyPerTick())) {
                this.environmentReady = false;
                this.decayRoomLevel(definition);
            } else {
                this.environmentReady = definition.environment().tick(this, level);
            }
            return;
        }

        if (!this.consumeEnergy(profile.cleaningEnergyPerTick())) {
            this.environmentReady = false;
            this.cleaningTicks = 0;
            this.decayRoomLevel(definition);
            return;
        }

        this.cleaningTicks++;
        if (this.cleaningTicks >= profile.cleaningCycleTicks()) {
            this.cleaningTicks = 0;
            this.roomLevel = Math.min(
                    profile.maximumLevel(),
                    this.roomLevel + profile.cleaningGain(this.bounds)
            );
            this.setChanged();
        }
        this.environmentReady = definition.environment().tick(this, level);
    }

    public void validateNow(ServerLevel level) {
        RoomDefinition definition = this.definition();
        if (definition == null) {
            this.clearBridgeSupplies(level);
            this.setInvalid(Component.translatable("room.spaced_core.error.unknown_type"));
            RoomApi.remove(level, this.worldPosition);
            return;
        }
        RoomValidationResult result = definition.validator().validate(level, this.worldPosition);
        if (!result.formed() || result.bounds() == null) {
            this.clearBridgeSupplies(level);
            this.setInvalid(result.error());
            RoomApi.remove(level, this.worldPosition);
            return;
        }
        boolean changed = !this.formed || !result.bounds().equals(this.bounds);
        this.formed = true;
        this.bounds = result.bounds();
        this.roomLevel = Math.max(0, Math.min(definition.powerProfile().maximumLevel(), this.roomLevel));
        this.validationError = Component.empty();
        this.refreshEnergyBridges(level, result.bounds());
        RoomApi.update(level, this.worldPosition, definition.id(), result.bounds());
        if (changed) {
            definition.environment().reset(this);
            definition.environment().initialize(this);
            this.environmentReady = false;
            this.setChanged();
        }
    }

    private void setInvalid(Component error) {
        boolean changed = this.formed || this.bounds != null;
        this.formed = false;
        this.bounds = null;
        this.environmentReady = false;
        this.cleaningTicks = 0;
        this.validationError = error;
        if (changed) {
            this.setChanged();
        }
    }

    private void decayRoomLevel(@Nullable RoomDefinition definition) {
        if (this.roomLevel <= 0) {
            return;
        }
        int decay = definition == null
                ? 20
                : definition.powerProfile().unpoweredDecayPerTick();
        this.roomLevel = Math.max(0, this.roomLevel - decay);
        this.setChanged();
    }

    private boolean consumeEnergy(long amount) {
        if (amount <= 0L) {
            return true;
        }
        if (!(this.level instanceof ServerLevel serverLevel) || this.storedEnergy() < amount) {
            return false;
        }
        long remaining = amount;
        for (BlockPos pos : this.energyBridgePositions) {
            if (!(serverLevel.getBlockEntity(pos) instanceof StoredHatchPower hatch)
                    || !hatch.canSupplyRoom()) {
                continue;
            }
            long consumed = Math.min(remaining, hatch.storedEnergy());
            if (consumed > 0L && hatch.consumeForRoom(consumed, false)) {
                remaining -= consumed;
            }
            if (remaining <= 0L) {
                return true;
            }
        }
        return false;
    }

    private void refreshEnergyBridges(ServerLevel level, RoomBounds roomBounds) {
        this.clearBridgeSupplies(level);
        List<BlockPos> found = new ArrayList<>();
        for (int y = roomBounds.min().getY(); y <= roomBounds.max().getY(); y++) {
            for (int x = roomBounds.min().getX(); x <= roomBounds.max().getX(); x++) {
                for (int z = roomBounds.min().getZ(); z <= roomBounds.max().getZ(); z++) {
                    boolean shell = x == roomBounds.min().getX() || x == roomBounds.max().getX()
                            || y == roomBounds.min().getY() || y == roomBounds.max().getY()
                            || z == roomBounds.min().getZ() || z == roomBounds.max().getZ();
                    if (!shell) {
                        continue;
                    }
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level.getBlockEntity(pos) instanceof StoredHatchPower hatch
                            && hatch.canSupplyRoom()) {
                        hatch.setRoomSupply(true);
                        found.add(pos.immutable());
                    }
                }
            }
        }
        this.energyBridgePositions = List.copyOf(found);
    }

    private void clearBridgeSupplies(ServerLevel level) {
        for (BlockPos pos : this.energyBridgePositions) {
            // Removal also runs during chunk unload. Only clear bridges that are still resident.
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null && chunk.getBlockEntities().get(pos) instanceof StoredHatchPower hatch) {
                hatch.setRoomSupply(false);
            }
        }
        this.energyBridgePositions = List.of();
    }

    @Nullable
    private RoomDefinition definition() {
        return RoomRegistry.get(this.roomTypeId()).orElse(null);
    }

    private ResourceLocation roomTypeId() {
        return this.getBlockState().getBlock() instanceof RoomControllerBlock block
                ? block.roomTypeId()
                : ResourceLocation.fromNamespaceAndPath("orionstech", "unknown_room");
    }

    public boolean isOperational() {
        RoomDefinition definition = this.definition();
        return this.formed && this.bounds != null
                && definition != null
                && (definition.environment().managesCondition()
                        || this.roomLevel >= definition.powerProfile().maximumLevel())
                && this.environmentReady;
    }

    public boolean isFormed() {
        return this.formed;
    }

    public int roomLevel() {
        return this.roomLevel;
    }

    /** Legacy accessor retained for cleanroom integrations. */
    @Deprecated
    public int cleanliness() {
        return this.roomLevel;
    }

    public int maximumRoomLevel() {
        RoomDefinition definition = this.definition();
        return definition == null ? RoomPowerProfile.DEFAULT_MAX_LEVEL : definition.powerProfile().maximumLevel();
    }

    public void setRoomLevel(int level) {
        int clamped = Math.max(0, Math.min(this.maximumRoomLevel(), level));
        if (this.roomLevel != clamped) {
            this.roomLevel = clamped;
            this.setChanged();
        }
    }

    public void addRoomLevel(int amount) {
        if (amount == 0) {
            return;
        }
        this.setRoomLevel(this.roomLevel + amount);
    }

    @Nullable
    public RoomBounds bounds() {
        return this.bounds;
    }

    public long storedEnergy() {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return 0L;
        }
        long total = 0L;
        for (BlockPos pos : this.energyBridgePositions) {
            if (serverLevel.getBlockEntity(pos) instanceof StoredHatchPower hatch
                    && hatch.canSupplyRoom()) {
                long stored = hatch.storedEnergy();
                total = total > Long.MAX_VALUE - stored ? Long.MAX_VALUE : total + stored;
            }
        }
        return total;
    }

    public Component statusMessage() {
        if (!this.formed || this.bounds == null) {
            return Component.translatable("room.spaced_core.status.invalid", this.validationError);
        }
        RoomDefinition definition = this.definition();
        if (definition != null && definition.environment().managesCondition()) {
            return Component.translatable(
                    "room.spaced_core.status.space_base",
                    this.bounds.width(),
                    this.bounds.height(),
                    this.bounds.depth(),
                    this.roomLevel,
                    definition.powerProfile().maximumLevel(),
                    this.storedEnergy(),
                    this.energyCapacity()
            );
        }
        return Component.translatable(
                "room.spaced_core.status.formed",
                this.bounds.width(),
                this.bounds.height(),
                this.bounds.depth(),
                this.roomLevel / 100.0D,
                this.storedEnergy(),
                this.energyCapacity()
        );
    }

    public void unregisterRoom() {
        if (this.level instanceof ServerLevel serverLevel) {
            RoomDefinition definition = this.definition();
            if (definition != null) {
                definition.environment().reset(this);
            }
            this.clearBridgeSupplies(serverLevel);
            RoomApi.remove(serverLevel, this.worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        this.unregisterRoom();
        super.setRemoved();
    }

    public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return 0L;
    }

    public long receiveInternalPower(Direction side, long amount, long voltage, boolean simulate) {
        return 0L;
    }

    public long extractInternalPower(Direction side, long amount, boolean simulate) {
        return 0L;
    }

    public boolean canReceiveInternalPower(Direction side) {
        return false;
    }

    public boolean canExtractInternalPower(Direction side) {
        return false;
    }

    public long maximumInputMicroAmps(Direction side, long voltage) {
        return MICRO_AMPS_PER_AMP;
    }

    public void failFromInputOvercurrent(Direction side, long voltage, long incomingMicroAmps) {
        // Environmental controllers reject excess current without becoming an explosion source.
    }

    public long maximumInputVoltage(Direction side) {
        return NFVoltageTier.LV.voltage();
    }

    public void failFromInputOvervoltage(Direction side, long voltage) {
        // Environmental controllers reject excess voltage without becoming an explosion source.
    }

    private long energyCapacity() {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return 0L;
        }
        long total = 0L;
        for (BlockPos pos : this.energyBridgePositions) {
            if (serverLevel.getBlockEntity(pos) instanceof StoredHatchPower hatch
                    && hatch.canSupplyRoom()) {
                long capacity = hatch.capacity();
                total = total > Long.MAX_VALUE - capacity ? Long.MAX_VALUE : total + capacity;
            }
        }
        return total;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int storedLevel = tag.contains(ROOM_LEVEL_TAG)
                ? tag.getInt(ROOM_LEVEL_TAG)
                : tag.getInt(LEGACY_CLEANLINESS_TAG);
        this.roomLevel = Math.max(0, Math.min(RoomPowerProfile.DEFAULT_MAX_LEVEL, storedLevel));
        this.cleaningTicks = Math.max(0, tag.getInt(CLEANING_TICKS_TAG));
        this.formed = false;
        this.environmentReady = false;
        this.bounds = null;
        this.energyBridgePositions = List.of();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(ROOM_LEVEL_TAG, this.roomLevel);
        tag.putInt(CLEANING_TICKS_TAG, this.cleaningTicks);
    }
}
