package dev.spacedcore.rocket;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.block.entity.RocketCargoBayBlockEntity;
import dev.spacedcore.block.entity.GuidanceComputerBlockEntity;
import dev.spacedcore.block.entity.FluidTankBlockEntity;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.item.ObservationSatelliteItem;
import dev.spacedcore.network.SpaceNetwork;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import dev.spacedcore.space.AsteroidOrbit;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.ArtificialSatelliteData;
import dev.spacedcore.space.CelestialMass;
import dev.spacedcore.space.OxygenSystem;
import dev.spacedcore.space.PlanetaryTravelRoute;
import dev.spacedcore.space.SpaceBaseEnvironment;
import dev.spacedcore.space.SpaceSuitSystem;
import dev.spacedcore.space.SpaceSavedData;
import dev.spacedcore.space.SpaceTravelTrajectory;
import dev.spacedcore.space.generation.PlanetChunkGenerator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.math.BigInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class RocketEntity extends Entity implements MenuProvider, IMenuProviderExtension, HasCustomInventoryScreen {
    private static final double SURFACE_GUIDANCE_HORIZONTAL_TILT = 0.45D;
    private static final double SURFACE_GUIDANCE_VERTICAL_TILT = Math.sqrt(1.0D - SURFACE_GUIDANCE_HORIZONTAL_TILT * SURFACE_GUIDANCE_HORIZONTAL_TILT);
    private static final double GUIDED_LANDING_START_HEIGHT = 30.0D;
    private static final double GUIDED_LANDING_INITIAL_SPEED = 0.65D;
    private static final double GUIDED_LANDING_FINAL_SPEED = 0.025D;
    private static final float ROCKET_CRASH_EXPLOSION_POWER = 4.0F;
    private static final double UPRIGHT_EASING = 0.10D;
    /** Interplanetary transit uses an initial 5 s burn followed by inertial cruise. */
    private static final int SPACE_ENGINE_BURN_TICKS = 20 * 5;
    private static final int DEFAULT_SPACE_TRAVEL_DURATION_TICKS = SPACE_ENGINE_BURN_TICKS * 4;
    private static final int MIN_SPACE_TRAVEL_DURATION_TICKS = 20 * 10;
    private static final double INTERPLANETARY_SPEED_CAP = 0.8D * 2.5D;
    private static final double SPACE_TRAVEL_STAGING_Y = 480.0D;
    private static final double INTERPLANETARY_ENTRY_Y = 480.0D;
    private static final int PASSENGER_WORLD_TIMEOUT_TICKS = 20 * 30;
    private static final int SATELLITE_INSTALL_TICKS = 20 * 20;
    private static final double SATELLITE_ORBIT_Y = 480.0D;
    private static final int SATELLITE_STAGE_ASCENDING = 1;
    private static final int SATELLITE_STAGE_INSTALLING = 2;
    private static final EntityDataAccessor<CompoundTag> STRUCTURE = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.COMPOUND_TAG);
    // One burn unit pairs 0.5 mB of fuel with 0.25 mB of liquid oxygen.
    private static final EntityDataAccessor<Integer> OXIDIZER = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BURNING = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> GUIDED = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> ATTITUDE_YAW = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ATTITUDE_PITCH = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> SPACE_TRAVEL_TICKS = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SPACE_TRAVEL_DURATION = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> SPACE_TRAVEL_ROUTE = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Boolean> SATELLITE_HIDDEN = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.BOOLEAN);
    private static final TicketController FLIGHT_TICKETS = new TicketController(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_flight")
    );
    private List<RocketStructure.Part> parts = List.of();
    private List<BlockPos> seats = List.of();
    private List<BlockPos> engines = List.of();
    private final Map<BlockPos, NonNullList<ItemStack>> cargoBays = new LinkedHashMap<>();
    private List<BlockPos> cargoOrder = List.of();
    private final List<FluidTankGroup> fluidTankGroups = new ArrayList<>();
    private final Map<BlockPos, int[]> columns = new HashMap<>();
    private RocketSealedSpace.Result sealedSpace = new RocketSealedSpace.Result(Set.of());
    private int oxygenSaturation;
    private int oxygenTicksUntilDrain;
    private int oxygenSuitRefillTicks;
    private AABB localBounds = new AABB(0, 0, 0, 1, 1, 1);
    private RocketStructure.Pad pad;
    RocketStructure.Pad pad() { return pad; }
    public final RocketFreight freight = new RocketFreight(this);
    private ItemStack linker = ItemStack.EMPTY;
    private GlobalPos guidanceTarget;
    private double guidanceLiftY;
    private double guidanceLandingDistance;
    private int guidanceStage;
    private static final EntityDataAccessor<CompoundTag> ITINERARY = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> ORBIT_STAGE = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.INT);
    private OrbitalFlight itinerary;
    private boolean stationBuilt;
    private boolean preparedArrival;
    private boolean waitingForDock;
    private int retryApproach;
    private static final int HANDOFF_HEIGHT = 128;
    private static final int STATION_APPROACH = 8;
    private static final double APPROACH_DISTANCE = 128;
    private static final double BRAKING_DISTANCE = 48;
    private static final int STATION_HOVER_TICKS = 6;
    private static final int STATION_TURN_TICKS = 40;
    private int stationTurnTicks;

    private static final EntityDataAccessor<String> CRUISE_SPEED = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> CRUISE_PROGRESS = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> CRUISE_ETA_SECONDS = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.LONG);
    private int tanks, oxidizerTanks;
    private int creativeTanks;
    private boolean creativeEngine;
    private boolean ionPowered;
    private final IonDrive ion = new IonDrive();
    private double cruiseMetresPerTick = Double.POSITIVE_INFINITY;
    private double routeMetres;
    private double travelledMetres;
    private int lerpSteps;
    private Vec3 lerpTarget = Vec3.ZERO;
    private ChunkPos ticketChunk;
    private final List<UUID> pendingPassengerIds = new ArrayList<>();
    private final Set<UUID> clientReadyPassengerIds = new HashSet<>();
    private final Map<UUID, PassengerOrigin> pendingPassengerOrigins = new HashMap<>();
    private int pendingPassengerWorldWaitTicks;
    private boolean pendingPassengersMounted;
    private PassengerTransferPhase passengerTransferPhase = PassengerTransferPhase.NONE;
    private ResourceKey<Level> pendingPassengerDestination;
    private Vec3 pendingRocketTransferPosition = Vec3.ZERO;
    private float pendingRocketTransferYaw;
    private float pendingRocketTransferPitch;
    private AsteroidMission asteroidMission;
    private boolean automaticMission;
    private boolean dispatchPaused;
    private boolean minedCargoDirty;
    private String asteroidFailure;
    private String destinationFailure;
    private int miningDrills;
    private boolean satelliteDeploymentPending;
    private String satelliteDeploymentSystem = "";
    private String satelliteDeploymentPlanet = "";
    private double satelliteDeploymentRadiusEarths;
    private BigInteger satelliteDeploymentMassKilograms = BigInteger.ZERO;
    private boolean satelliteDeploymentRejected;
    private boolean crashedOnSurface;
    private boolean satelliteFlightMode;
    private boolean satelliteReturnFreefall;
    private int satelliteFlightStage;
    private int satelliteFlightTicks;
    private double launchY;
    private int ascentTicks;
    private long maximumFlightSecondsOxidizer = Long.MIN_VALUE;
    private long maximumFlightSecondsFuel = Long.MIN_VALUE;
    private int maximumFlightSecondsStructural = -1;
    private int maximumFlightSecondsLimit = -1;
    private int maximumFlightSecondsGravity;
    private int maximumFlightSecondsFraction;
    private ResourceKey<Level> gravityDimension;
    private int gravityScale;
    // The same fraction is owed in half-mB of fuel and quarter-mB of oxygen.
    private int burnFraction;
    private double maximumFlightSecondsCache;
    private java.util.Optional<PlanetaryTravelRoute> cachedRoute;

    private enum PassengerTransferPhase {
        NONE,
        WAITING_FOR_PASSENGER_WORLD,
        WAITING_FOR_ROCKET_TRACKING,
        WAITING_FOR_MOUNT_CONFIRMATION
    }

    private record PassengerOrigin(ResourceKey<Level> dimension, Vec3 position, float yaw, float pitch,
                                   boolean noGravity) {
    }

    public RocketEntity(EntityType<? extends RocketEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
        this.noCulling = true;
    }

    public boolean orbitalFlight() { return itinerary != null && (itinerary.orbital() || freight.active()); }
    public boolean passengerLocked() {
        return itinerary != null || (flying() && level().dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey()));
    }
    public UUID flightId() { return itinerary == null ? null : itinerary.id(); }
    public boolean departingOrbit() { return itinerary != null && OrbitDimensions.isOrbit(itinerary.home().dimension()); }
    public boolean arrivingInOrbit() { return itinerary != null && OrbitDimensions.isOrbit(itinerary.target().dimension()); }
    public int guidanceStage() { return level().isClientSide ? entityData.get(ORBIT_STAGE) : guidanceStage; }
    public Vec3 orbitDock(boolean arrival) {
        if (itinerary == null) return position();
        BlockPos dock = (arrival ? itinerary.target() : itinerary.home()).pos();
        return Vec3.atBottomCenterOf(dock.above());
    }
    boolean cargoLocked() { return orbitalFlight() || miningAsteroid(); }
    boolean transferPending() { return passengerTransferPhase != PassengerTransferPhase.NONE; }

    private void itinerary(OrbitalFlight next) {
        itinerary = next;
        entityData.set(ITINERARY, next == null ? new CompoundTag() : next.save());
    }

    @Override public boolean hasExactlyOnePlayerPassenger() {
        // Persist a travelling rocket in its chunk, never also in a passenger's RootVehicle.
        return itinerary == null && super.hasExactlyOnePlayerPassenger();
    }

    void pauseIfEmpty() {
        if (itinerary != null && ticketChunk != null && !isVehicle() && !transferPending()) {
            if (orbitalFlight()) OrbitScenes.finish(this);
            if (guidanceStage == 6 && level() instanceof ServerLevel server) {
                OrbitalFlights.get(server.getServer()).release(flightId());
            }
            releaseFlightChunk();
        }
    }

    void reboard(ServerPlayer player, boolean gravity) {
        if (orbitalFlight()) OrbitScenes.reboard(this, player);
        holdFlightChunk();
        pendingPassengerIds.add(player.getUUID());
        pendingPassengerOrigins.put(player.getUUID(), new PassengerOrigin(level().dimension(), position(),
                player.getYRot(), player.getXRot(), gravity));
        passengerTransferPhase = PassengerTransferPhase.WAITING_FOR_ROCKET_TRACKING;
        pendingPassengerWorldWaitTicks = 0;
        preparedArrival = false;
    }

    private void finishItinerary() {
        finishItinerary(false);
    }

    private void finishItinerary(boolean rescueCrew) {
        if (!(level() instanceof ServerLevel level)) return;
        if (itinerary == null && !(rescueCrew && isVehicle())) return;
        FreightTraffic.remove(level.getServer(), getUUID());
        if (orbitalFlight()) OrbitScenes.finish(this);
        if (itinerary != null && itinerary.building() && !stationBuilt) OrbitalStations.cancel(level.getServer(), flightId());
        var flights = OrbitalFlights.get(level.getServer());
        if (rescueCrew) flights.rescue(level.getServer(), this);
        else flights.finish(flightId(), this);
        itinerary(null);
        preparedArrival = waitingForDock = stationBuilt = false;
        retryApproach = 0;
    }

    private boolean startRejected(String path) {
        destinationFailure = "message.orionstech.rocket." + path;
        return false;
    }

    public static void registerTicketController(RegisterTicketControllersEvent event) {
        event.register(FLIGHT_TICKETS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STRUCTURE, new CompoundTag());
        builder.define(FUEL, 0);
        builder.define(OXIDIZER, 0);
        builder.define(ITINERARY, new CompoundTag());
        builder.define(ORBIT_STAGE, 0);
        builder.define(CRUISE_SPEED, RocketSpeed.MAX);
        builder.define(CRUISE_PROGRESS, 0.0F);
        builder.define(CRUISE_ETA_SECONDS, -1L);
        builder.define(PHASE, RocketFlight.Phase.READY.ordinal());
        builder.define(BURNING, false);
        builder.define(GUIDED, false);
        builder.define(ATTITUDE_YAW, 0.0F);
        builder.define(ATTITUDE_PITCH, -90.0F);
        builder.define(SPACE_TRAVEL_TICKS, 0);
        builder.define(SPACE_TRAVEL_DURATION, DEFAULT_SPACE_TRAVEL_DURATION_TICKS);
        builder.define(SPACE_TRAVEL_ROUTE, new CompoundTag());
        builder.define(SATELLITE_HIDDEN, false);
    }

    public void initialize(RocketStructure.Scan scan) {
        pad = scan.pad();
        setParts(scan.parts());
        oxygenSaturation = sealedSpace.hasProtectedSeat() ? OxygenSystem.MAX_SATURATION : 0;
        oxygenTicksUntilDrain = 0;
        setPos(pad.minX(), pad.y() + 1, pad.minZ());
        ItemStack storedLinker = scan.parts().stream()
                .filter(part -> part.state().is(NFContent.GUIDANCE_COMPUTER.get()))
                .map(part -> GuidanceComputerBlockEntity.readLinker(part.blockEntityData(), level().registryAccess()))
                .filter(stack -> !stack.isEmpty())
                .findFirst()
                .orElse(ItemStack.EMPTY);
        setLinker(storedLinker);
        entityData.set(STRUCTURE, writeStructure(false));
    }

    private void setParts(List<RocketStructure.Part> value) {
        parts = List.copyOf(value);
        freight.capacity = 0;
        List<BlockPos> engineList = new ArrayList<>(), seatList = new ArrayList<>();
        columns.clear();
        tanks = oxidizerTanks = 0;
        creativeTanks = 0;
        creativeEngine = false;
        ionPowered = false;
        AABB bounds = null;
        for (RocketStructure.Part part : parts) {
            BlockPos pos = part.pos();
            AABB cube = new AABB(pos);
            bounds = bounds == null ? cube : bounds.minmax(cube);
            if (part.state().getBlock() instanceof dev.oriontech.neoforge.substation.block.SubstationBatteryBlock cell)
                freight.capacity += Math.min(Long.MAX_VALUE - freight.capacity, cell.capacity());
            if (part.state().is(NFContent.ION_DRIVE.get())) ionPowered = true;
            if (NFContent.isRocketEngine(part.state())) engineList.add(pos);
            if (part.state().is(NFContent.CREATIVE_ROCKET_ENGINE.get())) creativeEngine = true;
            if (part.state().is(NFContent.CREATIVE_ROCKET_FUEL_TANK.get())) creativeTanks++;
            if (part.state().is(NFContent.ROCKET_SEAT.get())) seatList.add(pos);
            if (part.state().is(NFContent.ROCKET_FUEL_TANK.get())) tanks++;
            if (part.state().is(NFContent.ROCKET_OXIDIZER_TANK.get())) oxidizerTanks++;
            int[] profile = columns.computeIfAbsent(new BlockPos(pos.getX(), 0, pos.getZ()), ignored -> new int[]{pos.getY(), pos.getY() + 1});
            profile[0] = Math.min(profile[0], pos.getY());
            profile[1] = Math.max(profile[1], pos.getY() + 1);
        }
        engines = List.copyOf(engineList);
        seats = List.copyOf(seatList);
        miningDrills = (int) parts.stream().filter(p -> p.state().is(NFContent.INTERSTELLAR_MINING_DRILL.get())).count();
        minedCargoDirty = false;
        cargoBays.clear();
        for (RocketStructure.Part part : parts) {
            if (!part.state().is(NFContent.ROCKET_CARGO_BAY.get())) continue;
            NonNullList<ItemStack> items = NonNullList.withSize(RocketCargoBayBlockEntity.SLOT_COUNT, ItemStack.EMPTY);
            if (!part.blockEntityData().isEmpty()) {
                ContainerHelper.loadAllItems(part.blockEntityData(), items, level().registryAccess());
            }
            cargoBays.put(part.pos(), items);
        }
        cargoOrder = List.copyOf(cargoBays.keySet());
        loadFluidTankGroups();
        sealedSpace = RocketSealedSpace.find(parts, level().holderLookup(Registries.BLOCK));
        localBounds = bounds == null ? new AABB(0, 0, 0, 1, 1, 1) : bounds;
        setBoundingBox(makeBoundingBox());
    }

    public List<RocketStructure.Part> parts() { return parts; }
    public int engineCount() { return engines.size(); }
    public int seatCount() { return seats.size(); }
    public int cargoBayCount() { return cargoBays.size(); }
    public int cargoSlotCount() { return cargoBays.size() * RocketCargoBayBlockEntity.SLOT_COUNT; }
    public int fluidTankGroupCount() { return fluidTankGroups.size(); }
    public int fluidTankGroupCapacity(int group) {
        return group >= 0 && group < fluidTankGroups.size() ? fluidTankGroups.get(group).capacity : 0;
    }
    public FluidStack fluidTankGroupFluid(int group) {
        return group >= 0 && group < fluidTankGroups.size() ? fluidTankGroups.get(group).fluid.copy() : FluidStack.EMPTY;
    }
    public FluidStack fluidTankGroupFilter(int group) {
        if (group < 0 || group >= fluidTankGroups.size()) return FluidStack.EMPTY;
        net.minecraft.world.level.material.Fluid filter = fluidTankGroups.get(group).filter;
        return filter == net.minecraft.world.level.material.Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(filter, 1);
    }
    ItemStack linkerSlot() { return linker; }
    public ItemStack linker() { return linker.copy(); }
    public void setLinker(ItemStack stack) {
        linker = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
    }
    public boolean guidedFlight() { return entityData.get(GUIDED); }
    public int spaceTravelTicks() { return entityData.get(SPACE_TRAVEL_TICKS); }
    public int spaceTravelDurationTicks() { return Math.max(1, entityData.get(SPACE_TRAVEL_DURATION)); }
    /** Limit virtual station updates to the local part of the journey. */
    public int stationSceneTicks() {
        int window = 100 * (ionPowered ? IonDrive.SPEED_DIVISOR : 1);
        int duration = spaceTravelDurationTicks();
        return Math.max(1, Math.min(window, (int) (duration * SpaceTravelTrajectory.planetSpan(duration))));
    }

    public long spaceTravelSecondsRemaining() {
        long cruise = entityData.get(CRUISE_ETA_SECONDS);
        if (cruise >= 0) return cruise;
        return Math.ceilDiv(Math.max(0, spaceTravelDurationTicks() - spaceTravelTicks()), 20);
    }
    /** Estimates the full remaining leg without resolving a destination level or loading its chunks. */
    FreightTraffic.Estimate freightArrivalEstimate() {
        if (waitingForDock) return new FreightTraffic.Estimate(-1, FreightTraffic.Phase.WAITING);
        if (guidanceTarget == null || guidanceStage == 0) return new FreightTraffic.Estimate(-1, FreightTraffic.Phase.UNAVAILABLE);
        long ticks;
        FreightTraffic.Phase phase;
        double dockY = guidanceTarget.pos().getY() + 1 - (arrivingInOrbit() ? localBounds.minY : 0);
        long landing = freightLandingTicks(GUIDED_LANDING_START_HEIGHT, GUIDED_LANDING_START_HEIGHT);
        long approach = arrivingInOrbit()
                ? (long)Math.ceil(APPROACH_DISTANCE / (speedScale() * INTERPLANETARY_SPEED_CAP)) + STATION_HOVER_TICKS + STATION_TURN_TICKS + landing
                : freefallTicks(INTERPLANETARY_ENTRY_Y - dockY - GUIDED_LANDING_START_HEIGHT, surfaceEntrySpeed()) + landing;
        if (guidanceStage == 1 || guidanceStage == 6) {
            boolean interplanetary = isInterplanetaryTarget(guidanceTarget);
            long cruise = interplanetary ? Math.max(0, spaceTravelSecondsRemaining()) : 0;
            if (!interplanetary) approach += (long)Math.ceil(position().subtract(guidedTarget()).horizontalDistance() / (speedScale() * 0.8));
            ticks = cruise > (Long.MAX_VALUE - approach - 10000) / 20 ? Long.MAX_VALUE : cruise * 20 + approach;
            if (guidanceStage == 1) {
                long lift = remainingAscentTicks();
                ticks = ticks > Long.MAX_VALUE - lift ? Long.MAX_VALUE : ticks + lift;
            }
            phase = guidanceStage == 1 ? FreightTraffic.Phase.ASCENDING : FreightTraffic.Phase.CRUISING;
        } else if (guidanceStage == STATION_APPROACH) {
            double dx = guidanceTarget.pos().getX() + 0.5 - localBounds.getCenter().x - getX();
            double dz = guidanceTarget.pos().getZ() + 0.5 - localBounds.getCenter().z - getZ();
            double distance = Math.hypot(dx, dz); long movement = 0;
            while (distance > 1.0e-5 && movement < 10000) {
                distance -= Math.min(distance, speedScale() * INTERPLANETARY_SPEED_CAP * Math.sqrt(Math.min(1, distance / BRAKING_DISTANCE))); movement++;
            }
            ticks = movement + Math.max(0, STATION_HOVER_TICKS + STATION_TURN_TICKS - stationTurnTicks) + landing;
            phase = FreightTraffic.Phase.APPROACH;
        } else if (guidanceStage == 4 || guidanceStage == 5 || guidanceStage == 7) {
            double height = Math.max(0, getY() - dockY);
            ticks = guidanceStage == 7 ? approach : freightLandingTicks(Math.min(height, GUIDED_LANDING_START_HEIGHT),
                    guidanceStage == 5 ? Math.max(1, guidanceLandingDistance) : GUIDED_LANDING_START_HEIGHT);
            if (guidanceStage == 4) {
                ticks += freefallTicks(height - GUIDED_LANDING_START_HEIGHT, Math.max(0, -getDeltaMovement().y));
            }
            phase = FreightTraffic.Phase.LANDING;
        } else {
            double distance = position().distanceTo(guidedTarget());
            long movement = (long)Math.ceil(distance / (creativeEngine ? Math.min(0.8, cruiseMetresPerTick) : Math.max(speedScale() * 0.25, getDeltaMovement().length())));
            ticks = movement > Long.MAX_VALUE - landing ? Long.MAX_VALUE : movement + landing;
            phase = FreightTraffic.Phase.APPROACH;
        }
        return new FreightTraffic.Estimate(Math.max(1, Math.ceilDiv(ticks, 20)), phase);
    }
    private long freightLandingTicks(double height, double initial) {
        long ticks = 0;
        while (height > 0 && ticks < 10000) {
            double speed = GUIDED_LANDING_FINAL_SPEED + (GUIDED_LANDING_INITIAL_SPEED - GUIDED_LANDING_FINAL_SPEED)
                    * RocketFlight.logarithmicEaseOut(Math.clamp(height / Math.max(1, initial), 0.0, 1.0));
            height -= Math.min(height, speedScale() * speed); ticks++;
        }
        return ticks + 1;
    }
    public java.util.Optional<PlanetaryTravelRoute> spaceTravelRoute() {
        if (cachedRoute == null) cachedRoute = PlanetaryTravelRoute.load(entityData.get(SPACE_TRAVEL_ROUTE));
        return cachedRoute;
    }
    public float spaceTravelProgress(float partialTick) {
        if (creativeEngine) {
            return Math.min(1F, entityData.get(CRUISE_PROGRESS) + partialTick / spaceTravelDurationTicks());
        }
        return Math.clamp((spaceTravelTicks() + partialTick) / (float) spaceTravelDurationTicks(), 0.0F, 1.0F);
    }
    public Vec3 renderDirection() {
        double yaw = Math.toRadians(entityData.get(ATTITUDE_YAW));
        double pitch = Math.toRadians(entityData.get(ATTITUDE_PITCH));
        double horizontal = Math.cos(pitch);
        return new Vec3(-Math.sin(yaw) * horizontal, -Math.sin(pitch), Math.cos(yaw) * horizontal).normalize();
    }
    public Vec3 renderCenter() { return localBounds.getCenter(); }
    public ItemStack cargoItem(int slot) {
        NonNullList<ItemStack> items = cargoSlots(slot);
        return items == null ? ItemStack.EMPTY : items.get(slot % RocketCargoBayBlockEntity.SLOT_COUNT);
    }
    public int capacity() { return tanks * RocketFlight.TANK_CAPACITY; }
    public int oxidizerCapacity() { return oxidizerTanks * RocketFlight.TANK_CAPACITY; }
    public int oxidizerUnits() { return entityData.get(OXIDIZER); }
    public boolean ionPowered() { return ionPowered; }
    public List<BlockPos> enginePositions() { return engines; }
    public long xenonUnits() { return ion.units(); }
    int fuelFraction() { return ionPowered ? ion.fraction() : burnFraction; }
    public long fuelMillibuckets() {
        long units = ionPowered ? xenonUnits() : fuelUnits();
        return Math.max(0, units - (fuelFraction() == 0 ? 0 : 1)) / (ionPowered ? IonDrive.TICKS_PER_MB : 2);
    }
    public net.minecraft.world.level.material.Fluid fuelType() {
        return ionPowered ? dev.oriontech.neoforge.registry.ModFluids.XENON.get() : NFContent.ROCKET_FUEL.fluid().get();
    }
    public boolean drivePowered() {
        return !ionPowered || freight.energy() >= (long) engines.size() * IonDrive.FE_PER_TICK;
    }
    public boolean hasOxidizer() { return ionPowered || hasInfiniteFuel() || oxidizerUnits() > 0; }
    private boolean canThrust() {
        if (ionPowered) return drivePowered() && hasFuel();
        return hasOxidizer() && (freight.forced || hasFuel());
    }
    public long fuelUnits() { return entityData.get(FUEL); }
    public RocketFlight.Phase phase() { return RocketFlight.Phase.values()[Math.clamp(entityData.get(PHASE), 0, RocketFlight.Phase.values().length - 1)]; }
    public boolean burning() { return entityData.get(BURNING); }
    public boolean flying() { return phase() != RocketFlight.Phase.READY && phase() != RocketFlight.Phase.LANDED; }
    public boolean satelliteHidden() { return entityData.get(SATELLITE_HIDDEN); }
    public int satelliteInstallationTicksRemaining() {
        if (!satelliteFlightMode || !satelliteDeploymentPending) return 0;
        if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) {
            return remainingAscentTicks() + SATELLITE_INSTALL_TICKS;
        }
        if (satelliteFlightStage == SATELLITE_STAGE_INSTALLING) {
            return Math.max(0, SATELLITE_INSTALL_TICKS - satelliteFlightTicks);
        }
        return 0;
    }
    public int satelliteInstallationSecondsRemaining() {
        int ticks = satelliteInstallationTicksRemaining();
        return ticks <= 0 ? 0 : (ticks + 19) / 20;
    }
    public boolean satelliteDeploymentRejected() { return satelliteDeploymentRejected; }
    public int oxygenSaturation() { return sealedSpace.hasProtectedSeat() ? oxygenSaturation : 0; }
    public int oxygenSaturationMax() { return OxygenSystem.MAX_SATURATION; }
    public boolean hasSealedCompartment() { return sealedSpace.hasProtectedSeat(); }

    /** True only for a passenger whose seat is inside a complete casing/glass volume. */
    public boolean protectsPlayer(Player player) {
        if (oxygenSaturation() <= 0 || !hasPassenger(player)) {
            return false;
        }
        int seatIndex = getPassengers().indexOf(player);
        return seatIndex >= 0
                && seatIndex < seats.size()
                && sealedSpace.protectedSeats().contains(seats.get(seatIndex));
    }

    @Override
    public boolean isAlwaysTicking() {
        // Section tracking assumes this answer stays constant. Switching at touchdown
        // can start tracking the same entity twice as the flight ticket is released.
        // The client needs to tick before chunk activation, the server uses flight tickets.
        return level().isClientSide;
    }

    public boolean hasInfiniteFuel() { return creativeTanks > 0; }
    public boolean hasFuel() { return hasInfiniteFuel() || (ionPowered ? ion.hasFuel(engines.size(), localGravity()) : fuelUnits() > 0); }
    public boolean hasCreativeEngine() { return creativeEngine; }
    public String cruiseSpeed() { return entityData.get(CRUISE_SPEED); }

    public void setCruiseSpeed(String speed) {
        if (!creativeEngine || level().isClientSide) return;
        double metresPerSecond = RocketSpeed.parse(speed);
        if (metresPerSecond <= 0) return;
        entityData.set(CRUISE_SPEED, speed);
        cruiseMetresPerTick = metresPerSecond / 20;
        if (routeMetres > 0) updateCruiseDuration();
        if (asteroidMission != null) asteroidMission.updateSpeed(this);
    }

    private double speedScale() { return ionPowered ? 1.0 / IonDrive.SPEED_DIVISOR : 1.0; }
    private int remainingAscentTicks() { return Math.max(0, RocketFlight.ASCENT_TICKS - ascentTicks); }

    private void beginAscent() {
        launchY = getY();
        ascentTicks = 0;
    }

    /** Mission planners supply their normal engine time and a physical route length in metres. */
    public long travelTicks(double distanceMetres, long normalTicks) {
        if (ionPowered) return IonDrive.travelTime(normalTicks);
        if (!hasCreativeEngine()) return Math.max(1L, normalTicks);
        double step = level().isClientSide ? RocketSpeed.parse(cruiseSpeed()) / 20.0 : cruiseMetresPerTick;
        return RocketSpeed.travelTicks(distanceMetres, step);
    }

    private double transitStep() {
        // Keep a visible approach even when a creative engine could cross the system in one tick.
        return arrivingInOrbit() && routeMetres > 0
                ? Math.min(cruiseMetresPerTick, routeMetres / MIN_SPACE_TRAVEL_DURATION_TICKS)
                : cruiseMetresPerTick;
    }

    private void updateCruiseDuration() {
        // The integer duration is for display and interpolation. Long trips advance in metres.
        setSpaceTravelDurationTicks((int) Math.min(Integer.MAX_VALUE, RocketSpeed.travelTicks(routeMetres, transitStep())));
        updateCruiseEta();
    }

    // Distance-based flights can change speed or exceed the integer animation duration.
    // Sync whole seconds only, leaving fixed-duration trips on the existing tick counter.
    private void updateCruiseEta() {
        double left = routeMetres - travelledMetres;
        long seconds = left <= 0 ? 0L : Math.max(1L, (long)Math.ceil(left / transitStep() / 20.0));
        entityData.set(CRUISE_ETA_SECONDS, seconds);
    }

    int localGravity() {
        var dimension = level().dimension();
        // The transit dimension has no surface. Keep the departure burn rate until arrival.
        if (dimension.equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey())) {
            var route = spaceTravelRoute().orElse(null);
            if (route != null) dimension = route.origin().dimension();
        }
        if (!dimension.equals(gravityDimension)) {
            gravityDimension = dimension;
            gravityScale = RocketGravity.at(level().getServer(), dimension);
        }
        return gravityScale;
    }

    int liftLimit() {
        return creativeEngine ? Integer.MAX_VALUE : RocketGravity.liftLimit(engines.size(), ionPowered, localGravity());
    }

    private boolean withinLiftLimit() {
        int weight = weightBlocks();
        return weight > 0 && weight <= liftLimit();
    }

    public int weightBlocks() {
        return parts.size() - creativeTanks + fuelWeightBlocks();
    }
    public int fuelWeightBlocks() {
        if (ionPowered) return ion.weight();
        return hasInfiniteFuel() ? 0 : RocketFlight.propellantWeightBlocks(fuelUnits(), oxidizerUnits(), burnFraction);
    }
    public double maximumFlightSeconds() {
        if (ionPowered) return withinLiftLimit() ? ion.remainingTicks(engineCount(), freight.energy(), hasInfiniteFuel(), localGravity()) / 20.0 : 0;
        if (hasInfiniteFuel()) return withinLiftLimit() ? Double.POSITIVE_INFINITY : 0;
        long fuel = fuelUnits();
        int structural = parts.size();
        int limit = liftLimit();
        if (fuel != maximumFlightSecondsFuel || oxidizerUnits() != maximumFlightSecondsOxidizer
                || structural != maximumFlightSecondsStructural
                || limit != maximumFlightSecondsLimit || burnFraction != maximumFlightSecondsFraction
                || localGravity() != maximumFlightSecondsGravity) {
            maximumFlightSecondsFuel = fuel;
            maximumFlightSecondsOxidizer = oxidizerUnits();
            maximumFlightSecondsStructural = structural;
            maximumFlightSecondsLimit = limit;
            maximumFlightSecondsFraction = burnFraction;
            maximumFlightSecondsGravity = localGravity();
            maximumFlightSecondsCache = RocketFlight.maximumFlightSeconds(structural, limit, fuel, oxidizerUnits(),
                    burnFraction, maximumFlightSecondsGravity);
        }
        return maximumFlightSecondsCache;
    }
    public boolean canTestFlight() {
        return !flying() && canThrust() && withinLiftLimit();
    }
    public boolean canDisassemble() { return !flying() && asteroidMission == null && !isRemoved() && !parts.isEmpty(); }
    public boolean miningAsteroid() { return asteroidMission != null; }
    public int miningDrills() { return miningDrills; }
    public java.util.UUID miningTarget() { return asteroidMission == null ? null : asteroidMission.target(); }
    int miningTargetCode() { return asteroidMission == null ? 0 : asteroidMission.targetCode(); }

    boolean returningTo(RocketStructure.Pad origin) {
        return (satelliteFlightMode || satelliteReturnFreefall) && origin.equals(pad);
    }

    public AsteroidMission.Stage miningStage() {
        if (!miningAsteroid()) return null;
        if (satelliteReturnFreefall) return AsteroidMission.Stage.LANDING;
        if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) return AsteroidMission.Stage.ASCENT;
        return asteroidMission.stage();
    }

    long miningStageSeconds() {
        if (!miningAsteroid() || satelliteReturnFreefall) return 0;
        if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) {
            return Math.ceilDiv(remainingAscentTicks(), 20);
        }
        return asteroidMission.secondsLeft();
    }
    public String asteroidFailure() { return asteroidFailure; }
    public String destinationFailure() { return destinationFailure; }

    public AsteroidMission.Flight miningFlight() {
        return asteroidMission == null ? null : asteroidMission.flight(miningStage(), level().dimension());
    }

    public boolean recallMining(java.util.UUID flightId) {
        var flight = miningFlight();
        if (!(level() instanceof ServerLevel) || !isAlive() || flight == null || !flight.id().equals(flightId)
                || !flight.canRecall()) return false;
        dispatchPaused = automaticMission;
        asteroidMission.recall();
        if (flight.stage() == AsteroidMission.Stage.ASCENT) beginOrbitalLanding();
        return true;
    }

    boolean dispatchPaused() { return dispatchPaused; }
    void resumeDispatch() { dispatchPaused = false; }

    public String dispatchStatus() { return dispatchStatus(false); }
    public String dispatchStatus(boolean force) {
        if (miningAsteroid()) return miningStage().name().toLowerCase(java.util.Locale.ROOT);
        if (flying() || isVehicle() || !isAlive()) return "busy";
        if (dispatchPaused) return "paused";
        if (!RocketLinkerItem.unassigned(linker)) return "linker";
        if (miningDrills == 0 || cargoBays.isEmpty()) return "equipment";
        if (!drivePowered()) return "drive_power";
        if ((!force || ionPowered) && !hasFuel()) return ionPowered ? "xenon" : "fuel";
        if (!hasOxidizer()) return "oxidizer";
        if (!withinLiftLimit()) return "lift";
        for (var bay : cargoBays.values()) for (ItemStack stack : bay) if (!stack.isEmpty()) return "unload";
        return "ready";
    }

    public boolean dispatch(java.util.UUID target) { return dispatch(target, false); }
    public boolean dispatch(java.util.UUID target, boolean force) {
        if (!"ready".equals(dispatchStatus(force)) || !RocketLinkerItem.assignMission(linker, target)) return false;
        automaticMission = true;
        freight.forced = force;
        if (startTestFlight()) return true;
        automaticMission = false;
        freight.forced = false;
        RocketLinkerItem.finishMission(linker, target);
        return false;
    }

    private String checkAsteroidLaunch(ServerLevel level, UUID target) {
        var body = SpaceSavedData.asteroidBelt(level).get(target);
        if (body == null || !body.scanned() || body.exhausted()) return "unavailable";
        if (isVehicle()) return "passengers";
        if (miningDrills == 0 || cargoBays.isEmpty()) return "equipment";
        double metres = hasCreativeEngine() ? AsteroidOrbit.distanceMetres(level, target) : 0;
        var mission = new AsteroidMission(target, travelTicks(metres, body.travelTicks()), metres);
        if (!mission.prepare(cargoBays.values(), body)) return "full";
        asteroidMission = mission;
        return null;
    }
    public boolean accessible(Player player) { return !isRemoved() && (hasPassenger(player) || getBoundingBox().distanceToSqr(player.position()) <= 64); }

    public boolean startTestFlight() {
        return startTestFlight(null, false);
    }

    public boolean launchFreight(ItemStack destination, boolean force) {
        if (!dev.spacedcore.snet.Logistics.validLinker(destination) || !isAlive() || isVehicle() || flying()
                || miningAsteroid() || pad == null || !dockedAt(pad) || engines.isEmpty()) return false;
        freight.forced = force;
        freight.route = destination.copyWithCount(1);
        if (startTestFlight()) return true;
        freight.route = ItemStack.EMPTY;
        freight.forced = false;
        return false;
    }

    boolean startTestFlight(Player operator, boolean build) {
        var linker = freight.active() ? freight.route : this.linker;
        asteroidFailure = null;
        destinationFailure = null;
        satelliteDeploymentRejected = false;
        if (!(level() instanceof ServerLevel source) || !canTestFlight()) return false;
        var server = source.getServer();
        var orbit = RocketLinkerItem.orbitTarget(linker).orElse(null);
        var asteroid = RocketLinkerItem.asteroid(linker);
        GlobalPos linkedTarget = null;
        PlanetaryTravelRoute travelRoute = null;
        UUID journey = UUID.randomUUID();
        boolean station = false;
        satelliteDeploymentPending = false;
        if (build) {
            if (orbit == null) return startRejected("invalid_orbit");
            if (!OrbitalStations.hasMaterial(this)) return startRejected("no_material");
            var key = OrbitDimensions.key(orbit.systemName(), orbit.planetName());
            var destination = OrbitDimensions.ensure(server, key);
            if (destination == null) return startRejected("invalid_orbit");
            var anchor = OrbitalStations.reserve(destination, journey,
                    operator == null ? null : operator.getUUID(), operator == null ? "" : operator.getName().getString());
            if (anchor == null) return startRejected("no_site");
            linkedTarget = GlobalPos.of(key, anchor);
        } else if (asteroid.isPresent()) {
            asteroidFailure = checkAsteroidLaunch(source, asteroid.get());
            if (asteroidFailure != null) return false;
            SpaceSavedData.asteroidBelt(source).launch(getUUID(), asteroid.get());
        } else if (orbit != null) {
            prepareSatelliteDeployment();
            if (satelliteDeploymentRejected) return false;
            if (!satelliteDeploymentPending) return startRejected("satellite_requirements");
        } else if (!linker.isEmpty()) {
            var target = RocketLinkerItem.resolveFlightTarget(source, linker);
            destinationFailure = target.failureKey();
            if (destinationFailure != null) return false;
            linkedTarget = target.position();
            station = RocketLinkerItem.station(linker).isPresent();
        }

        if (freight.active() && (!station || linkedTarget == null
                || linkedTarget.dimension().equals(source.dimension()) && linkedTarget.pos().equals(pad.center()))) return false;
        if (linkedTarget != null && (freight.active() || !linkedTarget.dimension().equals(source.dimension())
                || OrbitDimensions.isOrbit(source.dimension()))) {
            travelRoute = PlanetaryTravelRoute.resolve(server, source.dimension(), linkedTarget.dimension()).orElse(null);
            if (travelRoute == null && !(freight.active() && linkedTarget.dimension().equals(source.dimension()))) {
                if (build) OrbitalStations.cancel(server, journey);
                return startRejected("no_route");
            }
            Vec3 center = renderCenter();
            BlockPos base = BlockPos.containing(getX() + center.x, getY() + localBounds.minY - 0.5, getZ() + center.z);
            boolean platform = OrbitDimensions.isOrbit(source.dimension()) && OrbitalStations.validPlatform(source, base);
            if (!platform && pad != null && dockedAt(pad)) base = pad.center();
            GlobalPos home = GlobalPos.of(source.dimension(), base);
            boolean homePad = !platform && source.getBlockState(base).is(NFContent.LAUNCH_PAD.get());
            int lane = OrbitalFlights.get(server).start(journey, this);
            itinerary(new OrbitalFlight(journey, lane, home, linkedTarget, build, station, homePad, false, false));
            if (departingOrbit()) OrbitScenes.prepare(this, source, base, false);
        }
        freight.departed();
        satelliteFlightMode = satelliteDeploymentPending || asteroidMission != null;
        satelliteReturnFreefall = false;
        satelliteFlightStage = satelliteFlightMode ? SATELLITE_STAGE_ASCENDING : 0;
        satelliteFlightTicks = 0;
        beginAscent();
        guidanceTarget = linkedTarget;
        configureCourse(source, travelRoute);
        guidanceStage = guidanceTarget == null ? 0 : 1;
        entityData.set(ORBIT_STAGE, guidanceStage);
        entityData.set(GUIDED, guidanceStage != 0);
        guidanceLiftY = departingOrbit() ? getY() + HANDOFF_HEIGHT : SATELLITE_ORBIT_Y;
        setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
        entityData.set(PHASE, RocketFlight.Phase.ASCENDING.ordinal());
        setDeltaMovement(Vec3.ZERO);
        holdFlightChunk();
        return true;
    }

    private void configureCourse(ServerLevel source, PlanetaryTravelRoute route) {
        setSpaceTravelRoute(route);
        travelledMetres = 0;
        entityData.set(CRUISE_PROGRESS, 0F);
        entityData.set(CRUISE_ETA_SECONDS, -1L);
        entityData.set(SPACE_TRAVEL_TICKS, 0);
        routeMetres = creativeEngine && route != null && !route.isSurfaceTransfer()
                ? route.distanceMetres(source.getServer(), source.getGameTime() / 20.0) : 0;
        if (routeMetres > 0) updateCruiseDuration();
        else {
            int duration = route == null ? DEFAULT_SPACE_TRAVEL_DURATION_TICKS : route.travelDurationTicks(source.getServer());
            setSpaceTravelDurationTicks(ionPowered ? (int) Math.min(Integer.MAX_VALUE,
                    IonDrive.travelTime(Math.max(MIN_SPACE_TRAVEL_DURATION_TICKS, duration))) : duration);
        }
    }


    RocketMenu.LaunchType launchType() {
        if (asteroidMission != null) return RocketMenu.LaunchType.MINING;
        if (satelliteFlightMode || satelliteReturnFreefall) return RocketMenu.LaunchType.SATELLITE;
        if (flying()) return guidanceTarget != null && !guidanceTarget.dimension().equals(level().dimension())
                ? RocketMenu.LaunchType.PLANET : RocketMenu.LaunchType.TEST;
        if (linker.isEmpty()) return RocketMenu.LaunchType.TEST;
        if (RocketLinkerItem.asteroid(linker).isPresent()) return RocketMenu.LaunchType.MINING;
        if (RocketLinkerItem.orbitTarget(linker).isPresent()) return RocketMenu.LaunchType.ORBIT;
        // Preview the destination without loading a remote station or creating its dimension.
        var destination = RocketLinkerItem.station(linker).or(() -> RocketLinkerItem.target(linker));
        if (destination.isPresent() && OrbitDimensions.isOrbit(destination.get().dimension())) return RocketMenu.LaunchType.DOCK;
        return destination.isPresent() && !destination.get().dimension().equals(level().dimension())
                ? RocketMenu.LaunchType.PLANET : RocketMenu.LaunchType.TEST;
    }

    private int satelliteSlot() {
        for (int slot = 0; slot < cargoSlotCount(); slot++) {
            if (cargoItem(slot).getItem() instanceof ObservationSatelliteItem) return slot;
        }
        return -1;
    }

    private ArtificialSatelliteData.BodyIdentity deploymentBody(ServerLevel server) {
        var orbit = RocketLinkerItem.orbitTarget(linker).orElse(null);
        if (orbit == null) return null;
        var body = ArtificialSatelliteData.bodyAtDimension(server.getServer(), server.dimension()).orElse(null);
        return body != null && orbit.systemName().equals(body.systemName())
                && orbit.planetName().equals(body.planetName()) && satelliteSlot() >= 0 ? body : null;
    }

    /** Prepares deployment; the payload is consumed only after orbital installation completes. */
    private void prepareSatelliteDeployment() {
        satelliteDeploymentPending = false;
        satelliteDeploymentSystem = "";
        satelliteDeploymentPlanet = "";
        satelliteDeploymentRadiusEarths = 0.0D;
        satelliteDeploymentMassKilograms = BigInteger.ZERO;
        if (!(level() instanceof ServerLevel server)) return;
        // A deployment must use the same launch-fuel prerequisite as every
        // other rocket flight.  Leave the satellite in the cargo bay when the
        // rocket has not been fueled.
        if (!canThrust()) return;
        var launchBody = deploymentBody(server);
        if (launchBody == null) return;
        if (SpaceSavedData.get(server).satelliteCount(
                launchBody.systemName(), launchBody.planetName()
        ) >= SpaceSavedData.MAX_SATELLITES_PER_BODY) {
            satelliteDeploymentRejected = true;
            return;
        }
        satelliteDeploymentPending = true;
        satelliteDeploymentSystem = launchBody.systemName();
        satelliteDeploymentPlanet = launchBody.planetName();
        satelliteDeploymentRadiusEarths = launchBody.radiusEarths();
        satelliteDeploymentMassKilograms = CelestialMass.sanitize(launchBody.massKilograms());
    }

    private void completeSatelliteDeployment() {
        if (!satelliteDeploymentPending || !(level() instanceof ServerLevel server)) return;
        SpaceSavedData data = SpaceSavedData.get(server);
        if (data.satelliteCount(satelliteDeploymentSystem, satelliteDeploymentPlanet)
                >= SpaceSavedData.MAX_SATELLITES_PER_BODY) {
            satelliteDeploymentPending = false;
            satelliteDeploymentSystem = "";
            satelliteDeploymentPlanet = "";
            satelliteDeploymentRadiusEarths = 0.0D;
            satelliteDeploymentMassKilograms = BigInteger.ZERO;
            return;
        }
        int satelliteSlot = satelliteSlot();
        if (satelliteSlot < 0) {
            satelliteDeploymentPending = false;
            return;
        }
        ArtificialSatelliteData satellite = data.installSatellite(
                satelliteDeploymentSystem,
                satelliteDeploymentPlanet,
                satelliteDeploymentRadiusEarths,
                satelliteDeploymentMassKilograms,
                server.getRandom()
        );
        if (satellite == null) {
            satelliteDeploymentPending = false;
            return;
        }
        ItemStack stack = cargoItem(satelliteSlot);
        setCargoItem(satelliteSlot, stack.getCount() <= 1
                ? ItemStack.EMPTY
                : stack.copyWithCount(stack.getCount() - 1));
        RocketLinkerItem.setSatelliteUuid(linker, satellite.uuid());
        for (ServerPlayer player : server.getServer().getPlayerList().getPlayers()) {
            SpaceNetwork.sendCatalog(player, data);
            player.displayClientMessage(Component.translatable(
                    "message.spaced_core.rocket.satellite_deployed", satelliteDeploymentPlanet
            ), true);
        }
        satelliteDeploymentPending = false;
        satelliteDeploymentSystem = "";
        satelliteDeploymentPlanet = "";
        satelliteDeploymentRadiusEarths = 0.0D;
        satelliteDeploymentMassKilograms = BigInteger.ZERO;
    }

    /** Performs the deterministic ascent/hold/descent used for satellite deployment. */
    private void tickSatelliteDeploymentFlight() {
        // A deposit can be deleted in another dimension or while this ship is unloaded.
        if (asteroidMission != null && asteroidMission.stage() != AsteroidMission.Stage.RETURN
                && SpaceSavedData.asteroidBelt((ServerLevel) level()).get(asteroidMission.target()) == null) {
            asteroidMission.recall();
            if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) beginOrbitalLanding();
            return;
        }
        if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) {
            // Legacy missions may resume mid-ascent with no oxidizer tank.
            if (!canThrust()) {
                if (asteroidMission != null) asteroidMission.recall();
                beginOrbitalLanding();
                return;
            }
            if (ionPowered) spendFlightFuel(availableFlightFuel());
            double nextY = RocketFlight.ascentY(launchY, SATELLITE_ORBIT_Y, ++ascentTicks);
            entityData.set(PHASE, RocketFlight.Phase.ASCENDING.ordinal());
            entityData.set(BURNING, !engines.isEmpty());
            setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
            setPos(getX(), nextY, getZ());
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            hasImpulse = true;
            if (ascentTicks >= RocketFlight.ASCENT_TICKS) {
                setPos(getX(), SATELLITE_ORBIT_Y, getZ());
                satelliteFlightStage = SATELLITE_STAGE_INSTALLING;
                satelliteFlightTicks = 0;
                entityData.set(BURNING, false);
                entityData.set(SATELLITE_HIDDEN, true);
            }
            return;
        }
        if (satelliteFlightStage == SATELLITE_STAGE_INSTALLING) {
            if (asteroidMission == null) satelliteFlightTicks++;
            entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
            entityData.set(BURNING, false);
            setPos(getX(), SATELLITE_ORBIT_Y, getZ());
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            hasImpulse = true;
            boolean finished = asteroidMission != null
                    ? asteroidMission.tick((ServerLevel) level(), this, miningDrills, cargoBays.values())
                    : satelliteFlightTicks >= SATELLITE_INSTALL_TICKS;
            if (finished) {
                if (asteroidMission == null) completeSatelliteDeployment();
                beginOrbitalLanding();
            }
        }
    }

    private void beginOrbitalLanding() {
        satelliteFlightMode = false;
        satelliteFlightStage = 0;
        satelliteFlightTicks = 0;
        satelliteReturnFreefall = true;
        entityData.set(SATELLITE_HIDDEN, false);
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
    }

    private void tickSatelliteReturnFreefall() {
        // A large rocket may span several chunks. The height/collision probe needs all of them.
        if (automaticMission && pad != null) {
            for (int x = pad.minX() >> 4; x <= (pad.maxX() >> 4); x++) {
                for (int z = pad.minZ() >> 4; z <= (pad.maxZ() >> 4); z++) {
                    if (!level().hasChunk(x, z)) return;
                }
            }
        }
        double groundY = groundY();
        double velocity = getDeltaMovement().y - RocketFlight.GRAVITY;
        double nextY = getY() + velocity;
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        entityData.set(BURNING, false);
        setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
        double distance = Math.max(0.0D, getY() - groundY);
        boolean canBrake = canThrust();
        if (canBrake && distance <= GUIDED_LANDING_START_HEIGHT && distance > 0.0D) {
            if (ionPowered) {
                spendFlightFuel(availableFlightFuel());
                entityData.set(BURNING, true);
            }
            double ratio = Math.clamp(distance / GUIDED_LANDING_START_HEIGHT, 0.0D, 1.0D);
            velocity = -Math.min(
                    speedScale() * (GUIDED_LANDING_FINAL_SPEED
                            + (GUIDED_LANDING_INITIAL_SPEED - GUIDED_LANDING_FINAL_SPEED)
                            * RocketFlight.logarithmicEaseOut(ratio)),
                    distance
            );
            nextY = getY() + velocity;
        }
        if (nextY <= groundY) {
            if (crashOnHardLanding(velocity, groundY)) return;
            satelliteReturnFreefall = false;
            entityData.set(BURNING, false);
            flushMinedCargo();
            if (asteroidMission != null && level() instanceof ServerLevel server) {
                if (automaticMission) RocketLinkerItem.finishMission(linker, asteroidMission.target());
                SpaceSavedData.asteroidBelt(server).release(getUUID());
            }
            automaticMission = false;
            asteroidMission = null;
            entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
            freight.landed();
            setPos(getX(), groundY, getZ());
            setDeltaMovement(Vec3.ZERO);
            releaseFlightChunk();
        } else {
            setPos(getX(), nextY, getZ());
            setDeltaMovement(0.0D, velocity, 0.0D);
        }
        resetFallDistance();
        hasImpulse = true;
    }

    public boolean disassemble() {
        return canDisassemble() && level() instanceof ServerLevel server && RocketStructure.disassemble(server, this);
    }

    /** Cap a whole loader request once, including simulations that span several slots. */
    public ItemStack loadCargo(ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || flying()) return stack;
        int allowed = (int) freight.allow(stack, null, stack.getCount());
        if (allowed <= 0) return stack;
        var remaining = stack.copyWithCount(allowed);
        var handler = new CargoItemHandler(true);
        for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
            remaining = handler.insertAllowed(i, remaining, simulate);
        }
        int left = stack.getCount() - allowed + remaining.getCount();
        return left == 0 ? ItemStack.EMPTY : stack.copyWithCount(left);
    }

    public IItemHandler cargoItemHandler() {
        return cargoItemHandler(true);
    }

    public IItemHandler cargoItemHandler(boolean loading) {
        return new CargoItemHandler(loading);
    }

    private NonNullList<ItemStack> cargoSlots(int slot) {
        if (slot < 0 || slot >= cargoSlotCount()) return null;
        return cargoBays.get(cargoOrder.get(slot / RocketCargoBayBlockEntity.SLOT_COUNT));
    }

    private void updateCargoPartData(BlockPos partPos) {
        NonNullList<ItemStack> items = cargoBays.get(partPos);
        if (items == null || level() == null) return;
        List<RocketStructure.Part> updated = new ArrayList<>(parts.size());
        for (RocketStructure.Part part : parts) {
            if (!part.pos().equals(partPos)) {
                updated.add(part);
                continue;
            }
            CompoundTag blockEntityData = part.blockEntityData().copy();
            ContainerHelper.saveAllItems(blockEntityData, items, level().registryAccess());
            updated.add(new RocketStructure.Part(part.pos(), part.state(), blockEntityData));
        }
        parts = List.copyOf(updated);
        entityData.set(STRUCTURE, writeStructure(false));
    }

    void setCargoItem(int slot, ItemStack stack) {
        NonNullList<ItemStack> items = cargoSlots(slot);
        if (items == null) return;
        int localSlot = slot % RocketCargoBayBlockEntity.SLOT_COUNT;
        items.set(localSlot, stack.isEmpty()
                ? ItemStack.EMPTY
                : stack.copyWithCount(Math.min(stack.getCount(), stack.getMaxStackSize())));
        updateCargoPartData(cargoOrder.get(slot / RocketCargoBayBlockEntity.SLOT_COUNT));
    }

    void markMinedCargoChanged() { minedCargoDirty = true; }

    // Bay contents are authoritative in flight. Rebuild part NBT only for a save or landing.
    private void flushMinedCargo() {
        if (!minedCargoDirty) return;
        List<RocketStructure.Part> updated = new ArrayList<>(parts.size());
        for (var part : parts) {
            var items = cargoBays.get(part.pos());
            if (items == null) {
                updated.add(part);
            } else {
                var data = part.blockEntityData().copy();
                ContainerHelper.saveAllItems(data, items, level().registryAccess());
                updated.add(new RocketStructure.Part(part.pos(), part.state(), data));
            }
        }
        parts = List.copyOf(updated);
        minedCargoDirty = false;
    }

    public void markCargoChanged() {
        // Shift-click may also change existing stacks in place. Flush all bays in one pass.
        markMinedCargoChanged();
        flushMinedCargo();
    }

    /**
     * Provides the current rocket-only groups.  Tanks are grouped exclusively by direct six-side
     * contact, so a hull block between two tanks intentionally keeps their GUI/loader slots apart.
     */
    private void loadFluidTankGroups() {
        fluidTankGroups.clear();
        Map<BlockPos, RocketStructure.Part> tankParts = new LinkedHashMap<>();
        for (RocketStructure.Part part : parts) {
            if (part.state().is(NFContent.FLUID_TANK.get())) tankParts.put(part.pos(), part);
        }
        Set<BlockPos> remaining = new HashSet<>(tankParts.keySet());
        while (!remaining.isEmpty()) {
            BlockPos start = remaining.iterator().next();
            List<BlockPos> positions = new ArrayList<>();
            List<BlockPos> queue = new ArrayList<>();
            queue.add(start);
            remaining.remove(start);
            for (int cursor = 0; cursor < queue.size(); cursor++) {
                BlockPos pos = queue.get(cursor);
                positions.add(pos);
                for (Direction direction : Direction.values()) {
                    BlockPos next = pos.relative(direction);
                    if (remaining.remove(next)) queue.add(next);
                }
            }
            FluidTankGroup group = new FluidTankGroup(positions);
            for (BlockPos pos : positions) {
                FluidTankBlockEntity.StoredFluid stored = FluidTankBlockEntity.readStoredFluid(
                        tankParts.get(pos).blockEntityData(), FluidTankBlockEntity.CAPACITY_MB
                );
                group.load(pos, stored);
            }
            fluidTankGroups.add(group);
        }
    }

    public boolean setFluidTankGroupFilter(int groupIndex, net.minecraft.world.level.material.Fluid filter) {
        if (level().isClientSide || groupIndex < 0 || groupIndex >= fluidTankGroups.size()) return false;
        FluidTankGroup group = fluidTankGroups.get(groupIndex);
        net.minecraft.world.level.material.Fluid normalized = filter == null
                ? net.minecraft.world.level.material.Fluids.EMPTY : filter;
        if (group.filter == normalized) return true;
        group.filter = normalized;
        updateFluidTankPartData(group);
        return true;
    }

    /** Inserts into matching groups in deterministic rocket-part order. */
    public int fillFluid(FluidStack supplied, int maxAmount) {
        if (level().isClientSide || flying() || supplied.isEmpty() || maxAmount <= 0) return 0;
        int remaining = (int) freight.allow(null, supplied, Math.min(supplied.getAmount(), maxAmount));
        int inserted = 0;
        for (FluidTankGroup group : fluidTankGroups) {
            if (remaining <= 0) break;
            int filled = group.fill(supplied.copyWithAmount(remaining));
            if (filled <= 0) continue;
            freight.activity();
            inserted += filled;
            remaining -= filled;
            updateFluidTankPartData(group);
        }
        return inserted;
    }

    /** Drains the first matching tank group, keeping the slot identity stable for loader automation. */
    public FluidStack drainFluid(FluidStack requested, int maxAmount) {
        if (level().isClientSide || flying() || maxAmount <= 0) return FluidStack.EMPTY;
        for (FluidTankGroup group : fluidTankGroups) {
            if (!freight.mayUnload(null, group.fluid)) continue;
            FluidStack drained = group.drain(requested, maxAmount);
            if (drained.isEmpty()) continue;
            updateFluidTankPartData(group);
            freight.activity();
            return drained;
        }
        return FluidStack.EMPTY;
    }

    public IFluidHandler fluidTankHandler(int groupIndex) { return new RocketFluidTankHandler(groupIndex); }

    private void updateFluidTankPartData(FluidTankGroup group) {
        if (level() == null) return;
        Map<BlockPos, FluidStack> distributed = group.distribute();
        List<RocketStructure.Part> updated = new ArrayList<>(parts.size());
        for (RocketStructure.Part part : parts) {
            FluidStack stack = distributed.get(part.pos());
            if (stack == null) {
                updated.add(part);
                continue;
            }
            CompoundTag data = part.blockEntityData().copy();
            FluidTankBlockEntity.writeStoredFluid(data, stack, group.filter);
            updated.add(new RocketStructure.Part(part.pos(), part.state(), data));
        }
        parts = List.copyOf(updated);
    }

    private final class RocketFluidTankHandler implements IFluidHandler {
        private final int groupIndex;
        private RocketFluidTankHandler(int groupIndex) { this.groupIndex = groupIndex; }
        private FluidTankGroup group() {
            return groupIndex >= 0 && groupIndex < fluidTankGroups.size() ? fluidTankGroups.get(groupIndex) : null;
        }
        @Override public int getTanks() { return group() == null ? 0 : 1; }
        @Override public FluidStack getFluidInTank(int tank) { return tank == 0 && group() != null ? group().fluid.copy() : FluidStack.EMPTY; }
        @Override public int getTankCapacity(int tank) { return tank == 0 && group() != null ? group().capacity : 0; }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return tank == 0 && group() != null && group().accepts(stack); }
        @Override public int fill(FluidStack resource, FluidAction action) {
            FluidTankGroup group = group();
            if (group == null || resource.isEmpty()) return 0;
            int filled = group.simulateFill(resource);
            if (filled > 0 && action.execute()) {
                group.fill(resource.copyWithAmount(filled));
                updateFluidTankPartData(group);
            }
            return filled;
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidTankGroup group = group();
            if (group == null || resource.isEmpty()) return FluidStack.EMPTY;
            FluidStack drained = group.simulateDrain(resource, resource.getAmount());
            if (!drained.isEmpty() && action.execute()) {
                group.drain(resource, resource.getAmount());
                updateFluidTankPartData(group);
            }
            return drained;
        }
        @Override public FluidStack drain(int amount, FluidAction action) {
            FluidTankGroup group = group();
            if (group == null) return FluidStack.EMPTY;
            FluidStack drained = group.simulateDrain(FluidStack.EMPTY, amount);
            if (!drained.isEmpty() && action.execute()) {
                group.drain(FluidStack.EMPTY, amount);
                updateFluidTankPartData(group);
            }
            return drained;
        }
    }

    private static final class FluidTankGroup {
        private final List<BlockPos> positions;
        private final int capacity;
        private final Map<BlockPos, FluidStack> componentFluids = new HashMap<>();
        private FluidStack fluid = FluidStack.EMPTY;
        private net.minecraft.world.level.material.Fluid filter = net.minecraft.world.level.material.Fluids.EMPTY;
        private boolean mixedFluids;

        private FluidTankGroup(List<BlockPos> positions) {
            this.positions = List.copyOf(positions);
            this.capacity = Math.multiplyExact(positions.size(), FluidTankBlockEntity.CAPACITY_MB);
        }

        private void load(BlockPos pos, FluidTankBlockEntity.StoredFluid stored) {
            componentFluids.put(pos, stored.fluid().copy());
            if (filter == net.minecraft.world.level.material.Fluids.EMPTY && stored.filter() != net.minecraft.world.level.material.Fluids.EMPTY) {
                filter = stored.filter();
            }
            if (stored.fluid().isEmpty()) return;
            if (fluid.isEmpty()) fluid = stored.fluid().copy();
            else if (fluid.is(stored.fluid().getFluid())) fluid.grow(stored.fluid().getAmount());
            else {
                mixedFluids = true;
                SpacedCore.LOGGER.warn("Rocket has touching fluid tanks with different fluids; preserving their contents until they are separated");
            }
        }

        private boolean accepts(FluidStack stack) {
            return !mixedFluids && !stack.isEmpty()
                    && (filter == net.minecraft.world.level.material.Fluids.EMPTY || stack.is(filter))
                    && (fluid.isEmpty() || fluid.is(stack.getFluid()));
        }
        private int simulateFill(FluidStack stack) {
            return accepts(stack) ? Math.min(Math.max(0, capacity - fluid.getAmount()), stack.getAmount()) : 0;
        }
        private int fill(FluidStack stack) {
            int amount = simulateFill(stack);
            if (amount <= 0) return 0;
            if (fluid.isEmpty()) fluid = stack.copyWithAmount(amount);
            else fluid.grow(amount);
            return amount;
        }
        private FluidStack simulateDrain(FluidStack wanted, int amount) {
            if (mixedFluids || fluid.isEmpty() || amount <= 0 || (!wanted.isEmpty() && !fluid.is(wanted.getFluid()))) return FluidStack.EMPTY;
            return fluid.copyWithAmount(Math.min(amount, fluid.getAmount()));
        }
        private FluidStack drain(FluidStack wanted, int amount) {
            FluidStack drained = simulateDrain(wanted, amount);
            if (drained.isEmpty()) return FluidStack.EMPTY;
            fluid.shrink(drained.getAmount());
            if (fluid.isEmpty()) fluid = FluidStack.EMPTY;
            return drained;
        }
        private Map<BlockPos, FluidStack> distribute() {
            Map<BlockPos, FluidStack> result = new HashMap<>();
            if (mixedFluids) {
                for (BlockPos pos : positions) result.put(pos, componentFluids.getOrDefault(pos, FluidStack.EMPTY).copy());
                return result;
            }
            int remaining = fluid.getAmount();
            for (BlockPos pos : positions) {
                int amount = Math.min(FluidTankBlockEntity.CAPACITY_MB, remaining);
                result.put(pos, amount <= 0 ? FluidStack.EMPTY : fluid.copyWithAmount(amount));
                remaining -= amount;
            }
            return result;
        }
    }

    private ItemStack removeCargoItem(int slot, int amount) {
        NonNullList<ItemStack> items = cargoSlots(slot);
        if (items == null || amount <= 0) return ItemStack.EMPTY;
        int localSlot = slot % RocketCargoBayBlockEntity.SLOT_COUNT;
        ItemStack existing = items.get(localSlot);
        if (existing.isEmpty()) return ItemStack.EMPTY;
        ItemStack removed = existing.split(amount);
        setCargoItem(slot, existing);
        return removed;
    }

    private final class CargoItemHandler implements IItemHandler {
        private final boolean loading;

        private CargoItemHandler(boolean loading) {
            this.loading = loading;
        }

        @Override
        public int getSlots() {
            return cargoSlotCount();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            NonNullList<ItemStack> items = cargoSlots(slot);
            return items == null ? ItemStack.EMPTY : items.get(slot % RocketCargoBayBlockEntity.SLOT_COUNT).copy();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            int allowed = (int) freight.allow(stack, null, stack.getCount());
            if (allowed <= 0) return stack;
            var result = insertAllowed(slot, stack.copyWithCount(allowed), simulate);
            return allowed == stack.getCount() ? result : stack.copyWithCount(stack.getCount() - allowed + result.getCount());
        }

        private ItemStack insertAllowed(int slot, ItemStack stack, boolean simulate) {
            if (!loading || miningAsteroid() || cargoLocked()) return stack;
            NonNullList<ItemStack> items = cargoSlots(slot);
            if (items == null || stack.isEmpty()) return stack;
            int localSlot = slot % RocketCargoBayBlockEntity.SLOT_COUNT;
            ItemStack existing = items.get(localSlot);
            if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) return stack;
            int limit = Math.min(stack.getMaxStackSize(), 64);
            int space = limit - (existing.isEmpty() ? 0 : existing.getCount());
            int inserted = Math.min(space, stack.getCount());
            if (inserted <= 0) return stack;
            if (!simulate) {
                setCargoItem(slot, stack.copyWithCount(existing.getCount() + inserted));
                freight.activity();
            }
            return inserted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - inserted);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (loading || miningAsteroid() || cargoLocked()) return ItemStack.EMPTY;
            NonNullList<ItemStack> items = cargoSlots(slot);
            if (items == null || amount <= 0) return ItemStack.EMPTY;
            ItemStack existing = items.get(slot % RocketCargoBayBlockEntity.SLOT_COUNT);
            if (existing.isEmpty()) return ItemStack.EMPTY;
            if (!freight.mayUnload(existing, null)) return ItemStack.EMPTY;
            int extracted = Math.min(amount, existing.getCount());
            if (!simulate && extracted > 0) freight.activity();
            return simulate ? existing.copyWithCount(extracted) : removeCargoItem(slot, extracted);
        }

        @Override
        public int getSlotLimit(int slot) {
            return cargoSlots(slot) == null ? 0 : 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return loading && !cargoLocked() && !miningAsteroid() && cargoSlots(slot) != null && !stack.isEmpty();
        }
    }

    public boolean dockedAt(RocketStructure.Pad candidate) {
        return !flying() && pad != null && pad.equals(candidate)
                && (Math.abs(getBoundingBox().minY - (pad.y() + 1)) < 0.01
                    || phase() == RocketFlight.Phase.READY && Math.abs(getY() - (pad.y() + 1)) < 0.01);
    }

    public int fillOxidizer(int available) {
        if (ionPowered) return 0;
        if (hasInfiniteFuel() || level().isClientSide || flying() || available <= 0) return 0;
        int accepted = (int) Math.min(available, (oxidizerCapacity() * 4L - oxidizerUnits()) / 4);
        if (accepted > 0) {
            freight.activity();
            entityData.set(OXIDIZER, oxidizerUnits() + accepted * 4);
        }
        return accepted;
    }

    public int drainOxidizer(int requested) {
        if (hasInfiniteFuel() || level().isClientSide || flying() || requested <= 0) return 0;
        int drained = Math.min(requested, Math.max(0, oxidizerUnits() - (burnFraction == 0 ? 0 : 1)) / 4);
        entityData.set(OXIDIZER, oxidizerUnits() - drained * 4);
        return drained;
    }

    public int fillFuel(int available) {
        if (hasInfiniteFuel() || level().isClientSide || flying()) return 0;
        if (ionPowered) {
            int filled = ion.fill(Math.max(0, available), capacity());
            if (filled > 0) freight.activity();
            return filled;
        }
        int accepted = (int) Math.min(Math.max(0, available), (capacity() * 2L - fuelUnits()) / 2);
        if (accepted > 0) freight.activity();
        entityData.set(FUEL, (int) (fuelUnits() + accepted * 2L));
        return accepted;
    }

    public int drainFuel(int requested) {
        if (hasInfiniteFuel() || level().isClientSide || flying() || requested <= 0) return 0;
        if (ionPowered) return ion.drain(requested);
        int drained = (int) Math.min(requested, fuelMillibuckets());
        entityData.set(FUEL, (int) (fuelUnits() - drained * 2L));
        return drained;
    }

    @Override
    protected AABB makeBoundingBox() {
        return localBounds == null ? super.makeBoundingBox() : localBounds.move(position());
    }

    @Override
    public boolean isPickable() { return !isRemoved(); }

    @Override
    public boolean canBeCollidedWith() { return !isRemoved(); }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public void openCustomInventoryScreen(Player player) {
        if (player instanceof ServerPlayer && player.getVehicle() == this && player.isAlive()
                && !player.isSpectator() && !miningAsteroid() && accessible(player)) {
            player.openMenu(this);
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            player.openMenu(this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() instanceof Player player && !seats.isEmpty()) {
            player.startRiding(this);
        }
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        if (freight.active() || asteroidMission != null || getPassengers().size() >= seats.size()) return false;
        return itinerary == null || level() instanceof ServerLevel server
                && OrbitalFlights.get(server.getServer()).hasSeat(flightId(), passenger.getUUID());
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        int index = getPassengers().indexOf(passenger);
        if (index >= 0 && index < seats.size()) {
            Vec3 target = passengerPosition(position(), index, tilt(renderDirection()));
            move.accept(passenger, target.x, target.y, target.z);
            passenger.resetFallDistance();
        }
    }

    private static Quaternionf tilt(Vec3 direction) {
        return new Quaternionf().rotationTo(0, 1, 0, (float)direction.x, (float)direction.y, (float)direction.z);
    }

    /** Apply the same interpolated attitude to the hull and every occupied seat. */
    public Quaternionf renderRotation(float partialTick) {
        if (level().dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey())) {
            return tilt(SpaceTravelTrajectory.routeDirection(spaceTravelRoute().orElse(null),
                    level().getGameTime(), partialTick, spaceTravelProgress(partialTick), creativeEngine, spaceTravelDurationTicks()));
        }
        return guidedFlight() && flying() ? tilt(renderDirection()) : new Quaternionf();
    }

    public Vec3 renderSeatOffset(Entity passenger, float partialTick, Quaternionf rotation) {
        int index = getPassengers().indexOf(passenger);
        if (index < 0 || index >= seats.size()) return Vec3.ZERO;
        // Match LevelRenderer's interpolation, including the first frame after a transfer.
        Vec3 oldDelta = new Vec3(xOld - passenger.xOld, yOld - passenger.yOld, zOld - passenger.zOld);
        Vec3 delta = oldDelta.lerp(position().subtract(passenger.position()), partialTick);
        return passengerPosition(delta, index, rotation);
    }

    private Vec3 passengerPosition(Vec3 rocketPosition, int seatIndex, Quaternionf rotation) {
        if (seatIndex < 0 || seatIndex >= seats.size()) {
            return rocketPosition.add(0.0D, localBounds.maxY, 0.0D);
        }
        BlockPos seat = seats.get(seatIndex);
        // Rocket seats use a carpet-height model, so the passenger anchor is
        // the seat block's world position rather than one block above it.
        Vec3 seatCenter = new Vec3(seat.getX() + 0.5D, seat.getY(), seat.getZ() + 0.5D);
        Vec3 offset = seatCenter.subtract(renderCenter());
        Vector3f transformed = rotation.transform(offset.toVector3f());
        return rocketPosition.add(renderCenter().x + transformed.x(), renderCenter().y + transformed.y(),
                renderCenter().z + transformed.z());
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        Vec3 target = new Vec3(x, y, z);
        if (position().distanceToSqr(target) > 64.0D * 64.0D) {
            lerpTarget = target;
            lerpSteps = 0;
            setPos(x, y, z);
            setRot(yaw, pitch);
            return;
        }
        lerpTarget = target;
        lerpSteps = Math.max(1, steps);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) FreightTraffic.update(this, itinerary);
        if (level().isClientSide) {
            if (lerpSteps > 0) {
                Vec3 next = position().lerp(lerpTarget, 1.0 / lerpSteps--);
                setPos(next.x, next.y, next.z);
            }
            if (burning() && !ionPowered) {
                Vec3 center = renderCenter();
                Quaternionf rotation = new Quaternionf().rotationTo(
                        new Vector3f(0.0F, 1.0F, 0.0F),
                        new Vector3f((float) renderDirection().x, (float) renderDirection().y, (float) renderDirection().z)
                );
                Vector3f exhaust = rotation.transform(new Vector3f(0.0F, -1.0F, 0.0F));
                for (BlockPos engine : engines) {
                    Vec3 flamePosition = rotatedParticlePosition(engine, -0.1D, center, rotation);
                    Vec3 smokePosition = rotatedParticlePosition(engine, -0.2D, center, rotation);
                    level().addParticle(ParticleTypes.FLAME, flamePosition.x, flamePosition.y, flamePosition.z,
                            exhaust.x * 0.35D, exhaust.y * 0.35D, exhaust.z * 0.35D);
                    level().addParticle(ParticleTypes.SMOKE, smokePosition.x, smokePosition.y, smokePosition.z,
                            exhaust.x * 0.15D, exhaust.y * 0.15D, exhaust.z * 0.15D);
                    level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, smokePosition.x, smokePosition.y, smokePosition.z,
                            exhaust.x * 0.10D, exhaust.y * 0.10D, exhaust.z * 0.10D);
                }
            }
            return;
        }
        if (passengerTransferPhase != PassengerTransferPhase.NONE && !finishPassengerTransfer()) {
            return;
        }
        if (itinerary != null && level() instanceof ServerLevel server) {
            entityData.set(ORBIT_STAGE, guidanceStage);
            if (!OrbitalFlights.get(server.getServer()).update(this, itinerary)) {
                pauseIfEmpty();
                return;
            }
            // Pending transfer packets are transient. Retry a handoff interrupted by a server save.
            boolean inTransit = server.dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey());
            if (guidanceStage == 6 && !inTransit) {
                enterSpaceTravel();
                return;
            }
            if (guidanceStage == 7 && inTransit) {
                guidanceStage = 6;
                arriveAtPlanet();
                return;
            }
        }
        tickOxygen();
        if (!flying()) {
            freight.landed();
            if (freight.docking()) holdFlightChunk();
            else if (ticketChunk != null) releaseFlightChunk();
            return;
        }
        holdFlightChunk();
        if (satelliteFlightMode) {
            tickSatelliteDeploymentFlight();
            return;
        }
        if (satelliteReturnFreefall) {
            tickSatelliteReturnFreefall();
            return;
        }
        if (guidanceStage != 0 && guidanceTarget != null) {
            tickGuidedFlight();
            if (!isRemoved() && flying()) holdFlightChunk();
        } else {
            tickVerticalFlight();
        }
    }

    /** Converts an engine's local exhaust position into the rotated rocket space. */
    private Vec3 rotatedParticlePosition(BlockPos engine, double yOffset, Vec3 center, Quaternionf rotation) {
        Vec3 local = new Vec3(engine.getX() + 0.5D, engine.getY() + yOffset, engine.getZ() + 0.5D);
        Vec3 offset = local.subtract(center);
        Vector3f transformed = rotation.transform(new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
        return position().add(center.x + transformed.x(), center.y + transformed.y(), center.z + transformed.z());
    }

    private void tickGuidedFlight() {
        if (guidanceStage == 6) {
            tickSpaceTravel();
            return;
        }
        if (guidanceStage == 7) {
            beginArrival();
            return;
        }
        if (orbitalFlight() && (guidanceStage == 4 || guidanceStage == 5 || guidanceStage == STATION_APPROACH)
                && tickCount % 20 == 0 && level() instanceof ServerLevel destination) {
            if (guidanceStage == STATION_APPROACH) OrbitalFlights.prepare(destination, guidanceTarget, flightId());
            if (!dockIntact(destination)) {
                divertFlight(destination);
                return;
            }
        }
        if (guidanceStage == STATION_APPROACH) {
            tickStationApproach();
            return;
        }
        if (guidanceStage == 4) {
            tickGuidedFreefall();
            return;
        }
        if (guidanceStage == 5) {
            tickGuidedLanding();
            return;
        }
        if (guidanceStage == 1) {
            long used = availableFlightFuel();
            if (used <= 0) {
                guidanceStage = 0;
                entityData.set(GUIDED, false);
                tickVerticalFlight();
                return;
            }
            double nextY = RocketFlight.ascentY(launchY, guidanceLiftY, ++ascentTicks);
            double velocity = nextY - getY();
            if (ascentTicks >= RocketFlight.ASCENT_TICKS) {
                if (isInterplanetaryTarget(guidanceTarget)) {
                    spendFlightFuel(used);
                    entityData.set(BURNING, false);
                    setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
                    setPos(getX(), nextY, getZ());
                    setDeltaMovement(Vec3.ZERO);
                    resetFallDistance();
                    enterSpaceTravel();
                    return;
                }
                if (!usesSurfaceGuidance()) velocity = 0.0D;
                guidanceStage = 2;
            }
            spendFlightFuel(used);
            entityData.set(BURNING, true);
            setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
            setPos(getX(), nextY, getZ());
            setDeltaMovement(0.0D, velocity, 0.0D);
            resetFallDistance();
            hasImpulse = true;
            return;
        }

        Vec3 target = guidedTarget();
        Vec3 remaining = target.subtract(position());
        double distance = remaining.length();
        double horizontalDistance = Math.sqrt(remaining.x * remaining.x + remaining.z * remaining.z);
        boolean surfaceGuidance = usesSurfaceGuidance();
        boolean targetAtOrBelowCurrentHeight = remaining.y <= 0.0D;
        if (freight.active() && itinerary != null && horizontalDistance <= 0.75D && level() instanceof ServerLevel server
                && !clearForApproach(server)) return;
        if (surfaceGuidance && targetAtOrBelowCurrentHeight && horizontalDistance <= 0.75D) {
            if (remaining.y < -0.75D) {
                setPos(target.x, getY(), target.z);
                beginGuidedFreefall(0);
                tickGuidedFreefall();
            } else {
                finishGuidedFlight(target);
            }
            return;
        }
        if (distance <= 0.75D) {
            finishGuidedFlight(target);
            return;
        }
        long used = availableFlightFuel();
        if (used <= 0) {
            guidanceStage = 0;
            entityData.set(GUIDED, false);
            tickVerticalFlight();
            return;
        }

        if (creativeEngine && surfaceGuidance && targetAtOrBelowCurrentHeight) {
            // Cruise above terrain. Move only as far as the target, never send a light-speed velocity.
            double fraction = Math.min(1, cruiseMetresPerTick / horizontalDistance);
            spendFlightFuel(used);
            entityData.set(BURNING, true);
            setOrientation(new Vec3(remaining.x, 0, remaining.z).normalize());
            setPos(getX() + remaining.x * fraction, getY(), getZ() + remaining.z * fraction);
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            hasImpulse = true;
            return;
        }

        Vec3 desired = surfaceGuidance && horizontalDistance > 0.75D
                ? surfaceAscentDirection(remaining)
                : remaining.normalize();
        Vec3 current = getDeltaMovement().lengthSqr() > 1.0E-6D
                ? getDeltaMovement().normalize()
                : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 direction = current.lerp(desired, 0.035D).normalize();
        double speedCap = speedScale() * (isInterplanetaryTarget(guidanceTarget) ? INTERPLANETARY_SPEED_CAP : 0.8D);
        double speed = Math.min(speedCap, creativeEngine ? cruiseMetresPerTick : Math.max(speedScale() * 0.25D, getDeltaMovement().length() + speedScale() * speedScale() * 0.01D));
        Vec3 velocity = direction.scale(Math.min(speed, distance));
        spendFlightFuel(used);
        entityData.set(BURNING, true);
        setOrientation(direction);
        setPos(position().add(velocity));
        setDeltaMovement(velocity);
        resetFallDistance();
        hasImpulse = true;
    }

    private void tickOxygen() {
        if (!sealedSpace.hasProtectedSeat()) {
            oxygenSaturation = 0;
            oxygenTicksUntilDrain = 0;
            oxygenSuitRefillTicks = 0;
            return;
        }
        List<Player> occupants = protectedPassengers();
        if (occupants.isEmpty()) {
            return;
        }
        boolean shouldRefillSuits = readyForSuitRefill();
        if (!SpaceBaseEnvironment.isVacuum(level())) {
            if (shouldRefillSuits) {
                refillSuits(occupants);
            }
            return;
        }
        OxygenSystem.TickResult result = OxygenSystem.tick(
                oxygenSaturation,
                oxygenTicksUntilDrain,
                OxygenSystem.MAX_SATURATION,
                new OxygenSystem.OxygenSource() {
                    @Override
                    public int available() {
                        return availableOxygen();
                    }

                    @Override
                    public int drain(int amount) {
                        return drainOxygen(amount);
                    }
                }
        );
        oxygenSaturation = result.saturation();
        oxygenTicksUntilDrain = result.ticksUntilDrain();
        if (shouldRefillSuits) {
            refillSuits(occupants);
        }
    }

    private List<Player> protectedPassengers() {
        if (!sealedSpace.hasProtectedSeat()) {
            return List.of();
        }
        List<Player> occupants = new ArrayList<>();
        List<Entity> passengers = getPassengers();
        for (int index = 0; index < passengers.size() && index < seats.size(); index++) {
            if (passengers.get(index) instanceof Player player
                    && sealedSpace.protectedSeats().contains(seats.get(index))) {
                occupants.add(player);
            }
        }
        return occupants;
    }

    private boolean readyForSuitRefill() {
        if (oxygenSuitRefillTicks <= 0) {
            oxygenSuitRefillTicks = OxygenSystem.TICKS_PER_SATURATION_USE - 1;
            return true;
        }
        oxygenSuitRefillTicks--;
        return false;
    }

    private void refillSuits(List<Player> occupants) {
        OxygenSystem.OxygenSource source = new OxygenSystem.OxygenSource() {
            @Override
            public int available() {
                return availableOxygen();
            }

            @Override
            public int drain(int amount) {
                return drainOxygen(amount);
            }
        };
        for (Player player : occupants) {
            SpaceSuitSystem.refillFrom(player, source, OxygenSystem.OXYGEN_MB_PER_SATURATION);
        }
    }

    private int availableOxygen() {
        net.minecraft.world.level.material.Fluid oxygen = NFContent.OXYGEN_GAS.fluid().get();
        long total = 0L;
        for (FluidTankGroup group : fluidTankGroups) {
            if (group.fluid.is(oxygen)) {
                total = Math.min(Integer.MAX_VALUE, total + group.fluid.getAmount());
            }
        }
        return (int) total;
    }

    private int drainOxygen(int amount) {
        if (amount <= 0) {
            return 0;
        }
        net.minecraft.world.level.material.Fluid oxygen = NFContent.OXYGEN_GAS.fluid().get();
        int remaining = amount;
        for (FluidTankGroup group : fluidTankGroups) {
            if (!group.fluid.is(oxygen)) {
                continue;
            }
            int before = remaining;
            int drained = Math.min(remaining, group.fluid.getAmount());
            if (drained > 0) {
                group.drain(new FluidStack(oxygen, drained), drained);
                remaining -= drained;
                if (remaining != before) {
                    updateFluidTankPartData(group);
                }
            }
            if (remaining <= 0) {
                break;
            }
        }
        return amount - remaining;
    }

    private long burnCost() {
        return (long) Math.max(1, ionPowered ? engineCount() : weightBlocks()) * localGravity();
    }

    private long availableFlightFuel() {
        long cost = burnCost();
        if (ionPowered) return canThrust() ? cost : 0;
        if (hasInfiniteFuel()) return cost;
        long units = freight.forced ? oxidizerUnits() : Math.min(fuelUnits(), oxidizerUnits());
        return Math.clamp(units * RocketGravity.EARTH - burnFraction, 0L, cost);
    }

    private void spendFlightFuel(long used) {
        if (used <= 0) return;
        if (ionPowered) {
            ion.burn(engineCount(), freight, hasInfiniteFuel(), localGravity());
            return;
        }
        if (hasInfiniteFuel()) return;
        long total = burnFraction + used;
        int debited = (int) (total / RocketGravity.EARTH);
        burnFraction = (int) (total % RocketGravity.EARTH);
        entityData.set(FUEL, (int) Math.max(0, fuelUnits() - debited));
        entityData.set(OXIDIZER, oxidizerUnits() - debited);
    }

    private boolean usesSurfaceGuidance() {
        return level().dimension() == Level.OVERWORLD
                || level().dimension().equals(DynamicPlanetDimensionManager.moonDimensionKey())
                || level() instanceof ServerLevel server && server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator;
    }

    private boolean isInterplanetaryTarget(GlobalPos target) {
        return target != null
                && (itinerary != null || !target.dimension().equals(level().dimension()))
                && spaceTravelRoute().filter(route -> route.destination().dimension().equals(target.dimension())).isPresent();
    }

    private void enterSpaceTravel() {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        ServerLevel travelLevel = DynamicPlanetDimensionManager.ensureSpaceTravelLevel(server.getServer());
        if (travelLevel == null) {
            guidanceStage = 0;
            entityData.set(GUIDED, false);
            return;
        }
        Vec3 staging = itinerary != null ? itinerary.staging() : new Vec3(0.5D, SPACE_TRAVEL_STAGING_Y, 0.5D);
        travelLevel.getChunkAt(BlockPos.containing(staging));
        if (orbitalFlight()) OrbitScenes.depart(this);
        guidanceStage = 6;
        entityData.set(SPACE_TRAVEL_TICKS, 0);
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        entityData.set(BURNING, false);
        RocketEntity rocket = changeDimensionSeparately(new DimensionTransition(
                travelLevel,
                staging,
                Vec3.ZERO,
                getYRot(),
                getXRot(),
                DimensionTransition.DO_NOTHING
        ));
        if (rocket == null && passengerTransferPhase == PassengerTransferPhase.NONE) cancelSpaceTravel();
    }

    private void tickSpaceTravel() {
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        setOrientation(SpaceTravelTrajectory.routeDirection(
                spaceTravelRoute().orElse(null),
                level().getGameTime(),
                0.0F, spaceTravelProgress(0), creativeEngine, spaceTravelDurationTicks()
        ));
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        int currentTick = spaceTravelTicks();
        if (orbitalFlight()) {
            if (retryApproach > 0 && --retryApproach > 0) return;
            if (waitingForDock) {
                arriveAtPlanet();
                return;
            }
            double left = routeMetres > 0 ? (routeMetres - travelledMetres) / transitStep() : spaceTravelDurationTicks() - currentTick;
            // An ion approach can outlast the 120-tick destination ticket.
            int lead = arrivingInOrbit() && !freight.active() ? stationSceneTicks() : 100;
            if (left <= lead && (!preparedArrival || currentTick % 80 == 0) && level() instanceof ServerLevel source) {
                ServerLevel destination = OrbitDimensions.ensure(source.getServer(), guidanceTarget.dimension());
                if (destination != null) {
                    OrbitalFlights.prepare(destination, guidanceTarget, flightId());
                    if (!preparedArrival && arrivingInOrbit()) OrbitScenes.prepare(this, destination, guidanceTarget.pos(), true);
                    preparedArrival = true;
                }
            }
        }
        boolean engineWindow = currentTick < SPACE_ENGINE_BURN_TICKS;
        long used = engineWindow ? availableFlightFuel() : 0L;
        if (used > 0L) {
            spendFlightFuel(used);
        }
        entityData.set(BURNING, used > 0L);
        if (creativeEngine && routeMetres > 0) {
            // Keep distance and elapsed burn ticks independent when speed changes in flight.
            travelledMetres = Math.min(routeMetres, travelledMetres + transitStep());
            if (routeMetres - travelledMetres <= Math.ulp(routeMetres) * MIN_SPACE_TRAVEL_DURATION_TICKS) {
                travelledMetres = routeMetres;
            }
            updateCruiseEta();
            entityData.set(CRUISE_PROGRESS, routeMetres > 0 ? (float) (travelledMetres / routeMetres) : 1F);
            if (currentTick < Integer.MAX_VALUE) entityData.set(SPACE_TRAVEL_TICKS, currentTick + 1);
            if (travelledMetres >= routeMetres) arriveAtPlanet();
            return;
        }
        int nextTick = Math.min(spaceTravelDurationTicks(), currentTick + 1);
        entityData.set(SPACE_TRAVEL_TICKS, nextTick);
        if (creativeEngine) entityData.set(CRUISE_PROGRESS, (float) nextTick / spaceTravelDurationTicks());
        if (nextTick >= spaceTravelDurationTicks()) {
            arriveAtPlanet();
        }
    }

    private void announceFlight(String path) {
        for (var passenger : getPassengers()) {
            if (passenger instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("message.orionstech.rocket." + path), true);
            }
        }
    }

    private boolean dockIntact(ServerLevel destination) {
        if (itinerary.emergency()) return true;
        BlockPos anchor = itinerary.target().pos();
        if (itinerary.returning()) {
            if (itinerary.homePad()) {
                var pad = RocketStructure.findPad(destination, anchor, true).pad();
                return pad != null && pad.center().equals(anchor);
            }
            return arrivingInOrbit() ? OrbitalStations.validPlatform(destination, anchor)
                    : !destination.getBlockState(anchor).isAir();
        }
        if (itinerary.building()) return !stationBuilt || OrbitalStations.validPlatform(destination, anchor);
        if (itinerary.station()) {
            return itinerary.target().equals(RocketLinkerItem.resolveFlightTarget(destination, freight.active() ? freight.route : linker).position());
        }
        return !arrivingInOrbit() || OrbitalStations.validPlatform(destination, anchor);
    }

    boolean canReturnHome(Player player) {
        return !player.isSpectator() && hasPassenger(player) && !isRemoved() && !transferPending()
                && itinerary != null && !itinerary.returning() && guidanceStage() == 6
                && level().dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey());
    }

    boolean requestReturnHome(Player player) {
        if (!(level() instanceof ServerLevel current) || !canReturnHome(player)) return false;
        divertFlight(current, true);
        return true;
    }

    private void divertFlight(ServerLevel current) {
        divertFlight(current, false);
    }

    private void divertFlight(ServerLevel current, boolean requested) {
        // Reverse the route at the current position. An occupied dock is at progress 1.
        double progress = routeMetres > 0 ? travelledMetres / routeMetres
                : (double) spaceTravelTicks() / spaceTravelDurationTicks();
        var server = current.getServer();
        var from = itinerary.target().dimension();
        OrbitalFlights.get(server).release(flightId());
        if (itinerary.building() && !stationBuilt) OrbitalStations.cancel(server, flightId());
        boolean emergency = itinerary.returning() || OrbitDimensions.ensure(server, itinerary.home().dimension()) == null;
        GlobalPos to = itinerary.home();
        if (emergency) {
            var surface = OrbitDimensions.nearestSurface(server, from);
            to = GlobalPos.of(surface.dimension(), surface.getSharedSpawnPos());
        }
        OrbitScenes.finish(this);
        itinerary(itinerary.divert(to, emergency));
        guidanceTarget = to;
        waitingForDock = preparedArrival = stationBuilt = false;
        retryApproach = 0;
        configureCourse(current, PlanetaryTravelRoute.resolve(server, from, to.dimension()).orElse(null));
        if (requested && !emergency) {
            double reverse = 1.0 - Math.clamp(progress, 0.0, 1.0);
            if (routeMetres > 0) {
                travelledMetres = routeMetres * reverse;
                updateCruiseEta();
            } else {
                entityData.set(SPACE_TRAVEL_TICKS, (int) Math.floor(reverse * spaceTravelDurationTicks()));
            }
            if (creativeEngine) entityData.set(CRUISE_PROGRESS, (float) reverse);
        }
        announceFlight(emergency ? "emergency" : requested ? "return_requested" : "returning");
        if (current.dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey())) {
            guidanceStage = 6;
        } else {
            guidanceStage = 1;
            beginAscent();
            guidanceLiftY = getY() + HANDOFF_HEIGHT;
            setDeltaMovement(Vec3.ZERO);
            entityData.set(PHASE, RocketFlight.Phase.ASCENDING.ordinal());
        }
    }

    private boolean clearForApproach(ServerLevel destination) {
        UUID id = flightId();
        var dock = itinerary.target();
        var registry = OrbitalFlights.get(destination.getServer());
        OrbitalFlights.prepare(destination, dock, id);
        // Reserve on arrival, never when starting or preloading a flight.
        boolean first = registry.claim(id, dock);
        boolean loaded = destination.areEntitiesLoaded(new ChunkPos(dock.pos()).toLong())
                && destination.isPositionEntityTicking(dock.pos());
        if (loaded && !dockIntact(destination)) {
            divertFlight((ServerLevel) level());
            return false;
        }
        if (!loaded || !first || OrbitalStations.occupied(destination, dock.pos(), this)) {
            if (!waitingForDock && loaded) announceFlight("waiting");
            waitingForDock = true;
            retryApproach = loaded ? 10 : 2;
            return false;
        }
        if (waitingForDock && arrivingInOrbit()) OrbitScenes.prepare(this, destination, dock.pos(), true);
        waitingForDock = false;
        return true;
    }

    private void arriveAtPlanet() {
        if (!(level() instanceof ServerLevel server) || guidanceTarget == null) {
            return;
        }
        PlanetaryTravelRoute route = spaceTravelRoute().orElse(null);
        if (route == null) {
            if (guidanceTarget.dimension().equals(DynamicPlanetDimensionManager.moonDimensionKey())) {
                route = PlanetaryTravelRoute.legacyEarthToMoon();
            } else if (guidanceTarget.dimension().equals(Level.OVERWORLD)) {
                route = PlanetaryTravelRoute.legacyMoonToEarth();
            }
            if (route != null) setSpaceTravelRoute(route);
        }
        // A loaded destination is authoritative. This also repairs older saved
        // rockets whose route metadata predates interplanetary travel.
        ServerLevel destination = server.getServer().getLevel(guidanceTarget.dimension());
        if (destination == null && route != null) {
            destination = route.ensureDestinationLevel(server.getServer());
        }
        if (destination == null) {
            if (orbitalFlight()) divertFlight(server);
            else cancelSpaceTravel();
            return;
        }
        if (orbitalFlight() && !clearForApproach(destination)) return;
        int targetX = guidanceTarget.pos().getX();
        int targetZ = guidanceTarget.pos().getZ();
        int groundY = arrivingInOrbit() || (orbitalFlight() && !itinerary.emergency() && (itinerary.station() || itinerary.returning()))
                ? guidanceTarget.pos().getY() : findLandingGroundY(destination, targetX, targetZ);
        guidanceTarget = GlobalPos.of(destination.dimension(), new BlockPos(targetX, groundY, targetZ));
        Vec3 target = guidedTarget();
        Vec3 entry;
        if (arrivingInOrbit()) {
            Vec3 offset = stationApproachOffset(0);
            setOrientation(new Vec3(-offset.x, 0, -offset.z).normalize());
            entry = target.add(offset);
        } else {
            entry = new Vec3(target.x, planetTransferStagingY(destination), target.z);
        }
        if (orbitalFlight()) OrbitScenes.arrive(this);
        guidanceStage = 7;
        entityData.set(BURNING, false);
        RocketEntity rocket = changeDimensionSeparately(new DimensionTransition(
                destination,
                entry,
                Vec3.ZERO,
                getYRot(),
                getXRot(),
                DimensionTransition.DO_NOTHING
        ));
        if (rocket == null && passengerTransferPhase == PassengerTransferPhase.NONE) {
            cancelSpaceTravel();
        }
    }

    private double planetTransferStagingY(ServerLevel destination) {
        return INTERPLANETARY_ENTRY_Y;
    }

    private void closePassengerMenus() {
        for (Entity passenger : getPassengers()) {
            if (passenger instanceof ServerPlayer player && player.containerMenu instanceof RocketMenu) {
                player.closeContainer();
            }
        }
    }

    /**
     * Splits a cross-dimension ride into independent transitions. The client
     * must first acknowledge its replacement world, then the rocket is spawned
     * there, and only after it has been tracked for a short period is the ride
     * restored. Sending the rocket in the same tick as the player made the
     * spawn and passenger packets race each other during dimension changes.
     */
    private RocketEntity changeDimensionSeparately(DimensionTransition transition) {
        if (!(level() instanceof ServerLevel source)) {
            Entity moved = changeDimension(transition);
            return moved instanceof RocketEntity rocket ? rocket : null;
        }
        List<Entity> passengers = List.copyOf(getPassengers());
        List<ServerPlayer> players = passengers.stream()
                .filter(ServerPlayer.class::isInstance)
                .map(ServerPlayer.class::cast)
                .toList();
        if (players.isEmpty()) {
            for (Entity passenger : passengers) passenger.stopRiding();
            return moveRocketToDimension(transition);
        }

        closePassengerMenus();
        Map<UUID, PassengerOrigin> origins = new LinkedHashMap<>();
        for (Entity passenger : passengers) {
            if (passenger instanceof ServerPlayer player) {
                origins.put(player.getUUID(), new PassengerOrigin(
                        source.dimension(), player.position(), player.getYRot(), player.getXRot(), player.isNoGravity()
                ));
            }
            passenger.stopRiding();
        }

        for (int index = 0; index < players.size(); index++) {
            ServerPlayer player = players.get(index);
            Entity movedPassenger = player.changeDimension(new DimensionTransition(
                    transition.newLevel(),
                    passengerTransferPosition(transition.pos(), index),
                    Vec3.ZERO,
                    player.getYRot(),
                    player.getXRot(),
                    DimensionTransition.DO_NOTHING
            ));
            if (!(movedPassenger instanceof ServerPlayer movedPlayer)) {
                returnPassengersToSource(source, origins);
                return null;
            }
            movedPlayer.setNoGravity(true);
            movedPlayer.setDeltaMovement(Vec3.ZERO);
            movedPlayer.resetFallDistance();
        }

        pendingPassengerIds.clear();
        pendingPassengerIds.addAll(origins.keySet());
        pendingPassengerOrigins.clear();
        pendingPassengerOrigins.putAll(origins);
        clientReadyPassengerIds.clear();
        pendingPassengerDestination = transition.newLevel().dimension();
        pendingRocketTransferPosition = transition.pos();
        pendingRocketTransferYaw = transition.yRot();
        pendingRocketTransferPitch = transition.xRot();
        pendingPassengerWorldWaitTicks = 0;
        pendingPassengersMounted = false;
        passengerTransferPhase = PassengerTransferPhase.WAITING_FOR_PASSENGER_WORLD;
        return null;
    }

    private RocketEntity moveRocketToDimension(DimensionTransition transition) {
        releaseFlightChunk();
        Entity moved = changeDimension(transition);
        if (moved instanceof RocketEntity rocket) {
            rocket.finishDimensionTransfer();
            return rocket;
        }
        if (!isRemoved()) holdFlightChunk();
        return null;
    }

    private void finishDimensionTransfer() {
        if (itinerary != null && level() instanceof ServerLevel server) {
            OrbitalFlights.get(server.getServer()).update(this, itinerary);
        }
        entityData.set(BURNING, false);
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        if (guidanceStage == 6) {
            entityData.set(GUIDED, true);
            entityData.set(SPACE_TRAVEL_TICKS, 0);
            setOrientation(SpaceTravelTrajectory.routeDirection(
                    spaceTravelRoute().orElse(null),
                    level().getGameTime(),
                    0.0F, spaceTravelProgress(0), creativeEngine, spaceTravelDurationTicks()
            ));
        } else if (guidanceStage == 7) {
            entityData.set(GUIDED, true);
            entityData.set(SPACE_TRAVEL_TICKS, spaceTravelDurationTicks());
        }
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        holdFlightChunk();
    }

    private Vec3 passengerTransferPosition(Vec3 rocketPosition, int seatIndex) {
        return passengerPosition(rocketPosition, seatIndex, tilt(renderDirection()));
    }

    private boolean finishPassengerTransfer() {
        if (!(level() instanceof ServerLevel server)) return false;
        // A lost client acknowledgement must not indefinitely freeze all other passengers.
        if (passengerTransferPhase != PassengerTransferPhase.WAITING_FOR_PASSENGER_WORLD
                && ++pendingPassengerWorldWaitTicks > PASSENGER_WORLD_TIMEOUT_TICKS) {
            for (var player : pendingPlayers(server)) {
                if (player.getVehicle() != this) player.startRiding(this, true);
                restorePassengerGravity(player);
                player.connection.send(new ClientboundSetPassengersPacket(this));
            }
            clearPendingPassengerTransfer();
            return true;
        }
        return switch (passengerTransferPhase) {
            case NONE -> true;
            case WAITING_FOR_PASSENGER_WORLD -> waitForPassengerWorld(server);
            case WAITING_FOR_ROCKET_TRACKING -> waitForRocketTracking(server);
            case WAITING_FOR_MOUNT_CONFIRMATION -> waitForMountConfirmation(server);
        };
    }

    private boolean waitForPassengerWorld(ServerLevel source) {
        ServerLevel destination = pendingPassengerDestination == null
                ? null
                : source.getServer().getLevel(pendingPassengerDestination);
        if (destination == null || ++pendingPassengerWorldWaitTicks > PASSENGER_WORLD_TIMEOUT_TICKS) {
            abortPassengerTransfer(source);
            return false;
        }
        List<ServerPlayer> players = pendingPlayers(destination);
        if (players.isEmpty()) {
            movePendingRocket(destination, source);
            return false;
        }

        boolean allClientsReady = true;
        boolean allDimensionChangesAcknowledged = true;
        for (ServerPlayer player : players) {
            if (!clientReadyPassengerIds.contains(player.getUUID())) {
                SpaceNetwork.sendRocketPassengerWorldSync(player, this, destination);
            }
            allClientsReady &= clientReadyPassengerIds.contains(player.getUUID());
            allDimensionChangesAcknowledged &= !player.isChangingDimension();
        }
        if (!allClientsReady || !allDimensionChangesAcknowledged) {
            return false;
        }
        movePendingRocket(destination, source);
        return false;
    }

    private void movePendingRocket(ServerLevel destination, ServerLevel source) {
        RocketEntity rocket = moveRocketToDimension(new DimensionTransition(
                destination,
                pendingRocketTransferPosition,
                Vec3.ZERO,
                pendingRocketTransferYaw,
                pendingRocketTransferPitch,
                DimensionTransition.DO_NOTHING
        ));
        if (rocket == null) {
            abortPassengerTransfer(source);
            return;
        }
        rocket.acceptPendingPassengers(this);
    }

    private void acceptPendingPassengers(RocketEntity source) {
        pendingPassengerIds.clear();
        pendingPassengerIds.addAll(source.pendingPassengerIds);
        pendingPassengerOrigins.clear();
        pendingPassengerOrigins.putAll(source.pendingPassengerOrigins);
        clientReadyPassengerIds.clear();
        pendingPassengerDestination = null;
        pendingPassengerWorldWaitTicks = 0;
        pendingPassengersMounted = false;
        passengerTransferPhase = PassengerTransferPhase.WAITING_FOR_ROCKET_TRACKING;
    }

    private boolean waitForRocketTracking(ServerLevel server) {
        List<ServerPlayer> players = pendingPlayers(server);
        if (players.isEmpty()) {
            clearPendingPassengerTransfer();
            return true;
        }

        boolean allClientsReady = true;
        boolean allDimensionChangesAcknowledged = true;
        for (ServerPlayer player : players) {
            SpaceNetwork.sendRocketPassengerSync(player, this, false);
            allClientsReady &= clientReadyPassengerIds.contains(player.getUUID());
            allDimensionChangesAcknowledged &= !player.isChangingDimension();
        }
        if (!allClientsReady || !allDimensionChangesAcknowledged) {
            return false;
        }

        for (ServerPlayer player : players) {
            if (player.getVehicle() != this) {
                player.stopRiding();
                if (!player.startRiding(this, true)) return false;
            }
            restorePassengerGravity(player);
            player.connection.send(new ClientboundSetPassengersPacket(this));
        }
        pendingPassengersMounted = true;
        clientReadyPassengerIds.clear();
        passengerTransferPhase = PassengerTransferPhase.WAITING_FOR_MOUNT_CONFIRMATION;
        return false;
    }

    private boolean waitForMountConfirmation(ServerLevel server) {
        List<ServerPlayer> players = pendingPlayers(server);
        if (players.isEmpty()) {
            clearPendingPassengerTransfer();
            return true;
        }

        boolean allClientsReady = true;
        boolean allDimensionChangesAcknowledged = true;
        for (ServerPlayer player : players) {
            if (player.getVehicle() != this) {
                pendingPassengersMounted = false;
                clientReadyPassengerIds.clear();
                passengerTransferPhase = PassengerTransferPhase.WAITING_FOR_ROCKET_TRACKING;
                return false;
            }
            SpaceNetwork.sendRocketPassengerSync(player, this, true);
            allClientsReady &= clientReadyPassengerIds.contains(player.getUUID());
            allDimensionChangesAcknowledged &= !player.isChangingDimension();
        }
        if (!allClientsReady || !allDimensionChangesAcknowledged) {
            return false;
        }
        clearPendingPassengerTransfer();
        return true;
    }

    private List<ServerPlayer> pendingPlayers(ServerLevel expectedLevel) {
        List<ServerPlayer> players = new ArrayList<>(pendingPassengerIds.size());
        pendingPassengerIds.removeIf(playerId -> {
            ServerPlayer player = expectedLevel.getServer().getPlayerList().getPlayer(playerId);
            if (player == null) {
                pendingPassengerOrigins.remove(playerId);
                clientReadyPassengerIds.remove(playerId);
                return true;
            }
            if (player.level() != expectedLevel) {
                restorePassengerGravity(player);
                clientReadyPassengerIds.remove(playerId);
                return true;
            }
            players.add(player);
            return false;
        });
        return players;
    }

    private void abortPassengerTransfer(ServerLevel source) {
        returnPassengersToSource(source, pendingPassengerOrigins);
        clearPendingPassengerTransfer();
    }

    private void returnPassengersToSource(ServerLevel source, Map<UUID, PassengerOrigin> origins) {
        for (Map.Entry<UUID, PassengerOrigin> entry : origins.entrySet()) {
            ServerPlayer player = source.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null) continue;
            PassengerOrigin origin = entry.getValue();
            if (player.level() != source) {
                player.changeDimension(new DimensionTransition(
                        source, origin.position(), Vec3.ZERO, origin.yaw(), origin.pitch(), DimensionTransition.DO_NOTHING
                ));
            }
            player.setNoGravity(origin.noGravity());
            player.resetFallDistance();
        }
        for (UUID playerId : origins.keySet()) {
            ServerPlayer player = source.getServer().getPlayerList().getPlayer(playerId);
            if (player != null && player.level() == source && player.getVehicle() != this) {
                player.startRiding(this, true);
            }
        }
    }

    private void restorePassengerGravity(ServerPlayer player) {
        PassengerOrigin origin = pendingPassengerOrigins.remove(player.getUUID());
        if (origin != null) player.setNoGravity(origin.noGravity());
        player.resetFallDistance();
    }

    private void clearPendingPassengerTransfer() {
        pendingPassengerIds.clear();
        pendingPassengerOrigins.clear();
        clientReadyPassengerIds.clear();
        pendingPassengerWorldWaitTicks = 0;
        pendingPassengersMounted = false;
        passengerTransferPhase = PassengerTransferPhase.NONE;
        pendingPassengerDestination = null;
        pendingRocketTransferPosition = Vec3.ZERO;
        pendingRocketTransferYaw = 0.0F;
        pendingRocketTransferPitch = 0.0F;
    }

    /** Offset from the dock, shared by the virtual station and the physical dimension transfer. */
    public Vec3 stationApproachOffset(double extraDistance) {
        var route = spaceTravelRoute().orElse(null);
        Vec3 heading = SpaceTravelTrajectory.routeDirection(route, level().getGameTime(), 0, 1, creativeEngine, spaceTravelDurationTicks());
        Vec3 forward = heading.horizontalDistanceSqr() < 1.0e-12 ? new Vec3(0, 0, 1)
                : new Vec3(heading.x, 0, heading.z).normalize();
        return forward.scale(-APPROACH_DISTANCE - extraDistance).add(0, GUIDED_LANDING_START_HEIGHT, 0);
    }

    private double surfaceEntrySpeed() {
        return speedScale() * INTERPLANETARY_SPEED_CAP;
    }

    private static long freefallTicks(double distance, double velocity) {
        double finalSpeed = Math.sqrt(velocity * velocity + 2 * RocketFlight.GRAVITY * Math.max(0, distance));
        return (long)Math.ceil((finalSpeed - velocity) / RocketFlight.GRAVITY);
    }

    private void beginArrival() {
        if (arrivingInOrbit()) {
            guidanceStage = STATION_APPROACH;
            stationTurnTicks = 0;
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
        } else {
            setPos(getX(), INTERPLANETARY_ENTRY_Y, getZ());
            beginGuidedFreefall(surfaceEntrySpeed());
        }
        holdFlightChunk();
        hasImpulse = true;
    }

    private void tickStationApproach() {
        // Fly level to the pad. Only rotate once the last movement packet has settled.
        Vec3 target = guidedTarget();
        Vec3 delta = new Vec3(target.x - getX(), 0, target.z - getZ());
        double distance = delta.length();
        if (distance < 1.0e-5) {
            setPos(target.x, getY(), target.z);
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            entityData.set(BURNING, false);
            if (++stationTurnTicks <= STATION_HOVER_TICKS) return;
            int turning = stationTurnTicks - STATION_HOVER_TICKS;
            if (turning > STATION_TURN_TICKS) {
                beginGuidedLanding(target);
                return;
            }
            double t = (double) turning / STATION_TURN_TICKS;
            double pitch = Math.PI * 0.5 * t * t * (3 - 2 * t);
            Vec3 heading = renderDirection();
            Vec3 forward = new Vec3(heading.x, 0, heading.z).normalize();
            setOrientation(forward.scale(Math.cos(pitch)).add(0, Math.sin(pitch), 0));
            hasImpulse = true;
            return;
        }
        if (ionPowered) {
            long burn = availableFlightFuel();
            if (burn == 0) {
                beginGuidedFreefall(0);
                return;
            }
            spendFlightFuel(burn);
            entityData.set(BURNING, true);
        }
        Vec3 forward = delta.scale(1 / distance);
        double speed = speedScale() * INTERPLANETARY_SPEED_CAP * Math.sqrt(Math.min(1, distance / BRAKING_DISTANCE));
        Vec3 step = forward.scale(Math.min(speed, distance));
        setOrientation(forward);
        setPos(position().add(step));
        setDeltaMovement(step);
        resetFallDistance();
        hasImpulse = true;
    }

    public void confirmPassengerClientReady(ServerPlayer player, boolean serverMounted) {
        if (!level().isClientSide && player.level() == level()
                && pendingPassengerIds.contains(player.getUUID())
                && (passengerTransferPhase == PassengerTransferPhase.WAITING_FOR_ROCKET_TRACKING
                    || passengerTransferPhase == PassengerTransferPhase.WAITING_FOR_MOUNT_CONFIRMATION)
                && serverMounted == pendingPassengersMounted) {
            clientReadyPassengerIds.add(player.getUUID());
        }
    }

    public void confirmPassengerWorldReady(ServerPlayer player, ResourceLocation destination) {
        if (!level().isClientSide
                && passengerTransferPhase == PassengerTransferPhase.WAITING_FOR_PASSENGER_WORLD
                && pendingPassengerDestination != null
                && pendingPassengerDestination.location().equals(destination)
                && player.level().dimension().location().equals(destination)
                && pendingPassengerIds.contains(player.getUUID())) {
            clientReadyPassengerIds.add(player.getUUID());
        }
    }

    private void cancelSpaceTravel() {
        finishItinerary();
        guidanceStage = 0;
        guidanceTarget = null;
        guidanceLandingDistance = 0.0D;
        entityData.set(GUIDED, false);
        entityData.set(BURNING, false);
        entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
        freight.landed();
        entityData.set(SPACE_TRAVEL_TICKS, 0);
        entityData.set(SPACE_TRAVEL_DURATION, DEFAULT_SPACE_TRAVEL_DURATION_TICKS);
        setSpaceTravelRoute(null);
        entityData.set(CRUISE_ETA_SECONDS, -1L);
        setDeltaMovement(Vec3.ZERO);
        releaseFlightChunk();
    }

    private int findLandingGroundY(ServerLevel destination, int targetX, int targetZ) {
        Vec3 center = localBounds.getCenter();
        int baseX = (int) Math.floor(targetX + 0.5D - center.x);
        int baseZ = (int) Math.floor(targetZ + 0.5D - center.z);
        int landingBaseY = destination.getMinBuildHeight() + 1;
        for (Map.Entry<BlockPos, int[]> entry : columns.entrySet()) {
            int x = baseX + entry.getKey().getX();
            int z = baseZ + entry.getKey().getZ();
            destination.getChunk(x >> 4, z >> 4);
            int firstFreeY = destination.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            landingBaseY = Math.max(landingBaseY, firstFreeY - entry.getValue()[0]);
        }
        return landingBaseY - 1;
    }

    private static Vec3 surfaceAscentDirection(Vec3 remaining) {
        Vec3 horizontal = new Vec3(remaining.x, 0.0D, remaining.z).normalize();
        return horizontal.scale(SURFACE_GUIDANCE_HORIZONTAL_TILT)
                .add(0.0D, SURFACE_GUIDANCE_VERTICAL_TILT, 0.0D);
    }

    private void beginGuidedFreefall(double downwardSpeed) {
        guidanceStage = 4;
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        entityData.set(BURNING, false);
        setDeltaMovement(0, -downwardSpeed, 0);
        resetFallDistance();
    }

    private void tickGuidedFreefall() {
        Vec3 target = guidedTarget();
        double velocity = getDeltaMovement().y - RocketFlight.GRAVITY;
        double nextY = getY() + velocity;
        entityData.set(BURNING, false);
        if (usesSurfaceGuidance()) easeOrientationUpright();
        double landingStartY = target.y + GUIDED_LANDING_START_HEIGHT;
        if (nextY <= landingStartY && canThrust()) {
            setPos(getX(), landingStartY, getZ());
            beginGuidedLanding(target);
            tickGuidedLanding();
            return;
        }
        if (nextY <= target.y) {
            if (crashOnHardLanding(velocity, target.y)) return;
            finishGuidedFlight(target);
            return;
        }
        setPos(getX(), nextY, getZ());
        setDeltaMovement(0.0D, velocity, 0.0D);
        resetFallDistance();
        hasImpulse = true;
    }

    private void beginGuidedLanding(Vec3 target) {
        guidanceStage = 5;
        entityData.set(PHASE, RocketFlight.Phase.BRAKING.ordinal());
        entityData.set(BURNING, false);
        guidanceLandingDistance = Math.max(1.0D, getY() - target.y);
        setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
        setDeltaMovement(0.0D, -speedScale() * GUIDED_LANDING_INITIAL_SPEED, 0.0D);
        resetFallDistance();
    }

    private void tickGuidedLanding() {
        Vec3 target = guidedTarget();
        double remainingHeight = getY() - target.y;
        if (remainingHeight <= 0.0D) {
            finishGuidedFlight(target);
            return;
        }
        long used = availableFlightFuel();
        if (used <= 0) {
            guidanceStage = 4;
            entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
            entityData.set(BURNING, false);
            tickGuidedFreefall();
            return;
        }
        if (guidanceLandingDistance <= 0.0D) guidanceLandingDistance = Math.max(1.0D, remainingHeight);
        double remainingRatio = Math.clamp(remainingHeight / guidanceLandingDistance, 0.0D, 1.0D);
        double fallSpeed = GUIDED_LANDING_FINAL_SPEED
                + (GUIDED_LANDING_INITIAL_SPEED - GUIDED_LANDING_FINAL_SPEED)
                * RocketFlight.logarithmicEaseOut(remainingRatio);
        double velocity = -Math.min(speedScale() * fallSpeed, remainingHeight);
        spendFlightFuel(used);
        entityData.set(BURNING, true);
        setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
        setPos(getX(), getY() + velocity, getZ());
        setDeltaMovement(0.0D, velocity, 0.0D);
        resetFallDistance();
        hasImpulse = true;
    }

    private void easeOrientationUpright() {
        Vec3 currentDirection = renderDirection();
        Vec3 upright = new Vec3(0.0D, 1.0D, 0.0D);
        if (currentDirection.y >= 0.9999D) return;
        Vec3 easedDirection = currentDirection.lerp(upright, UPRIGHT_EASING);
        setOrientation(easedDirection.lengthSqr() <= 1.0E-6D ? upright : easedDirection.normalize());
    }

    private void finishGuidedFlight(Vec3 target) {
        if (orbitalFlight() && level() instanceof ServerLevel destination && !dockIntact(destination)) {
            divertFlight(destination);
            return;
        }
        setPos(target);
        setDeltaMovement(Vec3.ZERO);
        if (itinerary != null && itinerary.building() && !stationBuilt && level() instanceof ServerLevel destination) {
            // The descent can still be interrupted. Commit the floor and deduct cargo only at rest.
            if (!OrbitalStations.build(destination, flightId(), itinerary.target().pos(), this)) {
                divertFlight(destination);
                return;
            }
            stationBuilt = true;
        }
        if (itinerary != null && guidanceTarget != null) {
            BlockPos anchor = guidanceTarget.pos();
            pad = level().getBlockState(anchor).is(NFContent.LAUNCH_PAD.get())
                    ? RocketStructure.findPad(level(), anchor, true).pad() : null;
        }
        entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
        freight.landed();
        entityData.set(BURNING, false);
        guidanceStage = 3;
        finishItinerary();
        if (!freight.docking()) releaseFlightChunk();
        completeSatelliteDeployment();
        hasImpulse = true;
    }

    private void setOrientation(Vec3 direction) {
        float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        float pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(direction.y, -1.0D, 1.0D)));
        setRot(yaw, pitch);
        entityData.set(ATTITUDE_YAW, yaw);
        entityData.set(ATTITUDE_PITCH, pitch);
    }

    private void setSpaceTravelRoute(PlanetaryTravelRoute route) {
        entityData.set(SPACE_TRAVEL_ROUTE, route == null ? new CompoundTag() : route.save());
    }

    private void setSpaceTravelDurationTicks(int ticks) {
        entityData.set(SPACE_TRAVEL_DURATION, Math.clamp(
                ticks,
                creativeEngine ? 1 : MIN_SPACE_TRAVEL_DURATION_TICKS,
                Integer.MAX_VALUE
        ));
    }

    private Vec3 guidedTarget() {
        BlockPos targetBlock = guidanceTarget.pos();
        Vec3 center = localBounds.getCenter();
        return new Vec3(
                targetBlock.getX() + 0.5D - center.x,
                targetBlock.getY() + 1.0D - (arrivingInOrbit() ? localBounds.minY : 0),
                targetBlock.getZ() + 0.5D - center.z
        );
    }

    private void tickVerticalFlight() {
        double groundY = groundY();
        long available = availableFlightFuel();
        boolean ascending = phase() == RocketFlight.Phase.ASCENDING;
        if (ascending) ascentTicks++;
        double scale = ascending ? 1.0D : speedScale();
        double previous = getDeltaMovement().y / scale;
        RocketFlight.Step step = RocketFlight.step(
                getY(), previous, groundY, burnCost(), available, phase(), launchY, ascentTicks
        );
        spendFlightFuel(available - step.fuelUnits());
        entityData.set(PHASE, step.phase().ordinal());
        entityData.set(BURNING, step.burning());
        double velocity = scale == 1.0D ? step.velocity() : (previous + (step.velocity() - previous) * scale) * scale;
        double nextY = getY() + velocity;
        if (velocity < 0 && nextY <= groundY) {
            nextY = groundY;
            if (crashOnHardLanding(velocity, groundY)) return;
            velocity = 0;
            entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
            freight.landed();
            entityData.set(BURNING, false);
            finishItinerary();
            releaseFlightChunk();
            completeSatelliteDeployment();
        } else if (velocity > 0) {
            double ceiling = ceilingY(velocity);
            if (nextY > ceiling) {
                nextY = ceiling;
                velocity = 0;
                entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
                entityData.set(BURNING, false);
            }
            if (nextY >= RocketFlight.TARGET_Y && phase() == RocketFlight.Phase.ASCENDING) {
                velocity = 0;
                entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
                entityData.set(BURNING, false);
            }
        }
        setPos(getX(), nextY, getZ());
        setDeltaMovement(0, velocity, 0);
        resetFallDistance();
        if (getY() < level().getMinBuildHeight() - 64) {
            entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
            freight.landed();
            finishItinerary();
            releaseFlightChunk();
            completeSatelliteDeployment();
        }
        hasImpulse = true;
    }

    /** A dry touchdown is safe up to the normal guided approach speed. */
    private boolean crashOnHardLanding(double verticalVelocity, double groundY) {
        if (canThrust() || verticalVelocity >= -GUIDED_LANDING_INITIAL_SPEED || !(level() instanceof ServerLevel)) {
            return false;
        }
        // A surface impact ends the flight locally. Keep riders mounted through the explosion.
        crashedOnSurface = groundY >= level().getMinBuildHeight()
                && !level().dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey());
        setPos(getX(), groundY, getZ());
        Vec3 center = position().add(localBounds.getCenter());
        releaseFlightChunk();
        level().explode(
                this,
                center.x,
                center.y,
                center.z,
                ROCKET_CRASH_EXPLOSION_POWER,
                Level.ExplosionInteraction.BLOCK
        );
        discard();
        return true;
    }

    private double groundY() {
        double ground = level().getMinBuildHeight() - 64;
        for (Map.Entry<BlockPos, int[]> entry : columns.entrySet()) {
            int x = (int) Math.floor(getX()) + entry.getKey().getX();
            int z = (int) Math.floor(getZ()) + entry.getKey().getZ();
            int bottom = entry.getValue()[0];
            int start = Math.min((int) Math.floor(getY() + bottom - 0.0001), level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1);
            for (int y = start; y >= level().getMinBuildHeight(); y--) {
                BlockPos pos = new BlockPos(x, y, z);
                VoxelShape shape = level().getBlockState(pos).getCollisionShape(level(), pos);
                if (!shape.isEmpty()) {
                    ground = Math.max(ground, y + shape.max(Direction.Axis.Y) - bottom);
                    break;
                }
            }
        }
        return ground;
    }

    private double ceilingY(double velocity) {
        double ceiling = Double.POSITIVE_INFINITY;
        for (Map.Entry<BlockPos, int[]> entry : columns.entrySet()) {
            int top = entry.getValue()[1];
            int x = (int) Math.floor(getX()) + entry.getKey().getX(), z = (int) Math.floor(getZ()) + entry.getKey().getZ();
            int end = Math.min(level().getMaxBuildHeight() - 1, (int) Math.floor(getY() + top + velocity));
            for (int y = Math.max(level().getMinBuildHeight(), (int) Math.ceil(getY() + top)); y <= end; y++) {
                BlockPos pos = new BlockPos(x, y, z);
                VoxelShape shape = level().getBlockState(pos).getCollisionShape(level(), pos);
                if (!shape.isEmpty()) { ceiling = Math.min(ceiling, y + shape.min(Direction.Axis.Y) - top); break; }
            }
        }
        return ceiling;
    }

    private void holdFlightChunk() {
        if (automaticMission) return;
        if (level() instanceof ServerLevel server) {
            ChunkPos chunk = chunkPosition();
            if (ticketChunk != null && !ticketChunk.equals(chunk)) releaseFlightChunk();
            if (ticketChunk == null) {
                FLIGHT_TICKETS.forceChunk(server, getUUID(), chunk.x, chunk.z, true, true);
                ticketChunk = chunk;
            }
        }
    }

    private void releaseFlightChunk() {
        if (ticketChunk != null && level() instanceof ServerLevel server) {
            FLIGHT_TICKETS.forceChunk(server, getUUID(), ticketChunk.x, ticketChunk.z, false, true);
            ticketChunk = null;
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && !isRemoved()) finishItinerary(!crashedOnSurface);
        if (reason.shouldDestroy() && asteroidMission != null && level() instanceof ServerLevel server) {
            SpaceSavedData.asteroidBelt(server).release(getUUID());
        }
        releaseFlightChunk();
        super.remove(reason);
    }

    private CompoundTag writeStructure(boolean includeBlockEntity) {
        CompoundTag tag = new CompoundTag();
        ListTag blocks = new ListTag();
        for (RocketStructure.Part part : parts) blocks.add(part.save(includeBlockEntity));
        tag.put("Blocks", blocks);
        if (pad != null) tag.putIntArray("Pad", new int[]{pad.minX(), pad.maxX(), pad.y(), pad.minZ(), pad.maxZ()});
        return tag;
    }

    private void readStructure(CompoundTag tag) {
        List<RocketStructure.Part> blocks = new ArrayList<>();
        ListTag list = tag.getList("Blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(list.size(), RocketStructure.MAX_ROCKET_BLOCKS); i++) {
            CompoundTag block = list.getCompound(i);
            blocks.add(new RocketStructure.Part(BlockPos.of(block.getLong("Pos")),
                    NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), block.getCompound("State")), block.getCompound("BlockEntity")));
        }
        int[] area = tag.getIntArray("Pad");
        if (area.length == 5) pad = new RocketStructure.Pad(area[0], area[1], area[2], area[3], area[4]);
        setParts(blocks);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SPACE_TRAVEL_ROUTE.equals(key)) cachedRoute = null;
        if (ITINERARY.equals(key) && level().isClientSide) itinerary = OrbitalFlight.load(entityData.get(ITINERARY));
        if (STRUCTURE.equals(key) && level().isClientSide) readStructure(entityData.get(STRUCTURE));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        flushMinedCargo();
        tag.put("Rocket", writeStructure(true));
        NonNullList<ItemStack> linkerItems = NonNullList.withSize(1, ItemStack.EMPTY);
        linkerItems.set(0, linker);
        CompoundTag linkerTag = new CompoundTag();
        ContainerHelper.saveAllItems(linkerTag, linkerItems, level().registryAccess());
        tag.put("Linker", linkerTag);
        if (guidanceTarget != null) {
            CompoundTag target = new CompoundTag();
            target.putString("Dimension", guidanceTarget.dimension().location().toString());
            target.putLong("Pos", guidanceTarget.pos().asLong());
            tag.put("GuidanceTarget", target);
        }
        tag.putDouble("GuidanceLiftY", guidanceLiftY);
        tag.putDouble("GuidanceLandingDistance", guidanceLandingDistance);
        tag.putInt("GuidanceStage", guidanceStage);
        if (guidanceStage == STATION_APPROACH) tag.putInt("StationTurnTicks", stationTurnTicks);
        if (itinerary != null) {
            tag.put("Itinerary", itinerary.save());
            tag.putBoolean("StationBuilt", stationBuilt);
        }
        if (creativeEngine) {
            tag.putString("CruiseSpeed", cruiseSpeed());
            tag.putDouble("RouteMetres", routeMetres);
            tag.putDouble("TravelledMetres", travelledMetres);
        }
        tag.putInt("SpaceTravelTicks", spaceTravelTicks());
        tag.putInt("SpaceTravelDurationTicks", spaceTravelDurationTicks());
        tag.put("SpaceTravelRoute", entityData.get(SPACE_TRAVEL_ROUTE).copy());
        tag.putFloat("AttitudeYaw", entityData.get(ATTITUDE_YAW));
        tag.putFloat("AttitudePitch", entityData.get(ATTITUDE_PITCH));
        var freightTag = new CompoundTag();
        freight.save(freightTag);
        tag.put("Freight", freightTag);
        if (!flying() && ticketChunk != null) tag.putLong("DockChunk", ticketChunk.toLong());
        if (ionPowered) tag.putLong("XenonUnits", ion.units());
        tag.putInt("BurnFraction", fuelFraction());
        tag.putLong("FuelUnits", fuelUnits());
        tag.putInt("OxidizerUnits", oxidizerUnits());
        tag.putInt("FlightPhase", phase().ordinal());
        tag.putDouble("VerticalVelocity", getDeltaMovement().y);
        tag.putInt("OxygenSaturation", oxygenSaturation);
        tag.putInt("OxygenTicksUntilDrain", oxygenTicksUntilDrain);
        tag.putInt("OxygenSuitRefillTicks", oxygenSuitRefillTicks);
        if (asteroidMission != null) tag.put("AsteroidMission", asteroidMission.save());
        if (automaticMission) tag.putBoolean("AutomaticMission", true);
        if (dispatchPaused) tag.putBoolean("DispatchPaused", true);
        tag.putBoolean("SatelliteDeploymentPending", satelliteDeploymentPending);
        tag.putString("SatelliteDeploymentSystem", satelliteDeploymentSystem);
        tag.putString("SatelliteDeploymentPlanet", satelliteDeploymentPlanet);
        tag.putDouble("SatelliteDeploymentRadiusEarths", satelliteDeploymentRadiusEarths);
        tag.putString("SatelliteDeploymentMassKilograms", satelliteDeploymentMassKilograms.toString());
        tag.putBoolean("SatelliteFlightMode", satelliteFlightMode);
        tag.putBoolean("SatelliteReturnFreefall", satelliteReturnFreefall);
        tag.putInt("SatelliteFlightStage", satelliteFlightStage);
        tag.putInt("SatelliteFlightTicks", satelliteFlightTicks);
        tag.putDouble("SatelliteFlightLaunchY", launchY);
        tag.putInt("AscentTicks", ascentTicks);
        tag.putBoolean("SatelliteHidden", satelliteHidden());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        readStructure(tag.getCompound("Rocket"));
        freight.read(tag.getCompound("Freight"));
        // NeoForge restores persisted forced tickets before the rocket starts ticking.
        if (tag.contains("DockChunk")) ticketChunk = new ChunkPos(tag.getLong("DockChunk"));
        oxygenSaturation = tag.contains("OxygenSaturation")
                ? Math.clamp(tag.getInt("OxygenSaturation"), 0, OxygenSystem.MAX_SATURATION)
                : (sealedSpace.hasProtectedSeat() ? OxygenSystem.MAX_SATURATION : 0);
        oxygenTicksUntilDrain = Math.clamp(
                tag.getInt("OxygenTicksUntilDrain"),
                0,
                OxygenSystem.TICKS_PER_SATURATION_USE - 1
        );
        oxygenSuitRefillTicks = Math.clamp(
                tag.getInt("OxygenSuitRefillTicks"),
                0,
                OxygenSystem.TICKS_PER_SATURATION_USE - 1
        );
        satelliteDeploymentPending = tag.getBoolean("SatelliteDeploymentPending");
        satelliteDeploymentSystem = tag.getString("SatelliteDeploymentSystem");
        satelliteDeploymentPlanet = tag.getString("SatelliteDeploymentPlanet");
        satelliteDeploymentRadiusEarths = tag.getDouble("SatelliteDeploymentRadiusEarths");
        satelliteDeploymentMassKilograms = CelestialMass.parseKilograms(
                tag.getString("SatelliteDeploymentMassKilograms")
        );
        asteroidMission = AsteroidMission.load(tag.getCompound("AsteroidMission"));
        automaticMission = asteroidMission != null && tag.getBoolean("AutomaticMission");
        dispatchPaused = tag.getBoolean("DispatchPaused");
        satelliteFlightMode = tag.getBoolean("SatelliteFlightMode") && (satelliteDeploymentPending || asteroidMission != null);
        satelliteReturnFreefall = tag.getBoolean("SatelliteReturnFreefall");
        satelliteFlightStage = tag.contains("SatelliteFlightStage", Tag.TAG_INT)
                ? Math.clamp(tag.getInt("SatelliteFlightStage"), 0, SATELLITE_STAGE_INSTALLING)
                : (satelliteFlightMode ? SATELLITE_STAGE_ASCENDING : 0);
        satelliteFlightTicks = Math.clamp(
                tag.getInt("SatelliteFlightTicks"),
                0,
                SATELLITE_INSTALL_TICKS
        );
        launchY = tag.contains("SatelliteFlightLaunchY", Tag.TAG_DOUBLE)
                ? tag.getDouble("SatelliteFlightLaunchY")
                : getY();
        if (!Double.isFinite(launchY)) launchY = getY();
        entityData.set(SATELLITE_HIDDEN, tag.getBoolean("SatelliteHidden") && satelliteFlightMode);
        NonNullList<ItemStack> linkerItems = NonNullList.withSize(1, ItemStack.EMPTY);
        if (tag.contains("Linker", Tag.TAG_COMPOUND)) {
            ContainerHelper.loadAllItems(tag.getCompound("Linker"), linkerItems, level().registryAccess());
        }
        setLinker(linkerItems.get(0));
        CompoundTag target = tag.getCompound("GuidanceTarget");
        ResourceLocation dimension = ResourceLocation.tryParse(target.getString("Dimension"));
        guidanceTarget = dimension == null || !target.contains("Pos")
                ? null
                : GlobalPos.of(
                        ResourceKey.create(Registries.DIMENSION, dimension),
                        BlockPos.of(target.getLong("Pos"))
                );
        guidanceLiftY = tag.getDouble("GuidanceLiftY");
        guidanceLandingDistance = Math.max(0.0D, tag.getDouble("GuidanceLandingDistance"));
        guidanceStage = Math.max(0, tag.getInt("GuidanceStage"));
        stationTurnTicks = Math.clamp(tag.getInt("StationTurnTicks"), 0, STATION_HOVER_TICKS + STATION_TURN_TICKS);
        itinerary(OrbitalFlight.load(tag.getCompound("Itinerary")));
        stationBuilt = tag.getBoolean("StationBuilt");
        entityData.set(ORBIT_STAGE, guidanceStage);
        entityData.set(GUIDED, guidanceStage != 0);
        CompoundTag savedRoute = tag.getCompound("SpaceTravelRoute").copy();
        entityData.set(SPACE_TRAVEL_ROUTE, savedRoute);
        int savedDuration = tag.contains("SpaceTravelDurationTicks", Tag.TAG_INT)
                ? tag.getInt("SpaceTravelDurationTicks")
                : PlanetaryTravelRoute.load(savedRoute)
                        .map(route -> level() instanceof ServerLevel server
                                ? route.travelDurationTicks(server.getServer())
                                : DEFAULT_SPACE_TRAVEL_DURATION_TICKS)
                        .orElse(DEFAULT_SPACE_TRAVEL_DURATION_TICKS);
        setSpaceTravelDurationTicks(savedDuration);
        if (creativeEngine) {
            routeMetres = tag.getDouble("RouteMetres");
            travelledMetres = tag.getDouble("TravelledMetres");
            entityData.set(CRUISE_PROGRESS, routeMetres > 0 ? (float) (travelledMetres / routeMetres) : 0F);
            setCruiseSpeed(tag.getString("CruiseSpeed"));
        }
        entityData.set(SPACE_TRAVEL_TICKS, Math.clamp(tag.getInt("SpaceTravelTicks"), 0,
                creativeEngine ? Integer.MAX_VALUE : spaceTravelDurationTicks()));
        if (creativeEngine && routeMetres <= 0) {
            entityData.set(CRUISE_PROGRESS, Math.min(1F, (float) spaceTravelTicks() / spaceTravelDurationTicks()));
        }
        float attitudeYaw = tag.contains("AttitudeYaw", Tag.TAG_FLOAT) ? tag.getFloat("AttitudeYaw") : getYRot();
        float attitudePitch = tag.contains("AttitudePitch", Tag.TAG_FLOAT) ? tag.getFloat("AttitudePitch") : getXRot();
        entityData.set(ATTITUDE_YAW, attitudeYaw);
        entityData.set(ATTITUDE_PITCH, attitudePitch);
        setRot(attitudeYaw, attitudePitch);
        entityData.set(STRUCTURE, writeStructure(false));
        int fraction = Math.clamp(tag.getInt("BurnFraction"), 0, RocketGravity.EARTH - 1);
        burnFraction = ionPowered ? 0 : fraction;
        ion.restore(ionPowered ? tag.getLong("XenonUnits") : 0, fraction, capacity());
        entityData.set(FUEL, (int) Math.clamp(tag.getLong("FuelUnits"), 0, capacity() * 2L));
        entityData.set(OXIDIZER, Math.clamp(tag.getInt("OxidizerUnits"), 0, oxidizerCapacity() * 4));
        entityData.set(PHASE, Math.clamp(tag.getInt("FlightPhase"), 0, RocketFlight.Phase.values().length - 1));
        ascentTicks = Math.clamp(tag.getInt("AscentTicks"), 0, RocketFlight.ASCENT_TICKS);
        if (!tag.contains("AscentTicks") && phase() == RocketFlight.Phase.ASCENDING) {
            double targetY = satelliteFlightMode ? SATELLITE_ORBIT_Y
                    : guidanceStage == 1 ? guidanceLiftY : RocketFlight.TARGET_Y;
            ascentTicks = RocketFlight.resumeAscent(launchY, targetY, getY());
        }
        double velocity = tag.getDouble("VerticalVelocity");
        if (Double.isFinite(velocity)) setDeltaMovement(0, velocity, 0);
    }

    @Override
    public Component getDisplayName() { return Component.translatable("entity.spaced_core.rocket"); }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new RocketMenu(id, inventory, this); }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(getId());
        buffer.writeVarInt(cargoSlotCount());
        buffer.writeVarInt(fluidTankGroupCount());
        ItemStack linkerStack = linker();
        buffer.writeBoolean(!linkerStack.isEmpty());
        if (!linkerStack.isEmpty()) ItemStack.STREAM_CODEC.encode(buffer, linkerStack);
        buffer.writeBoolean(hasInfiniteFuel());
        buffer.writeBoolean(creativeEngine);
        if (creativeEngine) buffer.writeUtf(cruiseSpeed(), RocketSpeed.MAX_LENGTH);
    }
}
