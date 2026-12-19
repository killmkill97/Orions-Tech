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

public final class RocketEntity extends Entity implements MenuProvider, IMenuProviderExtension {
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
    // Satellite deployment is a short, deterministic local flight after the
    // normal launch fuel check has passed.
    private static final int SATELLITE_ASCENT_TICKS = 80;
    private static final int SATELLITE_INSTALL_TICKS = 20 * 20;
    private static final double SATELLITE_ORBIT_Y = 480.0D;
    private static final int SATELLITE_STAGE_ASCENDING = 1;
    private static final int SATELLITE_STAGE_INSTALLING = 2;
    private static final EntityDataAccessor<CompoundTag> STRUCTURE = SynchedEntityData.defineId(RocketEntity.class, EntityDataSerializers.COMPOUND_TAG);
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
    private ItemStack linker = ItemStack.EMPTY;
    private GlobalPos guidanceTarget;
    private double guidanceLiftY;
    private double guidanceLandingDistance;
    private int guidanceStage;
    private int tanks;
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
    private int miningDrills;
    private boolean satelliteDeploymentPending;
    private String satelliteDeploymentSystem = "";
    private String satelliteDeploymentPlanet = "";
    private double satelliteDeploymentRadiusEarths;
    private BigInteger satelliteDeploymentMassKilograms = BigInteger.ZERO;
    private boolean satelliteDeploymentRejected;
    private boolean satelliteFlightMode;
    private boolean satelliteReturnFreefall;
    private int satelliteFlightStage;
    private int satelliteFlightTicks;
    private double satelliteFlightLaunchY;
    private long maximumFlightSecondsFuel = Long.MIN_VALUE;
    private int maximumFlightSecondsStructural = -1;
    private int maximumFlightSecondsEngines = -1;
    private double maximumFlightSecondsCache;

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

    public static void registerTicketController(RegisterTicketControllersEvent event) {
        event.register(FLIGHT_TICKETS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STRUCTURE, new CompoundTag());
        builder.define(FUEL, 0);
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
        List<BlockPos> engineList = new ArrayList<>(), seatList = new ArrayList<>();
        columns.clear();
        tanks = 0;
        AABB bounds = null;
        for (RocketStructure.Part part : parts) {
            BlockPos pos = part.pos();
            AABB cube = new AABB(pos);
            bounds = bounds == null ? cube : bounds.minmax(cube);
            if (part.state().is(NFContent.ROCKET_ENGINE.get())) engineList.add(pos);
            if (part.state().is(NFContent.ROCKET_SEAT.get())) seatList.add(pos);
            if (part.state().is(NFContent.ROCKET_FUEL_TANK.get())) tanks++;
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
    public ItemStack linker() { return linker.copy(); }
    public void setLinker(ItemStack stack) {
        linker = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
    }
    public boolean guidedFlight() { return entityData.get(GUIDED); }
    public int spaceTravelTicks() { return entityData.get(SPACE_TRAVEL_TICKS); }
    public int spaceTravelDurationTicks() { return Math.max(1, entityData.get(SPACE_TRAVEL_DURATION)); }
    public java.util.Optional<PlanetaryTravelRoute> spaceTravelRoute() {
        return PlanetaryTravelRoute.load(entityData.get(SPACE_TRAVEL_ROUTE));
    }
    public float spaceTravelProgress(float partialTick) {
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
    public long fuelUnits() { return entityData.get(FUEL); }
    public RocketFlight.Phase phase() { return RocketFlight.Phase.values()[Math.clamp(entityData.get(PHASE), 0, RocketFlight.Phase.values().length - 1)]; }
    public boolean burning() { return entityData.get(BURNING); }
    public boolean flying() { return phase() != RocketFlight.Phase.READY && phase() != RocketFlight.Phase.LANDED; }
    public boolean satelliteHidden() { return entityData.get(SATELLITE_HIDDEN); }
    public int satelliteInstallationTicksRemaining() {
        if (!satelliteFlightMode || !satelliteDeploymentPending) return 0;
        if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) {
            return Math.max(0, SATELLITE_ASCENT_TICKS - satelliteFlightTicks) + SATELLITE_INSTALL_TICKS;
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
        return flying() && !automaticMission;
    }

    public int weightBlocks() {
        return RocketFlight.totalWeightBlocks(parts.size(), fuelUnits());
    }
    public int fuelWeightBlocks() {
        return RocketFlight.fuelWeightBlocks(fuelUnits());
    }
    public double maximumFlightSeconds() {
        long fuel = fuelUnits();
        int structural = parts.size();
        int engineCount = engines.size();
        if (fuel != maximumFlightSecondsFuel
                || structural != maximumFlightSecondsStructural
                || engineCount != maximumFlightSecondsEngines) {
            maximumFlightSecondsFuel = fuel;
            maximumFlightSecondsStructural = structural;
            maximumFlightSecondsEngines = engineCount;
            maximumFlightSecondsCache = RocketFlight.maximumFlightSeconds(structural, engineCount, fuel);
        }
        return maximumFlightSecondsCache;
    }
    public boolean canTestFlight() {
        return !flying() && RocketFlight.canLift(parts.size(), engines.size(), fuelUnits());
    }
    public boolean canDisassemble() { return asteroidMission == null && !isRemoved() && !parts.isEmpty(); }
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

    int miningStageSeconds() {
        if (!miningAsteroid() || satelliteReturnFreefall) return 0;
        if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) {
            return Math.ceilDiv(SATELLITE_ASCENT_TICKS - satelliteFlightTicks, 20);
        }
        return Math.min(Short.MAX_VALUE, asteroidMission.secondsLeft());
    }
    public String asteroidFailure() { return asteroidFailure; }

    public AsteroidMission.Flight miningFlight() {
        return asteroidMission == null ? null : asteroidMission.flight(miningStage());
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

    public String dispatchStatus() {
        if (miningAsteroid()) return miningStage().name().toLowerCase(java.util.Locale.ROOT);
        if (flying() || isVehicle() || !isAlive()) return "busy";
        if (dispatchPaused) return "paused";
        if (!RocketLinkerItem.unassigned(linker)) return "linker";
        if (miningDrills == 0 || cargoBays.isEmpty()) return "equipment";
        if (fuelUnits() <= 0 || !canTestFlight()) return "lift";
        for (var bay : cargoBays.values()) for (ItemStack stack : bay) if (!stack.isEmpty()) return "unload";
        return "ready";
    }

    public boolean dispatch(java.util.UUID target) {
        if (!"ready".equals(dispatchStatus()) || !RocketLinkerItem.assignMission(linker, target)) return false;
        automaticMission = true;
        if (startTestFlight()) return true;
        automaticMission = false;
        RocketLinkerItem.finishMission(linker, target);
        return false;
    }

    private String checkAsteroidLaunch(ServerLevel level, UUID target) {
        var body = SpaceSavedData.asteroidBelt(level).get(target);
        if (body == null || !body.scanned() || body.exhausted()) return "unavailable";
        if (isVehicle()) return "passengers";
        if (miningDrills == 0 || cargoBays.isEmpty()) return "equipment";
        if (fuelUnits() <= 0) return "fuel";
        var mission = new AsteroidMission(target, body.travelTicks());
        if (!mission.prepare(cargoBays.values(), body)) return "full";
        asteroidMission = mission;
        return null;
    }
    public boolean accessible(Player player) { return !isRemoved() && (hasPassenger(player) || getBoundingBox().distanceToSqr(player.position()) <= 64); }

    public boolean startTestFlight() {
        asteroidFailure = null;
        if (!(level() instanceof ServerLevel source) || !canTestFlight()) return false;
        var asteroid = RocketLinkerItem.asteroid(linker);
        if (asteroid.isPresent()) {
            satelliteDeploymentRejected = satelliteDeploymentPending = false;
            asteroidFailure = checkAsteroidLaunch(source, asteroid.get());
            if (asteroidFailure != null) return false;
            SpaceSavedData.asteroidBelt(source).launch(getUUID(), asteroid.get());
        } else {
            prepareSatelliteDeployment();
            if (satelliteDeploymentRejected) return false;
        }
        satelliteFlightMode = satelliteDeploymentPending || asteroidMission != null;
        satelliteReturnFreefall = false;
        satelliteFlightStage = satelliteFlightMode ? SATELLITE_STAGE_ASCENDING : 0;
        satelliteFlightTicks = 0;
        satelliteFlightLaunchY = getY();
        // Satellite deployment is a local test flight: it must climb and return
        // to the launch pad instead of following the linker's travel station.
        GlobalPos linkedTarget = satelliteFlightMode
                ? null
                : level() instanceof ServerLevel server
                        ? RocketLinkerItem.resolveTarget(server, linker).orElse(null)
                        : RocketLinkerItem.target(linker).orElse(null);
        PlanetaryTravelRoute travelRoute = linkedTarget == null || !(level() instanceof ServerLevel server)
                ? null
                : PlanetaryTravelRoute.resolve(
                        server.getServer(),
                        level().dimension(),
                        linkedTarget.dimension()
                ).orElse(null);
        guidanceTarget = linkedTarget != null
                && (linkedTarget.dimension().equals(level().dimension()) || travelRoute != null)
                ? linkedTarget
                : null;
        setSpaceTravelRoute(travelRoute);
        setSpaceTravelDurationTicks(
                travelRoute == null || !(level() instanceof ServerLevel server)
                        ? DEFAULT_SPACE_TRAVEL_DURATION_TICKS
                        : travelRoute.travelDurationTicks(server.getServer())
        );
        guidanceStage = guidanceTarget == null ? 0 : 1;
        entityData.set(GUIDED, guidanceStage != 0);
        entityData.set(SPACE_TRAVEL_TICKS, 0);
        guidanceLiftY = SATELLITE_ORBIT_Y;
        setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
        entityData.set(PHASE, RocketFlight.Phase.ASCENDING.ordinal());
        setDeltaMovement(Vec3.ZERO);
        holdFlightChunk();
        return true;
    }

    /** Prepares deployment; the payload is consumed only after orbital installation completes. */
    private void prepareSatelliteDeployment() {
        satelliteDeploymentRejected = false;
        satelliteDeploymentPending = false;
        satelliteDeploymentSystem = "";
        satelliteDeploymentPlanet = "";
        satelliteDeploymentRadiusEarths = 0.0D;
        satelliteDeploymentMassKilograms = BigInteger.ZERO;
        if (!(level() instanceof ServerLevel server)) return;
        // A deployment must use the same launch-fuel prerequisite as every
        // other rocket flight.  Leave the satellite in the cargo bay when the
        // rocket has not been fueled.
        if (fuelUnits() <= 0) return;
        var engravedOrbit = RocketLinkerItem.orbitTarget(linker).orElse(null);
        var launchBody = ArtificialSatelliteData.bodyAtDimension(server.getServer(), server.dimension()).orElse(null);
        if (engravedOrbit == null || launchBody == null
                || !engravedOrbit.systemName().equals(launchBody.systemName())
                || !engravedOrbit.planetName().equals(launchBody.planetName())) {
            return;
        }
        int satelliteSlot = -1;
        for (int slot = 0; slot < cargoSlotCount(); slot++) {
            if (cargoItem(slot).getItem() instanceof ObservationSatelliteItem) {
                satelliteSlot = slot;
                break;
            }
        }
        if (satelliteSlot < 0) return;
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
        int satelliteSlot = -1;
        for (int slot = 0; slot < cargoSlotCount(); slot++) {
            if (cargoItem(slot).getItem() instanceof ObservationSatelliteItem) {
                satelliteSlot = slot;
                break;
            }
        }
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
        if (satelliteFlightStage == SATELLITE_STAGE_ASCENDING) {
            int tick = Math.min(SATELLITE_ASCENT_TICKS, ++satelliteFlightTicks);
            double progress = tick / (double) SATELLITE_ASCENT_TICKS;
            double nextY = satelliteFlightLaunchY
                    + (SATELLITE_ORBIT_Y - satelliteFlightLaunchY)
                    * RocketFlight.logarithmicEaseIn(progress);
            entityData.set(PHASE, RocketFlight.Phase.ASCENDING.ordinal());
            entityData.set(BURNING, !engines.isEmpty());
            setOrientation(new Vec3(0.0D, 1.0D, 0.0D));
            setPos(getX(), nextY, getZ());
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
            hasImpulse = true;
            if (tick >= SATELLITE_ASCENT_TICKS) {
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
        boolean canBrake = fuelUnits() > 0;
        if (canBrake && distance <= GUIDED_LANDING_START_HEIGHT && distance > 0.0D) {
            double ratio = Math.clamp(distance / GUIDED_LANDING_START_HEIGHT, 0.0D, 1.0D);
            velocity = -Math.min(
                    GUIDED_LANDING_FINAL_SPEED
                            + (GUIDED_LANDING_INITIAL_SPEED - GUIDED_LANDING_FINAL_SPEED)
                            * RocketFlight.logarithmicEaseOut(ratio),
                    distance
            );
            nextY = getY() + velocity;
        }
        if (nextY <= groundY) {
            if (!canBrake) {
                setPos(getX(), groundY, getZ());
                explodeOnImpact();
                return;
            }
            satelliteReturnFreefall = false;
            flushMinedCargo();
            if (asteroidMission != null && level() instanceof ServerLevel server) {
                if (automaticMission) RocketLinkerItem.finishMission(linker, asteroidMission.target());
                SpaceSavedData.asteroidBelt(server).release(getUUID());
            }
            automaticMission = false;
            asteroidMission = null;
            entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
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

    private void setCargoItem(int slot, ItemStack stack) {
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
        int remaining = Math.min(supplied.getAmount(), maxAmount);
        int inserted = 0;
        for (FluidTankGroup group : fluidTankGroups) {
            if (remaining <= 0) break;
            int filled = group.fill(supplied.copyWithAmount(remaining));
            if (filled <= 0) continue;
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
            FluidStack drained = group.drain(requested, maxAmount);
            if (drained.isEmpty()) continue;
            updateFluidTankPartData(group);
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
            if (!loading || miningAsteroid()) return stack;
            NonNullList<ItemStack> items = cargoSlots(slot);
            if (items == null || stack.isEmpty()) return stack;
            int localSlot = slot % RocketCargoBayBlockEntity.SLOT_COUNT;
            ItemStack existing = items.get(localSlot);
            if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) return stack;
            int limit = Math.min(stack.getMaxStackSize(), 64);
            int space = limit - (existing.isEmpty() ? 0 : existing.getCount());
            int inserted = Math.min(space, stack.getCount());
            if (inserted <= 0) return stack;
            if (!simulate) setCargoItem(slot, stack.copyWithCount(existing.getCount() + inserted));
            return inserted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - inserted);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (loading || miningAsteroid()) return ItemStack.EMPTY;
            NonNullList<ItemStack> items = cargoSlots(slot);
            if (items == null || amount <= 0) return ItemStack.EMPTY;
            ItemStack existing = items.get(slot % RocketCargoBayBlockEntity.SLOT_COUNT);
            if (existing.isEmpty()) return ItemStack.EMPTY;
            int extracted = Math.min(amount, existing.getCount());
            return simulate ? existing.copyWithCount(extracted) : removeCargoItem(slot, extracted);
        }

        @Override
        public int getSlotLimit(int slot) {
            return cargoSlots(slot) == null ? 0 : 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return loading && !miningAsteroid() && cargoSlots(slot) != null && !stack.isEmpty();
        }
    }

    public boolean dockedAt(RocketStructure.Pad candidate) {
        return !flying() && pad != null && pad.equals(candidate)
                && (Math.abs(getBoundingBox().minY - (pad.y() + 1)) < 0.01
                    || phase() == RocketFlight.Phase.READY && Math.abs(getY() - (pad.y() + 1)) < 0.01);
    }

    public int fillFuel(int available) {
        if (level().isClientSide || flying()) return 0;
        int accepted = (int) Math.min(Math.max(0, available), (capacity() * 2L - fuelUnits()) / 2);
        entityData.set(FUEL, (int) (fuelUnits() + accepted * 2L));
        return accepted;
    }

    public int drainFuel(int requested) {
        if (level().isClientSide || flying() || requested <= 0) return 0;
        int drained = (int) Math.min(requested, fuelUnits() / 2L);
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
    protected boolean canAddPassenger(Entity passenger) { return asteroidMission == null && getPassengers().size() < seats.size(); }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        int index = getPassengers().indexOf(passenger);
        if (index >= 0 && index < seats.size()) {
            Vec3 target = passengerPosition(position(), index);
            move.accept(passenger, target.x, target.y, target.z);
            passenger.resetFallDistance();
        }
    }

    /**
     * Applies the same local-to-world rotation used by {@link dev.spacedcore.client.RocketRenderer}
     * to a passenger's seat position.  The rocket entity position is the origin of the scanned
     * structure, while the renderer rotates the structure around its local bounding-box center.
     */
    private Vec3 passengerPosition(Vec3 rocketPosition, int seatIndex) {
        if (seatIndex < 0 || seatIndex >= seats.size()) {
            return rocketPosition.add(0.0D, localBounds.maxY, 0.0D);
        }
        BlockPos seat = seats.get(seatIndex);
        // Rocket seats use a carpet-height model, so the passenger anchor is
        // the seat block's world position rather than one block above it.
        Vec3 seatCenter = new Vec3(seat.getX() + 0.5D, seat.getY(), seat.getZ() + 0.5D);
        Vec3 offset = seatCenter.subtract(renderCenter());
        Vector3f transformed = new Quaternionf().rotationTo(
                new Vector3f(0.0F, 1.0F, 0.0F),
                new Vector3f((float) renderDirection().x, (float) renderDirection().y, (float) renderDirection().z)
        ).transform(new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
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
        if (level().isClientSide) {
            if (lerpSteps > 0) {
                Vec3 next = position().lerp(lerpTarget, 1.0 / lerpSteps--);
                setPos(next.x, next.y, next.z);
            }
            if (burning()) {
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
        tickOxygen();
        if (!flying()) {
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
            enterPlanetaryFreefall();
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
            long used = consumeGuidedFuel();
            if (used <= 0) {
                guidanceStage = 0;
                entityData.set(GUIDED, false);
                tickVerticalFlight();
                return;
            }
            double launchY = pad == null ? Math.min(getY(), guidanceLiftY) : pad.y() + 1.0D;
            double liftDistance = Math.max(1.0D, guidanceLiftY - launchY);
            double liftProgress = Math.clamp((getY() - launchY) / liftDistance, 0.0D, 1.0D);
            double liftStep = 0.08D * (0.4D + 0.6D * RocketFlight.logarithmicEaseIn(liftProgress));
            double speedCap = isInterplanetaryTarget(guidanceTarget) ? INTERPLANETARY_SPEED_CAP : 0.8D;
            double velocity = Math.min(speedCap, getDeltaMovement().y + liftStep);
            double nextY = getY() + velocity;
            if (nextY >= guidanceLiftY) {
                nextY = guidanceLiftY;
                if (isInterplanetaryTarget(guidanceTarget)) {
                    entityData.set(FUEL, (int) (fuelUnits() - used));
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
            entityData.set(FUEL, (int) (fuelUnits() - used));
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
        if (surfaceGuidance && targetAtOrBelowCurrentHeight && horizontalDistance <= 0.75D) {
            if (remaining.y < -0.75D) {
                setPos(target.x, getY(), target.z);
                beginGuidedFreefall();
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
        long used = consumeGuidedFuel();
        if (used <= 0) {
            guidanceStage = 0;
            entityData.set(GUIDED, false);
            tickVerticalFlight();
            return;
        }

        Vec3 desired = surfaceGuidance && horizontalDistance > 0.75D
                ? surfaceAscentDirection(remaining)
                : remaining.normalize();
        Vec3 current = getDeltaMovement().lengthSqr() > 1.0E-6D
                ? getDeltaMovement().normalize()
                : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 direction = current.lerp(desired, 0.035D).normalize();
        double speedCap = isInterplanetaryTarget(guidanceTarget) ? INTERPLANETARY_SPEED_CAP : 0.8D;
        double speed = Math.min(speedCap, Math.max(0.25D, getDeltaMovement().length() + 0.01D));
        Vec3 velocity = direction.scale(Math.min(speed, distance));
        entityData.set(FUEL, (int) (fuelUnits() - used));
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

    private long consumeGuidedFuel() {
        long used = Math.min(fuelUnits(), Math.max(1, weightBlocks()));
        return used;
    }

    private boolean usesSurfaceGuidance() {
        return level().dimension() == Level.OVERWORLD
                || level().dimension().equals(DynamicPlanetDimensionManager.moonDimensionKey())
                || level() instanceof ServerLevel server && server.getChunkSource().getGenerator() instanceof PlanetChunkGenerator;
    }

    private boolean isInterplanetaryTarget(GlobalPos target) {
        return target != null
                && !target.dimension().equals(level().dimension())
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
        travelLevel.getChunk(0, 0);
        guidanceStage = 6;
        entityData.set(SPACE_TRAVEL_TICKS, 0);
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        entityData.set(BURNING, false);
        RocketEntity rocket = changeDimensionSeparately(new DimensionTransition(
                travelLevel,
                new Vec3(0.5D, SPACE_TRAVEL_STAGING_Y, 0.5D),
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
                0.0F
        ));
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        int currentTick = spaceTravelTicks();
        boolean engineWindow = currentTick < SPACE_ENGINE_BURN_TICKS;
        long used = engineWindow ? consumeGuidedFuel() : 0L;
        if (used > 0L) {
            entityData.set(FUEL, (int) (fuelUnits() - used));
        }
        entityData.set(BURNING, used > 0L);
        int nextTick = Math.min(spaceTravelDurationTicks(), currentTick + 1);
        entityData.set(SPACE_TRAVEL_TICKS, nextTick);
        if (nextTick >= spaceTravelDurationTicks()) {
            arriveAtPlanet();
        }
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
            cancelSpaceTravel();
            return;
        }
        int targetX = guidanceTarget.pos().getX();
        int targetZ = guidanceTarget.pos().getZ();
        int groundY = findLandingGroundY(destination, targetX, targetZ);
        guidanceTarget = GlobalPos.of(destination.dimension(), new BlockPos(targetX, groundY, targetZ));
        Vec3 target = guidedTarget();
        guidanceStage = 7;
        entityData.set(BURNING, false);
        RocketEntity rocket = changeDimensionSeparately(new DimensionTransition(
                destination,
                new Vec3(target.x, planetTransferStagingY(destination), target.z),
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
        entityData.set(BURNING, false);
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        if (guidanceStage == 6) {
            entityData.set(GUIDED, true);
            entityData.set(SPACE_TRAVEL_TICKS, 0);
            setOrientation(SpaceTravelTrajectory.routeDirection(
                    spaceTravelRoute().orElse(null),
                    level().getGameTime(),
                    0.0F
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
        return passengerPosition(rocketPosition, seatIndex);
    }

    private boolean finishPassengerTransfer() {
        if (!(level() instanceof ServerLevel server)) return false;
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

    private void enterPlanetaryFreefall() {
        setPos(getX(), INTERPLANETARY_ENTRY_Y, getZ());
        beginGuidedFreefall();
        holdFlightChunk();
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
        guidanceStage = 0;
        guidanceTarget = null;
        guidanceLandingDistance = 0.0D;
        entityData.set(GUIDED, false);
        entityData.set(BURNING, false);
        entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
        entityData.set(SPACE_TRAVEL_TICKS, 0);
        entityData.set(SPACE_TRAVEL_DURATION, DEFAULT_SPACE_TRAVEL_DURATION_TICKS);
        setSpaceTravelRoute(null);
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

    private void beginGuidedFreefall() {
        guidanceStage = 4;
        entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
        entityData.set(BURNING, false);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    private void tickGuidedFreefall() {
        Vec3 target = guidedTarget();
        double velocity = getDeltaMovement().y - RocketFlight.GRAVITY;
        double nextY = getY() + velocity;
        entityData.set(BURNING, false);
        if (usesSurfaceGuidance()) easeOrientationUpright();
        double landingStartY = target.y + GUIDED_LANDING_START_HEIGHT;
        if (nextY <= landingStartY && fuelUnits() > 0) {
            setPos(getX(), landingStartY, getZ());
            beginGuidedLanding(target);
            tickGuidedLanding();
            return;
        }
        if (nextY <= target.y) {
            if (fuelUnits() <= 0) {
                setPos(getX(), target.y, getZ());
                explodeOnImpact();
                return;
            }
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
        setDeltaMovement(0.0D, -GUIDED_LANDING_INITIAL_SPEED, 0.0D);
        resetFallDistance();
    }

    private void tickGuidedLanding() {
        Vec3 target = guidedTarget();
        double remainingHeight = getY() - target.y;
        if (remainingHeight <= 0.0D) {
            finishGuidedFlight(target);
            return;
        }
        long used = consumeGuidedFuel();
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
        double velocity = -Math.min(fallSpeed, remainingHeight);
        entityData.set(FUEL, (int) (fuelUnits() - used));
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
        setPos(target);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
        entityData.set(BURNING, false);
        guidanceStage = 3;
        releaseFlightChunk();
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
                MIN_SPACE_TRAVEL_DURATION_TICKS,
                Integer.MAX_VALUE
        ));
    }

    private Vec3 guidedTarget() {
        BlockPos targetBlock = guidanceTarget.pos();
        Vec3 center = localBounds.getCenter();
        return new Vec3(
                targetBlock.getX() + 0.5D - center.x,
                targetBlock.getY() + 1.0D,
                targetBlock.getZ() + 0.5D - center.z
        );
    }

    private void tickVerticalFlight() {
        double groundY = groundY();
        RocketFlight.Step step = RocketFlight.step(
                getY(), getDeltaMovement().y, groundY, weightBlocks(), fuelUnits(), phase()
        );
        entityData.set(FUEL, (int) step.fuelUnits());
        entityData.set(PHASE, step.phase().ordinal());
        entityData.set(BURNING, step.burning());
        double nextY = getY() + step.velocity();
        double velocity = step.velocity();
        if (velocity < 0 && nextY <= groundY) {
            nextY = groundY;
            if (fuelUnits() <= 0) {
                setPos(getX(), groundY, getZ());
                explodeOnImpact();
                return;
            }
            velocity = 0;
            entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
            entityData.set(BURNING, false);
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
                entityData.set(PHASE, RocketFlight.Phase.COASTING.ordinal());
                entityData.set(BURNING, false);
            }
        }
        setPos(getX(), nextY, getZ());
        setDeltaMovement(0, velocity, 0);
        resetFallDistance();
        if (getY() < level().getMinBuildHeight() - 64) {
            entityData.set(PHASE, RocketFlight.Phase.LANDED.ordinal());
            releaseFlightChunk();
            completeSatelliteDeployment();
        }
        hasImpulse = true;
    }

    /** Destroys a rocket that reaches the landing surface without fuel for braking. */
    private void explodeOnImpact() {
        if (!(level() instanceof ServerLevel)) return;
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
        tag.putInt("SpaceTravelTicks", spaceTravelTicks());
        tag.putInt("SpaceTravelDurationTicks", spaceTravelDurationTicks());
        tag.put("SpaceTravelRoute", entityData.get(SPACE_TRAVEL_ROUTE).copy());
        tag.putFloat("AttitudeYaw", entityData.get(ATTITUDE_YAW));
        tag.putFloat("AttitudePitch", entityData.get(ATTITUDE_PITCH));
        tag.putLong("FuelUnits", fuelUnits());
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
        tag.putDouble("SatelliteFlightLaunchY", satelliteFlightLaunchY);
        tag.putBoolean("SatelliteHidden", satelliteHidden());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        readStructure(tag.getCompound("Rocket"));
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
                Math.max(SATELLITE_ASCENT_TICKS, SATELLITE_INSTALL_TICKS)
        );
        satelliteFlightLaunchY = tag.contains("SatelliteFlightLaunchY", Tag.TAG_DOUBLE)
                ? tag.getDouble("SatelliteFlightLaunchY")
                : getY();
        if (!Double.isFinite(satelliteFlightLaunchY)) satelliteFlightLaunchY = getY();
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
        entityData.set(SPACE_TRAVEL_TICKS, Math.clamp(tag.getInt("SpaceTravelTicks"), 0, spaceTravelDurationTicks()));
        float attitudeYaw = tag.contains("AttitudeYaw", Tag.TAG_FLOAT) ? tag.getFloat("AttitudeYaw") : getYRot();
        float attitudePitch = tag.contains("AttitudePitch", Tag.TAG_FLOAT) ? tag.getFloat("AttitudePitch") : getXRot();
        entityData.set(ATTITUDE_YAW, attitudeYaw);
        entityData.set(ATTITUDE_PITCH, attitudePitch);
        setRot(attitudeYaw, attitudePitch);
        entityData.set(STRUCTURE, writeStructure(false));
        entityData.set(FUEL, (int) Math.clamp(tag.getLong("FuelUnits"), 0, capacity() * 2L));
        entityData.set(PHASE, Math.clamp(tag.getInt("FlightPhase"), 0, RocketFlight.Phase.values().length - 1));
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
    }
}
