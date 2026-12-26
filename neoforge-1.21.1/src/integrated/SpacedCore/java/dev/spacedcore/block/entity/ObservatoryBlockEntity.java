package dev.spacedcore.block.entity;

import dev.oriontech.neoforge.laser.StoredHatchPower;

import dev.spacedcore.block.ObservatoryBlock;
import dev.spacedcore.block.EnergyInputHatchBlock;
import dev.spacedcore.block.FluidHatchBlock;
import dev.spacedcore.block.ItemBusBlock;
import dev.spacedcore.block.MachinePartSkin;
import dev.spacedcore.block.MachinePartStateProperties;
import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.menu.ObservatoryMenu;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.network.AsteroidPayload;
import dev.oriontech.neoforge.api.rdu.RduCapabilities;
import dev.oriontech.neoforge.api.rdu.RduStack;
import dev.oriontech.neoforge.api.rdu.RduStorage;
import dev.oriontech.neoforge.api.rdu.RduTypes;
import dev.spacedcore.multiblock.MultiblockPart;
import dev.spacedcore.multiblock.MultiblockDefinitions;
import dev.spacedcore.multiblock.MultiblockScanResult;
import dev.spacedcore.multiblock.MultiblockValidator;
import dev.spacedcore.multiblock.MachineDefinition;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.network.SpaceNetwork;
import dev.spacedcore.network.ObservatoryScreenStatePayload;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.CelestialMass;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.OrbitalResourceStore;
import dev.spacedcore.space.PlanetData;
import dev.spacedcore.space.PlanetSnapshot;
import dev.spacedcore.space.PlanetTeleporter;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import dev.spacedcore.space.ArtificialSatelliteData;
import dev.spacedcore.space.SpaceIndustryData;
import dev.spacedcore.space.SpaceSavedData;
import dev.spacedcore.space.SolarSystemCatalog;
import dev.spacedcore.space.StarSystemData;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Server-authoritative state machine for the observatory prototype. */
public final class ObservatoryBlockEntity extends BlockEntity implements MenuProvider, Container,
        net.neoforged.neoforge.client.extensions.IMenuProviderExtension {
    public static final int OBSERVATION_TIME = 200;
    public static final int ANALYSIS_TIME = 1_200;
    public static final int OPERATING_FE = 2048;
    private boolean powerBlocked;
    public static final int ANALYSIS_RDU_PER_SECOND = 2;
    public static final int MINING_TIME = 600;
    public static final int VIEW_SOLAR = 0;
    public static final int VIEW_EXOPLANET = 1;
    public static final int STATUS_NONE = 0;
    public static final int STATUS_DISCOVERED = 1;
    public static final int STATUS_EXPLORE_FAILED = 2;
    public static final int STATUS_MINED = 3;
    public static final int STATUS_BUILD_STARTED = 4;
    public static final int STATUS_BUILD_COMPLETE = 5;
    public static final int STATUS_BUILD_FAILED = 6;
    public static final int STATUS_TRANSPORT_STARTED = 7;
    public static final int STATUS_ORDER_STARTED = 8;
    public static final int STATUS_TRANSPORT_CANCELLED = 9;
    public static final int STATUS_SOLAR_PLANET_REVEALED = 10;
    public static final int STATUS_ORBIT_ENGRAVED = 11;
    public static final int STATUS_ANALYSIS_COMPLETE = 12;
    public static final int STATUS_ANALYSIS_FAILED = 13;
    public static final int BUILD_NONE = 0;
    public static final int BUILD_MINING_MEGASTRUCTURE = 1;
    public static final int BUILD_SYSTEM_LOGISTICS = 2;
    public static final int BUILD_SOLAR_LOGISTICS = 3;
    public static final int BUILD_CARGO_SHIP = 4;
    public static final int BUILD_TIME = 100;
    public static final int GROUND_ORDER_TIME = 200;
    public static final long CONSTRUCTION_ENERGY_PER_TICK = 4_096L;
    public static final long GROUND_LOGISTICS_ENERGY_PER_TICK = 32L;
    private static final int CONSTRUCTION_NBB_INGOTS = 64;
    private static final BigInteger[] CARGO_AMOUNTS_KG = {
            BigInteger.valueOf(1_000_000L),
            BigInteger.valueOf(1_000_000_000L),
            SpaceIndustryData.CARGO_SHIP_CAPACITY_KILOGRAMS
    };
    private static final BigInteger[] GROUND_ORDER_AMOUNTS_KG = {
            BigInteger.valueOf(64L),
            BigInteger.valueOf(1_000L),
            BigInteger.valueOf(1_000_000L)
    };

    private int observationProgress;
    private int analysisProgress;
    private int miningProgress;
    private boolean observing;
    private UUID discoverySource = UUID.randomUUID();
    private static final java.util.Set<ObservatoryBlockEntity> SCOPES =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final Set<String> discardedTypes = new LinkedHashSet<>();
    private long filterRevision;
    public long filterRevision() { return filterRevision; }
    public List<String> discardedTypes() { return List.copyOf(discardedTypes); }

    private boolean searchingAsteroid;
    private int autoSearchLimit;
    private UUID scanningAsteroid;
    private boolean analyzing;
    private boolean mining;
    private int view;
    private int selectedSystem;
    private int selectedPlanet;
    private int selectedMoon = -1;
    private String analysisSourceSystem = "";
    private String analysisSourcePlanet = "";
    private String analysisTargetSystem = "";
    private String analysisTargetPlanet = "";
    private String analysisTargetMoon = "";
    private int lastDiscoveredSystem = -1;
    private int status;
    private int lastIron;
    private int lastGold;
    private int lastTitanium;
    private int lastLithium;
    private boolean structureFormed;
    private int structureCheckTicker = 19;
    private boolean checkLegacyWires = true;
    private List<BlockPos> infrastructureParts = List.of();
    private List<BlockPos> skinnedInfrastructureParts = List.of();
    private int buildType;
    private int buildProgress;
    private String buildSystem = "";
    private String buildPlanet = "";
    private int selectedResourceIndex;
    private int selectedAmountMode;
    private int groundOrderProgress;
    private boolean downloadDataEnabled;
    @Nullable
    private UUID selectedSatelliteUuid;
    private boolean screenStateInitialized;
    private int screenFocusSystemIndex = -1;
    private int screenSelectedSolarPlanet = SolarSystemCatalog.EARTH_INDEX;
    private double screenLocalZoom = 5.0D;
    private double screenOverviewZoom = 2.8D;
    private double screenOverviewCenterX;
    private double screenOverviewCenterY;
    private double screenLocalCenterXAu;
    private double screenLocalCenterYAu;
    private int screenLockedPlanetSystem = Integer.MIN_VALUE;
    private int screenLockedPlanetIndex = -1;
    private int screenTrackingOffsetX;
    private int screenTrackingOffsetY;
    private int screenLocallySelectedSystem = Integer.MIN_VALUE;
    private int screenLocallySelectedPlanet;
    private int screenSelectedBody = 1;
    private int screenSelectedMoonIndex;
    @Nullable
    private UUID screenSelectedSatelliteUuid;
    private int screenOverviewReturnSystem = Integer.MIN_VALUE;
    private int screenCatalogScroll;
    private boolean screenCatalogCollapsed;
    private boolean screenAsteroidMode;
    @Nullable private UUID screenAsteroid;
    @Nullable private UUID screenFlight;
    private CelestialMass.Unit screenMassUnit = CelestialMass.Unit.KILOGRAM;
    private int screenConstructionAction = BUILD_MINING_MEGASTRUCTURE;
    private int screenDeliveryAction = ObservatoryMenu.BUTTON_START_TRANSPORT;
    private String groundOrderResource = "";
    private BigInteger groundOrderRemainingItems = BigInteger.ZERO;
    private final NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);

    public ObservatoryBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.OBSERVATORY_BLOCK_ENTITY.get(), pos, state);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel && (searchingAsteroid || scanningAsteroid != null)) SCOPES.add(this);
        dev.spacedcore.snet.SNet.changed(level, worldPosition);
    }

    @Override public void setRemoved() {
        if (level instanceof ServerLevel) SCOPES.remove(this);
        dev.spacedcore.snet.SNet.changed(level, worldPosition);
        super.setRemoved();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ObservatoryBlockEntity observatory) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (observatory.controllerKind() == ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER) {
            observatory.serverTickDataTower(serverLevel);
            return;
        }
        if (observatory.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY) {
            observatory.serverTickInfrastructure(serverLevel);
            return;
        }
        if (++observatory.structureCheckTicker >= 20) {
            observatory.structureCheckTicker = 0;
            observatory.validateInfrastructure(serverLevel);
        }
        observatory.powerBlocked = false;
        if (!observatory.structureFormed) {
            observatory.observing = false;
            observatory.searchingAsteroid = false;
            observatory.scanningAsteroid = null;
            observatory.analyzing = false;
            observatory.mining = false;
            observatory.observationProgress = 0;
            observatory.analysisProgress = 0;
            observatory.miningProgress = 0;
            observatory.setMachineActive(serverLevel, false);
            return;
        }
        boolean working = observatory.observing || observatory.analyzing || observatory.mining;
        observatory.powerBlocked = working && !observatory.consumeInfrastructureEnergy(serverLevel, OPERATING_FE);
        observatory.setMachineActive(serverLevel, working && !observatory.powerBlocked);
        if (!working || observatory.powerBlocked) return;

        int workTicks = OrbitDimensions.isOrbit(serverLevel.dimension()) ? 2 : 1;
        int previousAnalysis = observatory.analysisProgress;
        if (observatory.observing) observatory.observationProgress += workTicks;
        if (observatory.analyzing) observatory.analysisProgress += workTicks;
        if (observatory.searchingAsteroid || observatory.scanningAsteroid != null) {
            observatory.tickAsteroid(serverLevel);
            return;
        }
        if (observatory.analyzing) {
            // Charge once per second of analysis work, including saves resumed on an odd tick.
            if (observatory.analysisProgress / 20 > previousAnalysis / 20
                    && !observatory.consumeAnalysisData(ANALYSIS_RDU_PER_SECOND)) {
                observatory.analyzing = false;
                observatory.analysisProgress = 0;
                observatory.status = STATUS_ANALYSIS_FAILED;
                observatory.clearAnalysisSelection();
                observatory.setChanged();
                return;
            }
            if (observatory.analysisProgress >= ANALYSIS_TIME) {
                SpaceSavedData space = SpaceSavedData.get(serverLevel);
                AnalysisTarget target = observatory.storedAnalysisTarget();
                if (target != null) {
                    space.markAnalyzed(target.systemName(), target.planetName(), target.moonName());
                    observatory.status = STATUS_ANALYSIS_COMPLETE;
                    observatory.broadcastCatalog(serverLevel, space);
                } else {
                    observatory.status = STATUS_ANALYSIS_FAILED;
                }
                observatory.analyzing = false;
                observatory.analysisProgress = 0;
                observatory.clearAnalysisSelection();
                observatory.setChanged();
                return;
            }
            observatory.setChanged();
            return;
        }
        if (observatory.observing && observatory.observationProgress >= OBSERVATION_TIME) {
            SpaceSavedData space = SpaceSavedData.get(serverLevel);
            if (observatory.view == VIEW_SOLAR && space.hasUnrevealedSolarPlanet()) {
                int revealedIndex = space.revealNextSolarPlanet();
                if (revealedIndex >= 0) {
                    observatory.selectedPlanet = revealedIndex;
                    observatory.observationProgress = 0;
                    observatory.status = STATUS_SOLAR_PLANET_REVEALED;
                    observatory.observing = space.hasUnrevealedSolarPlanet();
                    observatory.broadcastCatalog(serverLevel, space);
                    observatory.setChanged();
                    if (observatory.observing) {
                        return;
                    }
                }
            }
            if (!observatory.observing) {
                return;
            }
            StarSystemData discovered = space.discoverSystem(serverLevel.getRandom());
            int discoveredIndex = discovered == null ? -1 : space.systems().indexOf(discovered);
            observatory.lastDiscoveredSystem = discoveredIndex;
            if (discoveredIndex >= 0) {
                observatory.selectedSystem = discoveredIndex;
            }
            observatory.selectedPlanet = 0;
            observatory.view = VIEW_EXOPLANET;
            observatory.observing = false;
            observatory.observationProgress = 0;
            observatory.status = STATUS_DISCOVERED;
            for (ServerPlayer player : serverLevel.players()) {
                if (player.containerMenu instanceof ObservatoryMenu) {
                    SpaceNetwork.sendCatalog(player, space);
                }
            }
            observatory.setChanged();
        }
        if (observatory.mining && ++observatory.miningProgress >= MINING_TIME) {
            Map<String, Integer> result = SpaceSavedData.get(serverLevel).minePlanet(
                    observatory.selectedSystem,
                    observatory.selectedPlanet,
                    serverLevel.getRandom()
            );
            observatory.lastIron = result.getOrDefault("iron", 0);
            observatory.lastGold = result.getOrDefault("gold", 0);
            observatory.lastTitanium = result.getOrDefault("titanium", 0);
            observatory.lastLithium = result.getOrDefault("lithium", 0);
            observatory.mining = false;
            observatory.miningProgress = 0;
            observatory.status = STATUS_MINED;
            observatory.setChanged();
        }
    }

    private void serverTickInfrastructure(ServerLevel level) {
        if (++this.structureCheckTicker >= 20 || this.infrastructureParts.isEmpty()) {
            this.structureCheckTicker = 0;
            this.validateInfrastructure(level);
            SpaceSavedData space = SpaceSavedData.get(level);
            for (ServerPlayer player : level.players()) {
                if (player.containerMenu instanceof ObservatoryMenu) {
                    SpaceNetwork.sendCatalog(player, space);
                }
            }
        }
        if (!this.structureFormed) {
            return;
        }
        if (this.controllerKind() == ObservatoryBlock.Kind.SPACE_CENTER) {
            this.tickConstruction(level);
        } else if (this.controllerKind() == ObservatoryBlock.Kind.GROUND_LOGISTICS) {
            this.tickGroundOrder(level);
        }
    }

    private void serverTickDataTower(ServerLevel level) {
        if (++this.structureCheckTicker >= 20) {
            this.structureCheckTicker = 0;
            this.validateInfrastructure(level);
            SpaceSavedData space = SpaceSavedData.get(level);
            for (ServerPlayer player : level.players()) {
                if (player.containerMenu instanceof ObservatoryMenu) {
                    SpaceNetwork.sendCatalog(player, space);
                }
            }
        }
        // A newly linked satellite can have buffered data even between production ticks.
        powerBlocked = false;
        setMachineActive(level, structureFormed && downloadData(level) > 0);
    }

    private void tickConstruction(ServerLevel level) {
        if (this.buildType == BUILD_NONE) {
            return;
        }
        if (!this.consumeInfrastructureEnergy(level, CONSTRUCTION_ENERGY_PER_TICK)) {
            return;
        }
        this.buildProgress++;
        if (this.buildProgress < BUILD_TIME) {
            this.setChanged();
            return;
        }
        SpaceSavedData space = SpaceSavedData.get(level);
        boolean completed = switch (this.buildType) {
            case BUILD_MINING_MEGASTRUCTURE -> {
                PlanetData planet = this.findPlanet(space, this.buildSystem, this.buildPlanet);
                yield space.industry().installMiningSite(planet);
            }
            case BUILD_SYSTEM_LOGISTICS ->
                    space.industry().installLogisticsCenter(this.findPlanet(space, this.buildSystem, this.buildPlanet));
            case BUILD_SOLAR_LOGISTICS -> space.industry().installSolarLogisticsCenter();
            case BUILD_CARGO_SHIP -> space.industry().launchCargoShip();
            default -> false;
        };
        this.status = completed ? STATUS_BUILD_COMPLETE : STATUS_BUILD_FAILED;
        this.buildType = BUILD_NONE;
        this.buildProgress = 0;
        this.buildSystem = "";
        this.buildPlanet = "";
        space.setDirty();
        this.setChanged();
        this.broadcastCatalog(level, space);
    }

    private void tickGroundOrder(ServerLevel level) {
        if (this.groundOrderProgress > 0) {
            if (!this.consumeInfrastructureEnergy(level, GROUND_LOGISTICS_ENERGY_PER_TICK)) {
                return;
            }
            this.groundOrderProgress++;
            if (this.groundOrderProgress < GROUND_ORDER_TIME) {
                this.setChanged();
                return;
            }
            this.groundOrderProgress = 0;
            this.setChanged();
        }
        if (this.groundOrderRemainingItems.signum() <= 0 || this.groundOrderResource.isBlank()) {
            return;
        }
        Item outputItem = resourceItem(this.groundOrderResource);
        if (outputItem == Items.AIR) {
            this.groundOrderRemainingItems = BigInteger.ZERO;
            this.groundOrderResource = "";
            this.status = STATUS_BUILD_FAILED;
            this.setChanged();
            return;
        }
        int offered = this.groundOrderRemainingItems.min(BigInteger.valueOf(64L)).intValue();
        int inserted = this.insertOutput(new ItemStack(outputItem, offered));
        if (inserted > 0) {
            this.groundOrderRemainingItems = this.groundOrderRemainingItems.subtract(BigInteger.valueOf(inserted));
            if (this.groundOrderRemainingItems.signum() == 0) {
                this.groundOrderResource = "";
            }
            this.setChanged();
        }
    }

    public ObservatoryBlock.Kind controllerKind() {
        return this.getBlockState().getBlock() instanceof ObservatoryBlock block
                ? block.kind()
                : ObservatoryBlock.Kind.OBSERVATORY;
    }

    private void setMachineActive(ServerLevel level, boolean active) {
        BlockState state = level.getBlockState(this.worldPosition);
        if (!state.hasProperty(ObservatoryBlock.ACTIVE)
                || state.getValue(ObservatoryBlock.ACTIVE) == active) {
            return;
        }
        level.setBlock(
                this.worldPosition,
                state.setValue(ObservatoryBlock.ACTIVE, active),
                Block.UPDATE_CLIENTS
        );
    }

    /** Rechecks the controller's current multiblock and returns whether it is operational. */
    public boolean validateStructure(ServerLevel level) {
        this.validateInfrastructure(level);
        return this.structureFormed;
    }

    private void validateInfrastructure(ServerLevel level) {
        ObservatoryBlock.Kind kind = this.controllerKind();
        if (kind == ObservatoryBlock.Kind.OBSERVATORY
                || kind == ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER) {
            if (checkLegacyWires) {
                checkLegacyWires = false;
                dev.spacedcore.snet.SNet.disconnectLegacyWires(level, worldPosition);
            }
            ResourceLocation definitionId = kind == ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER
                    ? NFContent.CELESTIAL_CONTROL_TOWER_ID
                    : NFContent.OBSERVATORY_ID;
            MachineDefinition definition = MultiblockDefinitions.get(definitionId).orElse(null);
            if (definition == null) {
                this.structureFormed = false;
                this.infrastructureParts = List.of();
                this.updateCamoParts(level, List.of());
                this.setChanged();
                return;
            }
            Direction facing = this.getBlockState().getValue(ObservatoryBlock.FACING);
            MultiblockScanResult result = MultiblockValidator.validate(
                    level,
                    this.worldPosition,
                    facing,
                    definition
            );
            this.structureFormed = result.formed();
            this.infrastructureParts = result.partPositions();
            this.updateCamoParts(level, this.structureFormed ? this.infrastructureParts : List.of());
            if (!this.structureFormed) {
                this.observing = false;
                this.searchingAsteroid = false;
                this.scanningAsteroid = null;
                this.analyzing = false;
                this.mining = false;
                this.observationProgress = 0;
                this.analysisProgress = 0;
                this.miningProgress = 0;
                this.clearAnalysisSelection();
            }
            this.setChanged();
            return;
        }
        int size = kind == ObservatoryBlock.Kind.SPACE_CENTER ? 5 : 3;
        int center = size / 2;
        Block casing = kind == ObservatoryBlock.Kind.SPACE_CENTER
                ? NFContent.SPACE_CENTER_CASING.get()
                : NFContent.GROUND_LOGISTICS_CASING.get();
        Direction facing = this.getBlockState().getValue(ObservatoryBlock.FACING);
        List<BlockPos> parts = new ArrayList<>();
        int energyInputs = 0;
        int itemInputs = 0;
        int itemOutputs = 0;
        boolean valid = true;

        for (int y = 0; y < size; y++) {
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    BlockPos worldPos = MultiblockValidator.toWorldPos(
                            this.worldPosition, facing, new BlockPos(center, center, 0), x, y, z
                    );
                    boolean controller = x == center && y == center && z == 0;
                    if (controller) {
                        continue;
                    }
                    boolean shell = x == 0 || x == size - 1 || y == 0 || y == size - 1 || z == 0 || z == size - 1;
                    if (!shell) {
                        valid &= level.getBlockState(worldPos).isAir();
                        continue;
                    }
                    BlockState checkedState = level.getBlockState(worldPos);
                    if (checkedState.is(casing)) {
                        continue;
                    }
                    PartRole role = infrastructureRole(level, worldPos, checkedState);
                    if (role == null) {
                        valid = false;
                        continue;
                    }
                    boolean allowed = kind == ObservatoryBlock.Kind.SPACE_CENTER
                            ? role == PartRole.ENERGY_INPUT || role == PartRole.ITEM_INPUT
                            : role == PartRole.ENERGY_INPUT || role == PartRole.ITEM_OUTPUT || role == PartRole.FLUID_OUTPUT;
                    if (!allowed) {
                        valid = false;
                        continue;
                    }
                    parts.add(worldPos.immutable());
                    if (role == PartRole.ENERGY_INPUT) {
                        energyInputs++;
                    } else if (role == PartRole.ITEM_INPUT) {
                        itemInputs++;
                    } else if (role == PartRole.ITEM_OUTPUT) {
                        itemOutputs++;
                    }
                }
            }
        }
        valid &= energyInputs >= 1;
        valid &= kind != ObservatoryBlock.Kind.SPACE_CENTER || itemInputs >= 1;
        valid &= kind != ObservatoryBlock.Kind.GROUND_LOGISTICS || itemOutputs >= 1;
        this.structureFormed = valid;
        this.infrastructureParts = valid ? List.copyOf(parts) : List.of();
        this.updateCamoParts(level, this.infrastructureParts);
        this.setChanged();
    }

    private void updateCamoParts(ServerLevel level, List<BlockPos> nextParts) {
        MachinePartSkin skin = switch (this.controllerKind()) {
            case OBSERVATORY -> MachinePartSkin.OBSERVATORY;
            case CELESTIAL_CONTROL_TOWER -> MachinePartSkin.CELESTIAL_CONTROL_TOWER;
            default -> MachinePartSkin.NONE;
        };
        for (BlockPos previous : this.skinnedInfrastructureParts) {
            if (!nextParts.contains(previous)) {
                setPartSkin(level, previous, MachinePartSkin.NONE, null);
            }
        }
        ResourceLocation casing = switch (this.controllerKind()) {
            case OBSERVATORY, CELESTIAL_CONTROL_TOWER -> NFContent.ASTRONOMICAL_CASING.getId();
            case SPACE_CENTER -> NFContent.SPACE_CENTER_CASING.getId();
            case GROUND_LOGISTICS -> NFContent.GROUND_LOGISTICS_CASING.getId();
        };
        for (BlockPos part : nextParts) setPartSkin(level, part, skin, casing);
        this.skinnedInfrastructureParts = List.copyOf(nextParts);
    }

    private void setPartSkin(ServerLevel level, BlockPos pos, MachinePartSkin skin, @Nullable ResourceLocation casing) {
        if (!level.hasChunkAt(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) instanceof dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity hatch) {
            if (hatch instanceof dev.spacedcore.snet.SNetHatch.Entity port) port.bind(this, casing != null);
            hatch.setMultiblockCasing(casing);
            return;
        }
        if (skin == MachinePartSkin.NONE && casing != null) return;
        if (!state.hasProperty(MachinePartStateProperties.MACHINE_SKIN)
                || state.getValue(MachinePartStateProperties.MACHINE_SKIN) == skin) {
            return;
        }
        level.setBlock(pos, state.setValue(MachinePartStateProperties.MACHINE_SKIN, skin), Block.UPDATE_CLIENTS);
    }

    public void clearCamoParts(Level level) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        for (BlockPos part : this.skinnedInfrastructureParts) {
            setPartSkin(serverLevel, part, MachinePartSkin.NONE, null);
        }
        this.skinnedInfrastructureParts = List.of();
    }

    @Nullable
    private static PartRole infrastructureRole(ServerLevel level, BlockPos pos, BlockState state) {
        var entity = level.getBlockEntity(pos);
        if (entity instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity bus) {
            return MultiblockValidator.itemRole(bus);
        }
        if (entity instanceof MultiblockPart part && part.isAvailableForMultiblock()) {
            return part.role();
        }
        Block block = state.getBlock();
        if (block instanceof EnergyInputHatchBlock || block instanceof dev.oriontech.neoforge.laser.LaserPorts.Input) {
            return PartRole.ENERGY_INPUT;
        }
        if (block instanceof ItemBusBlock itemBus) {
            return itemBus.role();
        }
        if (block instanceof FluidHatchBlock fluidHatch) {
            return fluidHatch.role();
        }
        return null;
    }

    private boolean startConstruction(ServerLevel level, int requestedType) {
        if (this.controllerKind() != ObservatoryBlock.Kind.SPACE_CENTER
                || !this.structureFormed || this.buildType != BUILD_NONE) {
            return false;
        }
        SpaceSavedData space = SpaceSavedData.get(level);
        StarSystemData system = this.view == VIEW_EXOPLANET ? space.system(this.selectedSystem) : null;
        PlanetData planet = system == null ? null : system.planet(this.selectedPlanet);
        boolean targetValid = switch (requestedType) {
            case BUILD_MINING_MEGASTRUCTURE -> planet != null
                    && system.fixedCatalogId().isBlank()
                    && !planet.generationSettings().type().getPath().equals("gas_giant")
                    && space.industry().miningSite(planet.name()) == null;
            case BUILD_SYSTEM_LOGISTICS -> planet != null
                    && system.fixedCatalogId().isBlank()
                    && space.industry().logisticsCenter(planet.name()) == null;
            case BUILD_SOLAR_LOGISTICS -> !space.industry().solarLogisticsInstalled();
            case BUILD_CARGO_SHIP -> space.industry().cargoShips() == 0;
            default -> false;
        };
        if (!targetValid || !this.consumeConstructionItems()) {
            this.status = STATUS_BUILD_FAILED;
            this.setChanged();
            return false;
        }
        this.buildType = requestedType;
        this.buildProgress = 0;
        this.buildSystem = system == null ? "" : system.name();
        this.buildPlanet = planet == null ? "" : planet.name();
        this.status = STATUS_BUILD_STARTED;
        this.setChanged();
        return true;
    }

    private boolean startCargoTransport(ServerLevel level, boolean creative) {
        if (this.controllerKind() != ObservatoryBlock.Kind.SPACE_CENTER || !this.structureFormed
                || this.view != VIEW_EXOPLANET) {
            return false;
        }
        SpaceSavedData space = SpaceSavedData.get(level);
        StarSystemData system = space.system(this.selectedSystem);
        if (system == null) {
            return false;
        }
        PlanetData planet = system.planet(this.selectedPlanet);
        if (planet == null) {
            return false;
        }
        OrbitalResourceStore storage = space.industry().logisticsCenter(planet.name());
        List<String> resources = resourceKeys(storage == null ? Map.of() : storage.contents());
        if (resources.isEmpty()) {
            return false;
        }
        this.selectedResourceIndex = Math.floorMod(this.selectedResourceIndex, resources.size());
        BigInteger amount = CARGO_AMOUNTS_KG[Math.floorMod(this.selectedAmountMode, CARGO_AMOUNTS_KG.length)];
        boolean started = space.industry().startTransport(
                system.name(),
                planet.name(),
                resources.get(this.selectedResourceIndex),
                amount,
                system.distanceFromEarthLightYears(),
                creative
        );
        if (started) {
            this.status = STATUS_TRANSPORT_STARTED;
            space.setDirty();
            this.broadcastCatalog(level, space);
            this.setChanged();
        }
        return started;
    }

    private boolean startGroundOrder(ServerLevel level) {
        if (this.controllerKind() != ObservatoryBlock.Kind.GROUND_LOGISTICS || !this.structureFormed
                || this.groundOrderProgress > 0 || this.groundOrderRemainingItems.signum() > 0) {
            return false;
        }
        SpaceSavedData space = SpaceSavedData.get(level);
        OrbitalResourceStore solar = space.industry().solarStorage();
        List<String> resources = resourceKeys(solar.contents());
        if (!space.industry().solarLogisticsInstalled() || resources.isEmpty()) {
            return false;
        }
        this.selectedResourceIndex = Math.floorMod(this.selectedResourceIndex, resources.size());
        String resource = resources.get(this.selectedResourceIndex);
        BigInteger requested = GROUND_ORDER_AMOUNTS_KG[
                Math.floorMod(this.selectedAmountMode, GROUND_ORDER_AMOUNTS_KG.length)
        ];
        if (resourceItem(resource) == Items.AIR || solar.amount(resource).compareTo(requested) < 0) {
            return false;
        }
        BigInteger removed = solar.remove(resource, requested);
        if (removed.signum() <= 0) {
            return false;
        }
        this.groundOrderResource = resource;
        this.groundOrderRemainingItems = removed;
        this.groundOrderProgress = 1;
        this.status = STATUS_ORDER_STARTED;
        space.setDirty();
        this.broadcastCatalog(level, space);
        this.setChanged();
        return true;
    }

    private boolean consumeConstructionItems() {
        Item nbb = NFContent.materialIngot(NFMaterial.NBB_ALLOY).get();
        int available = 0;
        for (var bus : this.itemBuses(PartRole.ITEM_INPUT)) {
            available += bus.extractMatching(nbb, CONSTRUCTION_NBB_INGOTS - available, true);
            if (available >= CONSTRUCTION_NBB_INGOTS) {
                break;
            }
        }
        if (available < CONSTRUCTION_NBB_INGOTS) {
            return false;
        }
        int remaining = CONSTRUCTION_NBB_INGOTS;
        for (var bus : this.itemBuses(PartRole.ITEM_INPUT)) {
            remaining -= bus.extractMatching(nbb, remaining, false);
            if (remaining <= 0) {
                return true;
            }
        }
        return false;
    }

    private boolean consumeInfrastructureEnergy(ServerLevel level, long amount) {
        long available = 0L;
        List<StoredHatchPower> hatches = this.energyHatches();
        for (StoredHatchPower hatch : hatches) {
            long stored = hatch.storedEnergy();
            available = available > Long.MAX_VALUE - stored ? Long.MAX_VALUE : available + stored;
        }
        if (available < amount) {
            return false;
        }
        long remaining = amount;
        for (StoredHatchPower hatch : hatches) {
            long used = Math.min(remaining, hatch.storedEnergy());
            if (used > 0) {
                hatch.consumeEnergy(used, false);
                remaining -= used;
            }
            if (remaining <= 0) {
                return true;
            }
        }
        return false;
    }

    private int insertOutput(ItemStack stack) {
        int remaining = stack.getCount();
        for (var bus : this.itemBuses(PartRole.ITEM_OUTPUT)) {
            ItemStack remainder = bus.insertFromController(stack.copyWithCount(remaining));
            remaining = remainder.getCount();
            if (remaining <= 0) {
                break;
            }
        }
        return stack.getCount() - remaining;
    }

    private List<dev.kmutliblock.block.entity.ItemBusBlockEntity> itemBuses(PartRole role) {
        if (level == null) return List.of();
        var result = new ArrayList<dev.kmutliblock.block.entity.ItemBusBlockEntity>();
        for (BlockPos pos : infrastructureParts) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity bus
                    && !bus.isRemoved() && MultiblockValidator.itemRole(bus) == role) result.add(bus);
        }
        return result;
    }

    private List<RduStorage> dataHatches() {
        if (level == null) return List.of();
        List<RduStorage> result = new ArrayList<>();
        for (BlockPos pos : infrastructureParts) {
            if (!level.hasChunkAt(pos)) continue;
            var storage = level.getCapability(RduCapabilities.BLOCK, pos, null);
            if (storage != null) result.add(storage);
        }
        return result;
    }

    private List<StoredHatchPower> energyHatches() {
        if (this.level == null) {
            return List.of();
        }
        List<StoredHatchPower> result = new ArrayList<>();
        for (BlockPos pos : this.infrastructureParts) {
            if (this.level.hasChunkAt(pos) && this.level.getBlockEntity(pos) instanceof StoredHatchPower hatch) {
                result.add(hatch);
            }
        }
        return result;
    }

    private static StarSystemData findSystem(SpaceSavedData space, String name) {
        return space.systems().stream().filter(system -> system.name().equals(name)).findFirst().orElse(null);
    }

    private PlanetData findPlanet(SpaceSavedData space, String systemName, String planetName) {
        StarSystemData system = findSystem(space, systemName);
        return system == null ? null : system.planets().stream()
                .filter(planet -> planet.name().equals(planetName))
                .findFirst().orElse(null);
    }

    private void broadcastCatalog(ServerLevel level, SpaceSavedData space) {
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            SpaceNetwork.sendCatalog(player, space);
        }
    }

    private static final Set<String> REMOVED_RESOURCE_ITEMS =
            Set.of("lead", "uranium", "lithium", "postium", "steel", "titanium", "beryllium");

    private static List<String> resourceKeys(Map<String, BigInteger> contents) {
        return contents.entrySet().stream()
                .filter(entry -> entry.getValue().signum() > 0)
                .map(Map.Entry::getKey)
                .filter(resource -> !REMOVED_RESOURCE_ITEMS.contains(resource))
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    private static Item resourceItem(String resource) {
        return switch (resource) {
            case "iron" -> Items.RAW_IRON;
            case "copper" -> Items.RAW_COPPER;
            case "gold" -> Items.RAW_GOLD;
            case "redstone" -> Items.REDSTONE;
            case "lead", "uranium", "lithium", "postium", "steel", "titanium", "beryllium" -> Items.AIR;
            case "monazite" -> BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("orionstech:monazite_raw_ore")).orElse(Items.AIR);
            default -> {
                try {
                    yield NFContent.materialIngot(NFMaterial.byId(resource)).get();
                } catch (RuntimeException ignored) {
                    ResourceLocation id = ResourceLocation.tryParse(resource);
                    yield id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
                }
            }
        };
    }

    @Override
    public Component getDisplayName() {
        return this.getBlockState().getBlock().getName();
    }

    @Override
    public int getContainerSize() {
        return this.items.size();
    }

    @Override
    public boolean isEmpty() {
        return this.items.get(0).isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot == 0 ? this.items.get(0) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot != 0) return ItemStack.EMPTY;
        ItemStack result = ContainerHelper.removeItem(this.items, slot, amount);
        if (!result.isEmpty()) this.setChanged();
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (slot != 0) return ItemStack.EMPTY;
        ItemStack result = this.items.get(0);
        this.items.set(0, ItemStack.EMPTY);
        return result;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot != 0) return;
        this.items.set(0, stack.isEmpty() || stack.getItem() instanceof RocketLinkerItem
                ? stack.copyWithCount(Math.min(1, stack.getCount()))
                : ItemStack.EMPTY);
        this.setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == 0 && stack.getItem() instanceof RocketLinkerItem;
    }

    @Override
    public boolean stillValid(Player player) {
        return !this.isRemoved()
                && this.level != null
                && player.distanceToSqr(
                        this.worldPosition.getX() + 0.5D,
                        this.worldPosition.getY() + 0.5D,
                        this.worldPosition.getZ() + 0.5D
                ) <= 64.0D;
    }

    @Override
    public void clearContent() {
        this.items.set(0, ItemStack.EMPTY);
        this.setChanged();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        if (player instanceof ServerPlayer serverPlayer && this.level instanceof ServerLevel serverLevel) {
            this.validateStructure(serverLevel);
            SpaceNetwork.sendCatalog(serverPlayer, SpaceSavedData.get(serverLevel));
        }
        return new ObservatoryMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, net.minecraft.network.RegistryFriendlyByteBuf buffer) {
        ((ObservatoryMenu) menu).writeView(buffer);
    }

    public ObservatoryScreenStatePayload screenStatePayload(int containerId) {
        return new ObservatoryScreenStatePayload(
                containerId,
                this.screenStateInitialized,
                this.screenFocusSystemIndex,
                this.screenSelectedSolarPlanet,
                this.screenLocalZoom,
                this.screenOverviewZoom,
                this.screenOverviewCenterX,
                this.screenOverviewCenterY,
                this.screenLocalCenterXAu,
                this.screenLocalCenterYAu,
                this.screenLockedPlanetSystem,
                this.screenLockedPlanetIndex,
                this.screenTrackingOffsetX,
                this.screenTrackingOffsetY,
                this.screenLocallySelectedSystem,
                this.screenLocallySelectedPlanet,
                this.screenSelectedBody,
                this.screenSelectedMoonIndex,
                this.screenSelectedSatelliteUuid == null ? "" : this.screenSelectedSatelliteUuid.toString(),
                this.screenOverviewReturnSystem,
                this.screenCatalogScroll,
                this.screenCatalogCollapsed,
                this.screenAsteroidMode,
                this.screenAsteroid,
                this.screenFlight,
                this.screenMassUnit,
                this.screenConstructionAction,
                this.screenDeliveryAction
        );
    }

    public void setScreenState(ObservatoryScreenStatePayload payload) {
        this.screenStateInitialized = payload.initialized();
        this.screenFocusSystemIndex = clamp(payload.focusSystemIndex(), -2, 16_384);
        this.screenSelectedSolarPlanet = clamp(payload.selectedSolarPlanet(), 0, 1_024);
        this.screenLocalZoom = finiteClamp(payload.localZoom(), 0.001D, 2_000_000.0D, 5.0D);
        this.screenOverviewZoom = finiteClamp(payload.overviewZoom(), 0.01D, 1_000.0D, 2.8D);
        this.screenOverviewCenterX = finiteClamp(payload.overviewCenterX(), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenOverviewCenterY = finiteClamp(payload.overviewCenterY(), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenLocalCenterXAu = finiteClamp(payload.localCenterXAu(), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenLocalCenterYAu = finiteClamp(payload.localCenterYAu(), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenLockedPlanetSystem = clamp(payload.lockedPlanetSystem(), Integer.MIN_VALUE, 16_384);
        this.screenLockedPlanetIndex = clamp(payload.lockedPlanetIndex(), -1, 1_024);
        this.screenTrackingOffsetX = clamp(payload.trackingOffsetX(), -1_000_000, 1_000_000);
        this.screenTrackingOffsetY = clamp(payload.trackingOffsetY(), -1_000_000, 1_000_000);
        this.screenLocallySelectedSystem = clamp(payload.locallySelectedSystem(), Integer.MIN_VALUE, 16_384);
        this.screenLocallySelectedPlanet = clamp(payload.locallySelectedPlanet(), 0, 1_024);
        this.screenSelectedBody = clamp(payload.selectedBody(), 0, 2);
        this.screenSelectedMoonIndex = clamp(payload.selectedMoonIndex(), 0, 1_024);
        this.screenSelectedSatelliteUuid = parseUuid(payload.selectedSatelliteUuid());
        this.selectedSatelliteUuid = this.screenSelectedSatelliteUuid;
        this.screenOverviewReturnSystem = clamp(payload.overviewReturnSystem(), Integer.MIN_VALUE, 16_384);
        this.screenCatalogScroll = clamp(payload.catalogScroll(), 0, 1_024);
        this.screenCatalogCollapsed = payload.catalogCollapsed();
        this.screenAsteroidMode = payload.asteroidMode() && this.screenFocusSystemIndex == -1
                && this.controllerKind() == ObservatoryBlock.Kind.OBSERVATORY;
        this.screenAsteroid = payload.selectedAsteroid();
        this.screenFlight = payload.selectedFlight();
        this.screenMassUnit = payload.massUnit();
        this.setScreenActions(payload.constructionAction(), payload.deliveryAction());
        this.setChanged();
    }

    private void setScreenActions(int construction, int delivery) {
        this.screenConstructionAction = clamp(construction, BUILD_MINING_MEGASTRUCTURE, BUILD_CARGO_SHIP);
        this.screenDeliveryAction = switch (delivery) {
            case ObservatoryMenu.BUTTON_START_CREATIVE_TRANSPORT, ObservatoryMenu.BUTTON_CANCEL_TRANSPORT -> delivery;
            default -> ObservatoryMenu.BUTTON_START_TRANSPORT;
        };
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double finiteClamp(double value, double minimum, double maximum, double fallback) {
        return Double.isFinite(value) ? Math.max(minimum, Math.min(maximum, value)) : fallback;
    }

    @Nullable
    private static UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public UUID discoverySource() { return discoverySource; }
    public boolean availableForMissions() {
        return structureFormed && controllerKind() == ObservatoryBlock.Kind.OBSERVATORY;
    }

    public String missionStatus() {
        if (!structureFormed) return "unformed";
        if (searchingAsteroid) return "search";
        if (scanningAsteroid != null) return "scan";
        return observing || analyzing || mining ? "busy" : "ready";
    }

    public void requestSurvey(dev.spacedcore.space.AsteroidBelt belt, int limit) {
        if (!availableForMissions() || observing || analyzing || mining) return;
        // A newly placed scope can be asked to search before its deferred onLoad callback.
        SCOPES.add(this);
        int pending = 0;
        var scans = new java.util.HashSet<UUID>();
        for (var scope : SCOPES) {
            if (scope.isRemoved() || scope.level == null || scope.level.getServer() != level.getServer()) continue;
            if (scope.searchingAsteroid) pending++;
            if (scope.scanningAsteroid != null) scans.add(scope.scanningAsteroid);
        }
        int active = 0;
        for (var body : belt.bodies()) {
            if (body.exhausted()) continue;
            active++;
            if (!body.scanned() && !scans.contains(body.id())) {
                scanningAsteroid = body.id();
                analyzing = true;
                analysisProgress = 0;
                status = STATUS_NONE;
                setChanged();
                return;
            }
        }
        if (!belt.full() && (limit == 0 || active + pending < limit)) {
            autoSearchLimit = limit;
            searchingAsteroid = observing = true;
            observationProgress = 0;
            status = STATUS_NONE;
            setChanged();
        }
    }

    public void asteroidAction(ServerPlayer player, AsteroidPayload.Action action) {
        if (!(level instanceof ServerLevel server) || controllerKind() != ObservatoryBlock.Kind.OBSERVATORY
                || !structureFormed || player.isSpectator()) return;
        var belt = SpaceSavedData.asteroidBelt(server);
        if (action.operation() == AsteroidPayload.DELETE_SCANNED) {
            if (player.mayBuild() && validateStructure(server)) belt.deleteScanned(action.typeId());
            return;
        }
        if (action.operation() == AsteroidPayload.PIN || action.operation() == AsteroidPayload.UNPIN) {
            String type = action.typeId();
            if (type.isEmpty() || !player.mayBuild() || !validateStructure(server)) return;
            boolean changed = action.operation() == AsteroidPayload.PIN
                    ? (dev.spacedcore.space.AsteroidConfig.typeIds().contains(type)
                        || belt.bodies().stream().anyMatch(entry -> entry.scanned() && entry.type().id().equals(type)))
                        && discardedTypes.add(type)
                    : discardedTypes.remove(type);
            if (changed) {
                filterRevision++;
                setChanged();
            }
            return;
        }
        if (observing || analyzing || mining || !validateStructure(server)) return;
        var body = belt.get(action.id());
        SCOPES.add(this);
        switch (action.operation()) {
            case AsteroidPayload.SEARCH -> {
                if (belt.full()) return;
                autoSearchLimit = 0;
                searchingAsteroid = observing = true;
                observationProgress = 0;
                status = STATUS_NONE;
            }
            case AsteroidPayload.SCAN -> {
                if (body == null || body.scanned() || SCOPES.stream().anyMatch(scope -> !scope.isRemoved()
                        && scope.level != null && scope.level.getServer() == server.getServer()
                        && body.id().equals(scope.scanningAsteroid))) return;
                scanningAsteroid = body.id();
                analyzing = true;
                analysisProgress = 0;
                status = STATUS_NONE;
            }
            case AsteroidPayload.LINK -> {
                if (body == null || !body.scanned() || body.exhausted()
                        || !(getItem(0).getItem() instanceof RocketLinkerItem)
                        || !RocketLinkerItem.setAsteroid(getItem(0), body.id(), player)) return;
                player.displayClientMessage(Component.translatable("message.spaced_core.observatory.exploration_engraved",
                        body.code()), true);
            }
            case AsteroidPayload.DELETE -> {
                if (!belt.delete(action.id())) return;
            }
            default -> { return; }
        }
        setChanged();
    }

    private void tickAsteroid(ServerLevel server) {
        if (searchingAsteroid) {
            if (observationProgress >= OBSERVATION_TIME) {
                var belt = SpaceSavedData.asteroidBelt(server);
                if (autoSearchLimit <= 0 || belt.bodies().stream().filter(body -> !body.exhausted()).count() < autoSearchLimit)
                    belt.discover(server.getRandom(), discoverySource, discardedTypes);
                autoSearchLimit = 0;
                searchingAsteroid = observing = false;
                observationProgress = 0;
            }
        } else if (analysisProgress >= ANALYSIS_TIME) {
            SpaceSavedData.asteroidBelt(server).scan(scanningAsteroid);
            scanningAsteroid = null;
            analyzing = false;
            analysisProgress = 0;
        }
        setChanged();
    }

    public boolean handleButton(ServerPlayer player, int button) {
        if (searchingAsteroid || scanningAsteroid != null) return false;
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }
        SpaceSavedData space = SpaceSavedData.get(serverLevel);
        this.validateStructure(serverLevel);
        if ((this.controllerKind() == ObservatoryBlock.Kind.OBSERVATORY
                || this.controllerKind() == ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER)
                && !this.structureFormed) {
            return false;
        }
        this.clampSelection(space);
        if (button >= ObservatoryMenu.BUTTON_SELECT_SATELLITE_BASE
                && button < ObservatoryMenu.BUTTON_SELECT_SATELLITE_BASE
                + ObservatoryMenu.BUTTON_SELECT_SATELLITE_LIMIT) {
            int requestedSatellite = button - ObservatoryMenu.BUTTON_SELECT_SATELLITE_BASE;
            List<ArtificialSatelliteData> satellites = space.satellites();
            if (requestedSatellite < 0 || requestedSatellite >= satellites.size()) {
                return false;
            }
            this.selectedSatelliteUuid = satellites.get(requestedSatellite).uuid();
            return true;
        }
        switch (button) {
            case ObservatoryMenu.BUTTON_SOLAR -> {
                this.view = VIEW_SOLAR;
                this.selectedPlanet = SolarSystemCatalog.EARTH_INDEX;
                this.selectedMoon = -1;
                this.selectedSatelliteUuid = null;
            }
            case ObservatoryMenu.BUTTON_EXOPLANET -> {
                if (space.systems().isEmpty()) {
                    return false;
                }
                this.view = VIEW_EXOPLANET;
                this.selectedMoon = -1;
                this.selectedSatelliteUuid = null;
            }
            case ObservatoryMenu.BUTTON_OBSERVE -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY) {
                    return false;
                }
                // The general observe action is reserved for exoplanet discovery;
                // solar-system reveals use the dedicated button below.
                if (this.view == VIEW_SOLAR || this.observing || this.mining) {
                    return false;
                }
                this.status = STATUS_NONE;
                this.observationProgress = 0;
                this.observing = true;
            }
            case ObservatoryMenu.BUTTON_SOLAR_OBSERVE -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY) {
                    return false;
                }
                if (this.view != VIEW_SOLAR
                        || this.observing
                        || this.mining
                        || !space.hasUnrevealedSolarPlanet()) {
                    return false;
                }
                this.status = STATUS_NONE;
                this.observationProgress = 0;
                this.observing = true;
            }
            case ObservatoryMenu.BUTTON_ENGRAVE_ORBIT -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY
                        || !(this.getItem(0).getItem() instanceof RocketLinkerItem)) {
                    return false;
                }
                var body = selectedAnalysisTarget(space);
                if (body == null) return false;
                String systemName = body.systemName();
                String planetName = body.displayName();
                RocketLinkerItem.setOrbitTarget(this.getItem(0), systemName, planetName);
                this.status = STATUS_ORBIT_ENGRAVED;
                player.displayClientMessage(Component.translatable(
                        "message.spaced_core.observatory.orbit_engraved", planetName
                ), true);
            }
            case ObservatoryMenu.BUTTON_DOWNLOAD_DATA -> {
                // Kept as a reserved packet id for old clients.  Downloads are
                // now automatic and cannot be toggled from the GUI.
                return false;
            }
            case ObservatoryMenu.BUTTON_CONNECT_SATELLITE -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER
                        || !this.structureFormed
                        || !(this.getItem(0).getItem() instanceof RocketLinkerItem)) {
                    return false;
                }
                ItemStack linker = this.getItem(0);
                ArtificialSatelliteData satellite = this.selectedSatelliteUuid == null
                        ? null
                        : space.findSatellite(this.selectedSatelliteUuid).orElse(null);
                if (satellite == null) {
                    player.displayClientMessage(Component.translatable(
                            "message.spaced_core.observatory.no_satellite"
                    ), true);
                    return false;
                }
                RocketLinkerItem.setSatelliteConnection(linker, satellite.uuid(), satellite.customName());
                player.displayClientMessage(Component.translatable(
                        "message.spaced_core.observatory.satellite_connected",
                        satellite.customName().isBlank() ? satellite.uuid().toString() : satellite.customName()
                ), true);
            }
            case ObservatoryMenu.BUTTON_ANALYZE -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY
                        || this.observing || this.mining || this.analyzing) {
                    return false;
                }
                AnalysisTarget target = this.selectedAnalysisTarget(space);
                if (target == null || space.isAnalyzed(target.systemName(), target.planetName(), target.moonName())) {
                    return false;
                }
                DataSource source = this.findAnalysisSource(target, space);
                if (source == null) {
                    this.status = STATUS_ANALYSIS_FAILED;
                    this.setChanged();
                    return false;
                }
                this.analysisSourceSystem = source.systemName();
                this.analysisSourcePlanet = source.planetName();
                this.analysisTargetSystem = target.systemName();
                this.analysisTargetPlanet = target.planetName();
                this.analysisTargetMoon = target.moonName();
                this.analysisProgress = 0;
                this.analyzing = true;
                this.status = STATUS_NONE;
            }
            case ObservatoryMenu.BUTTON_ENGRAVE_EXPLORATION -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY
                        || !(this.getItem(0).getItem() instanceof RocketLinkerItem)) {
                    return false;
                }
                AnalysisTarget target = this.selectedAnalysisTarget(space);
                if (target == null || !space.isAnalyzed(target.systemName(), target.planetName(), target.moonName())) {
                    return false;
                }
                ResourceKey<Level> destination = this.analysisDestination(serverLevel, target, space);
                if (destination == null
                        || !RocketLinkerItem.setTargetWithConfirmation(
                        this.getItem(0), destination, BlockPos.ZERO, player)) {
                    return false;
                }
                this.status = STATUS_ORBIT_ENGRAVED;
                player.displayClientMessage(Component.translatable(
                        "message.spaced_core.observatory.exploration_engraved", target.displayName()
                ), true);
            }
            case ObservatoryMenu.BUTTON_PREVIOUS_SYSTEM -> {
                if (space.systems().isEmpty()) {
                    return false;
                }
                this.selectedSystem = Math.floorMod(this.selectedSystem - 1, space.systems().size());
                this.selectedPlanet = 0;
                this.selectedMoon = -1;
                this.selectedSatelliteUuid = null;
            }
            case ObservatoryMenu.BUTTON_NEXT_SYSTEM -> {
                if (space.systems().isEmpty()) {
                    return false;
                }
                this.selectedSystem = (this.selectedSystem + 1) % space.systems().size();
                this.selectedPlanet = 0;
                this.selectedMoon = -1;
                this.selectedSatelliteUuid = null;
            }
            case ObservatoryMenu.BUTTON_PREVIOUS_PLANET -> {
                StarSystemData system = space.system(this.selectedSystem);
                if (system == null || system.planets().isEmpty()) {
                    return false;
                }
                this.selectedPlanet = Math.floorMod(this.selectedPlanet - 1, system.planets().size());
                this.selectedMoon = -1;
                this.selectedSatelliteUuid = null;
            }
            case ObservatoryMenu.BUTTON_NEXT_PLANET -> {
                StarSystemData system = space.system(this.selectedSystem);
                if (system == null || system.planets().isEmpty()) {
                    return false;
                }
                this.selectedPlanet = (this.selectedPlanet + 1) % system.planets().size();
                this.selectedMoon = -1;
                this.selectedSatelliteUuid = null;
            }
            case ObservatoryMenu.BUTTON_EXPLORE -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY) {
                    return false;
                }
                if (this.view == VIEW_SOLAR) {
                    if (!SolarSystemCatalog.isEarth(this.selectedPlanet)
                            || !PlanetTeleporter.teleportToOverworld(player)) {
                        this.status = STATUS_EXPLORE_FAILED;
                        this.setChanged();
                        return false;
                    }
                    player.closeContainer();
                    break;
                }
                PlanetData planet = space.prepareExploration(this.selectedSystem, this.selectedPlanet);
                if (planet == null || !PlanetTeleporter.teleport(player, planet)) {
                    this.status = STATUS_EXPLORE_FAILED;
                    this.setChanged();
                    return false;
                }
                SpaceNetwork.sendCatalog(player, space);
                player.closeContainer();
            }
            case ObservatoryMenu.BUTTON_MINE -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.OBSERVATORY) {
                    return false;
                }
                PlanetData planet = this.selectedPlanet(space);
                if (planet == null || !planet.explored() || this.observing || this.mining) {
                    return false;
                }
                this.lastIron = 0;
                this.lastGold = 0;
                this.lastTitanium = 0;
                this.lastLithium = 0;
                this.status = STATUS_NONE;
                this.miningProgress = 0;
                this.mining = true;
            }
            case ObservatoryMenu.BUTTON_BUILD_MINER -> {
                if (!this.startConstruction(serverLevel, BUILD_MINING_MEGASTRUCTURE)) {
                    return false;
                }
            }
            case ObservatoryMenu.BUTTON_BUILD_SYSTEM_LOGISTICS -> {
                if (!this.startConstruction(serverLevel, BUILD_SYSTEM_LOGISTICS)) {
                    return false;
                }
            }
            case ObservatoryMenu.BUTTON_BUILD_SOLAR_LOGISTICS -> {
                if (!this.startConstruction(serverLevel, BUILD_SOLAR_LOGISTICS)) {
                    return false;
                }
            }
            case ObservatoryMenu.BUTTON_LAUNCH_CARGO_SHIP -> {
                if (!this.startConstruction(serverLevel, BUILD_CARGO_SHIP)) {
                    return false;
                }
            }
            case ObservatoryMenu.BUTTON_CYCLE_RESOURCE ->
                    this.selectedResourceIndex = Math.floorMod(this.selectedResourceIndex + 1, 1_024);
            case ObservatoryMenu.BUTTON_CYCLE_AMOUNT ->
                    this.selectedAmountMode = (this.selectedAmountMode + 1) % 3;
            case ObservatoryMenu.BUTTON_START_TRANSPORT -> {
                if (!this.startCargoTransport(serverLevel, false)) {
                    return false;
                }
            }
            case ObservatoryMenu.BUTTON_START_CREATIVE_TRANSPORT -> {
                if (!player.isCreative() || !this.startCargoTransport(serverLevel, true)) {
                    return false;
                }
            }
            case ObservatoryMenu.BUTTON_CANCEL_TRANSPORT -> {
                if (this.controllerKind() != ObservatoryBlock.Kind.SPACE_CENTER
                        || !space.industry().cancelTransport()) {
                    return false;
                }
                this.status = STATUS_TRANSPORT_CANCELLED;
                space.setDirty();
                this.broadcastCatalog(serverLevel, space);
            }
            case ObservatoryMenu.BUTTON_START_GROUND_ORDER -> {
                if (!this.startGroundOrder(serverLevel)) {
                    return false;
                }
            }
            default -> {
                if (button >= ObservatoryMenu.BUTTON_SELECT_SYSTEM_BASE
                        && button < ObservatoryMenu.BUTTON_SELECT_SYSTEM_BASE + space.systems().size()) {
                    this.selectedSystem = button - ObservatoryMenu.BUTTON_SELECT_SYSTEM_BASE;
                    this.selectedPlanet = 0;
                    this.selectedMoon = -1;
                    this.view = VIEW_EXOPLANET;
                    this.selectedSatelliteUuid = null;
                } else if (button >= ObservatoryMenu.BUTTON_SELECT_PLANET_BASE
                        && button < ObservatoryMenu.BUTTON_SELECT_PLANET_BASE + 26) {
                    int requestedPlanet = button - ObservatoryMenu.BUTTON_SELECT_PLANET_BASE;
                    if (this.view == VIEW_SOLAR) {
                        if (requestedPlanet >= SolarSystemCatalog.snapshot().planets().size()
                                || !space.isSolarPlanetRevealed(requestedPlanet)) {
                            return false;
                        }
                    } else {
                        StarSystemData system = space.system(this.selectedSystem);
                        if (system == null || requestedPlanet >= system.planets().size()) {
                            return false;
                        }
                    }
                    this.selectedPlanet = requestedPlanet;
                    this.selectedMoon = -1;
                    this.selectedSatelliteUuid = null;
                } else if (button >= ObservatoryMenu.BUTTON_SELECT_MOON_BASE
                        && button < ObservatoryMenu.BUTTON_SELECT_MOON_BASE + 64) {
                    int requestedMoon = button - ObservatoryMenu.BUTTON_SELECT_MOON_BASE;
                    PlanetSnapshot planet;
                    if (this.view == VIEW_SOLAR) {
                        List<PlanetSnapshot> planets = SolarSystemCatalog.snapshot().planets();
                        if (this.selectedPlanet < 0 || this.selectedPlanet >= planets.size()
                                || !space.isSolarPlanetRevealed(this.selectedPlanet)) {
                            return false;
                        }
                        planet = planets.get(this.selectedPlanet);
                    } else {
                        StarSystemData system = space.system(this.selectedSystem);
                        PlanetData selected = system == null ? null : system.planet(this.selectedPlanet);
                        planet = selected == null ? null : PlanetSnapshot.from(selected);
                    }
                    if (planet == null || requestedMoon < 0 || requestedMoon >= planet.moons().size()) {
                        return false;
                    }
                    this.selectedMoon = requestedMoon;
                    this.selectedSatelliteUuid = null;
                } else if (button >= ObservatoryMenu.BUTTON_SELECT_RESOURCE_BASE
                        && button < ObservatoryMenu.BUTTON_SELECT_RESOURCE_BASE
                        + ObservatoryMenu.BUTTON_SELECT_RESOURCE_LIMIT) {
                    int requestedResource = button - ObservatoryMenu.BUTTON_SELECT_RESOURCE_BASE;
                    List<String> resources = this.availableSelectableResources(space);
                    if (requestedResource >= resources.size()) {
                        return false;
                    }
                    this.selectedResourceIndex = requestedResource;
                } else {
                    return false;
                }
            }
        }
        this.setChanged();
        return true;
    }

    private List<String> availableSelectableResources(SpaceSavedData space) {
        Map<String, BigInteger> contents;
        if (this.controllerKind() == ObservatoryBlock.Kind.GROUND_LOGISTICS) {
            contents = space.industry().solarStorage().contents();
        } else if (this.controllerKind() == ObservatoryBlock.Kind.SPACE_CENTER && this.view == VIEW_EXOPLANET) {
            StarSystemData system = space.system(this.selectedSystem);
            PlanetData planet = system == null ? null : system.planet(this.selectedPlanet);
            OrbitalResourceStore storage = planet == null ? null : space.industry().logisticsCenter(planet.name());
            contents = storage == null ? Map.of() : storage.contents();
        } else {
            contents = Map.of();
        }
        return resourceKeys(contents);
    }

    @Nullable
    public net.minecraft.resources.ResourceKey<Level> selectedOrbit() {
        if (!availableForMissions() || !(level instanceof ServerLevel server)) return null;
        var body = selectedAnalysisTarget(SpaceSavedData.get(server));
        return body == null ? null : OrbitDimensions.key(body.systemName(), body.displayName());
    }

    @Nullable
    private AnalysisTarget selectedAnalysisTarget(@Nullable SpaceSavedData space) {
        if (space == null) {
            return null;
        }
        if (this.view == VIEW_SOLAR) {
            if (!space.isSolarPlanetRevealed(this.selectedPlanet)) {
                return null;
            }
            List<PlanetSnapshot> planets = SolarSystemCatalog.snapshot().planets();
            if (this.selectedPlanet < 0 || this.selectedPlanet >= planets.size()) {
                return null;
            }
            PlanetSnapshot planet = planets.get(this.selectedPlanet);
            String moon = this.selectedMoon >= 0 && this.selectedMoon < planet.moons().size()
                    ? planet.moons().get(this.selectedMoon).name()
                    : "";
            return new AnalysisTarget("sol", planet.name(), moon);
        }
        StarSystemData system = space.system(this.selectedSystem);
        PlanetData planet = system == null ? null : system.planet(this.selectedPlanet);
        if (system == null || planet == null) {
            return null;
        }
        String moon = this.selectedMoon >= 0 && this.selectedMoon < planet.moons().size()
                ? planet.moons().get(this.selectedMoon).name()
                : "";
        return new AnalysisTarget(system.name(), planet.name(), moon);
    }

    @Nullable
    private AnalysisTarget storedAnalysisTarget() {
        if (this.analysisTargetSystem.isBlank() || this.analysisTargetPlanet.isBlank()) {
            return null;
        }
        return new AnalysisTarget(this.analysisTargetSystem, this.analysisTargetPlanet, this.analysisTargetMoon);
    }

    @Nullable
    private DataSource findAnalysisSource(AnalysisTarget target, SpaceSavedData space) {
        for (var hatch : dataHatches()) {
            var data = hatch.contents().orElse(null);
            if (data == null || data.amount() == 0 || !data.type().equals(RduTypes.ASTRONOMICAL)) continue;
            String system = data.source().getOrDefault("system", "");
            String planet = data.source().getOrDefault("planet", "");
            if (!system.isBlank() && !planet.isBlank() && canAnalyze(system, planet, target, space)) {
                return new DataSource(system, planet);
            }
        }
        return null;
    }

    private boolean consumeAnalysisData(long amount) {
        if (amount <= 0) return true;
        var request = RduStack.astronomical(amount, analysisSourceSystem, analysisSourcePlanet);
        var hatches = dataHatches();
        // Verify the entire interval's cost before consuming from any device.
        for (boolean simulate : new boolean[]{true, false}) {
            long remaining = amount;
            for (var hatch : hatches) {
                remaining -= hatch.extract(request.withAmount(remaining), simulate);
                if (remaining == 0) break;
            }
            if (remaining != 0) return false;
        }
        return true;
    }

    private static boolean canAnalyze(
            String sourceSystem,
            String sourcePlanet,
            AnalysisTarget target,
            SpaceSavedData space
    ) {
        if (!sourceSystem.equals(target.systemName()) || sourcePlanet.equals(target.planetName())) {
            return sourceSystem.equals(target.systemName())
                    && !target.moonName().isBlank()
                    && sourcePlanet.equals(target.planetName());
        }
        if (!target.moonName().isBlank()) {
            return false;
        }
        if ("sol".equals(sourceSystem)) {
            int sourceIndex = solarPlanetIndex(sourcePlanet);
            int targetIndex = solarPlanetIndex(target.planetName());
            if (sourceIndex < 0 || targetIndex < 0) {
                return false;
            }
            // The supplied examples define the observable neighboring bands.
            if ("earth".equals(sourcePlanet)) {
                return "venus".equals(target.planetName()) || "mars".equals(target.planetName());
            }
            if ("jupiter".equals(sourcePlanet)) {
                return "saturn".equals(target.planetName()) || "uranus".equals(target.planetName());
            }
            return Math.abs(sourceIndex - targetIndex) == 1;
        }
        StarSystemData system = findSystem(space, sourceSystem);
        if (system == null) {
            return false;
        }
        int sourceIndex = -1;
        int targetIndex = -1;
        for (int index = 0; index < system.planets().size(); index++) {
            String name = system.planets().get(index).name();
            if (name.equals(sourcePlanet)) sourceIndex = index;
            if (name.equals(target.planetName())) targetIndex = index;
        }
        return sourceIndex >= 0 && targetIndex >= 0 && Math.abs(sourceIndex - targetIndex) == 1;
    }

    private static int solarPlanetIndex(String name) {
        List<PlanetSnapshot> planets = SolarSystemCatalog.snapshot().planets();
        for (int index = 0; index < planets.size(); index++) {
            if (planets.get(index).name().equals(name)) return index;
        }
        return -1;
    }

    @Nullable
    private ResourceKey<Level> analysisDestination(ServerLevel level, AnalysisTarget target, SpaceSavedData space) {
        if ("sol".equals(target.systemName())) {
            PlanetSnapshot planet = SolarSystemCatalog.snapshot().planets().stream()
                    .filter(candidate -> candidate.name().equals(target.planetName()))
                    .findFirst()
                    .orElse(null);
            if (planet == null) {
                return null;
            }
            if ("earth".equals(planet.name())) {
                return target.moonName().isBlank()
                        ? Level.OVERWORLD
                        : DynamicPlanetDimensionManager.moonDimensionKey();
            }
            // Solar planets use the same runtime dimension-id helper as the
            // travel route resolver.  Keeping both sides on one canonical key
            // prevents an engraved planet from falling back to the legacy
            // Earth-to-Moon route when the rocket launches.
            return DynamicPlanetDimensionManager.solarPlanetDimensionKey(planet.name());
        }
        PlanetData planet = findPlanet(space, target.systemName(), target.planetName());
        return planet == null ? null : DynamicPlanetDimensionManager.dimensionKey(planet);
    }

    private void clearAnalysisSelection() {
        this.analysisSourceSystem = "";
        this.analysisSourcePlanet = "";
        this.analysisTargetSystem = "";
        this.analysisTargetPlanet = "";
        this.analysisTargetMoon = "";
    }

    private record DataSource(String systemName, String planetName) {
    }

    private record AnalysisTarget(String systemName, String planetName, String moonName) {
        private String displayName() {
            return moonName.isBlank() ? planetName : moonName;
        }
    }

    public ContainerData menuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                SpaceSavedData space = ObservatoryBlockEntity.this.level instanceof ServerLevel serverLevel
                        ? SpaceSavedData.get(serverLevel)
                        : null;
                StarSystemData system = space == null ? null : space.system(ObservatoryBlockEntity.this.selectedSystem);
                PlanetData planet = system == null ? null : system.planet(ObservatoryBlockEntity.this.selectedPlanet);
                return switch (index) {
                    case ObservatoryMenu.DATA_OBSERVATION_PROGRESS -> ObservatoryBlockEntity.this.observationProgress;
                    case ObservatoryMenu.DATA_MINING_PROGRESS -> ObservatoryBlockEntity.this.miningProgress;
                    case ObservatoryMenu.DATA_OBSERVING -> ObservatoryBlockEntity.this.observing ? 1 : 0;
                    case ObservatoryMenu.DATA_MINING -> ObservatoryBlockEntity.this.mining ? 1 : 0;
                    case ObservatoryMenu.DATA_VIEW -> ObservatoryBlockEntity.this.view;
                    case ObservatoryMenu.DATA_SYSTEM_INDEX -> ObservatoryBlockEntity.this.selectedSystem;
                    case ObservatoryMenu.DATA_SYSTEM_COUNT -> space == null ? 0 : space.systems().size();
                    case ObservatoryMenu.DATA_PLANET_INDEX -> ObservatoryBlockEntity.this.selectedPlanet;
                    case ObservatoryMenu.DATA_PLANET_COUNT -> system == null ? 0 : system.planets().size();
                    case ObservatoryMenu.DATA_PREFIX -> packPrefix(system);
                    case ObservatoryMenu.DATA_SYSTEM_NUMBER -> systemNumber(system);
                    case ObservatoryMenu.DATA_ENVIRONMENT -> planet == null ? 0 : planet.environment().ordinal();
                    case ObservatoryMenu.DATA_GRAVITY -> planet == null ? 0 : planet.gravityMilliG();
                    case ObservatoryMenu.DATA_TEMPERATURE -> planet == null ? 0 : planet.temperatureCelsius();
                    case ObservatoryMenu.DATA_OXYGEN -> planet == null ? 0 : planet.oxygenPermille();
                    case ObservatoryMenu.DATA_EXPLORED -> planet != null && planet.explored() ? 1 : 0;
                    case ObservatoryMenu.DATA_STATUS -> ObservatoryBlockEntity.this.status;
                    case ObservatoryMenu.DATA_LAST_IRON -> ObservatoryBlockEntity.this.lastIron;
                    case ObservatoryMenu.DATA_LAST_GOLD -> ObservatoryBlockEntity.this.lastGold;
                    case ObservatoryMenu.DATA_LAST_TITANIUM -> ObservatoryBlockEntity.this.lastTitanium;
                    case ObservatoryMenu.DATA_LAST_LITHIUM -> ObservatoryBlockEntity.this.lastLithium;
                    case ObservatoryMenu.DATA_TOTAL_IRON -> clampToInt(system == null ? 0L : system.mined("iron"));
                    case ObservatoryMenu.DATA_TOTAL_GOLD -> clampToInt(system == null ? 0L : system.mined("gold"));
                    case ObservatoryMenu.DATA_TOTAL_TITANIUM -> clampToInt(system == null ? 0L : system.mined("titanium"));
                    case ObservatoryMenu.DATA_TOTAL_LITHIUM -> clampToInt(system == null ? 0L : system.mined("lithium"));
                    case ObservatoryMenu.DATA_MINERAL_IRON -> planet == null ? 0 : planet.mineralAbundance("iron");
                    case ObservatoryMenu.DATA_MINERAL_GOLD -> planet == null ? 0 : planet.mineralAbundance("gold");
                    case ObservatoryMenu.DATA_MINERAL_TITANIUM -> planet == null ? 0 : planet.mineralAbundance("titanium");
                    case ObservatoryMenu.DATA_MINERAL_LITHIUM -> planet == null ? 0 : planet.mineralAbundance("lithium");
                    case ObservatoryMenu.DATA_LAST_DISCOVERED_SYSTEM -> ObservatoryBlockEntity.this.lastDiscoveredSystem;
                    case ObservatoryMenu.DATA_CONTROLLER_KIND -> ObservatoryBlockEntity.this.controllerKind().ordinal();
                    case ObservatoryMenu.DATA_STRUCTURE_FORMED -> ObservatoryBlockEntity.this.structureFormed ? 1 : 0;
                    case ObservatoryMenu.DATA_BUILD_PROGRESS -> ObservatoryBlockEntity.this.buildProgress;
                    case ObservatoryMenu.DATA_BUILD_TYPE -> ObservatoryBlockEntity.this.buildType;
                    case ObservatoryMenu.DATA_SELECTED_RESOURCE -> ObservatoryBlockEntity.this.selectedResourceIndex;
                    case ObservatoryMenu.DATA_SELECTED_AMOUNT -> ObservatoryBlockEntity.this.selectedAmountMode;
                    case ObservatoryMenu.DATA_GROUND_ORDER_PROGRESS -> ObservatoryBlockEntity.this.groundOrderProgress;
                    case ObservatoryMenu.DATA_DOWNLOAD_DATA_ENABLED -> ObservatoryBlockEntity.this.downloadDataEnabled ? 1 : 0;
                    case ObservatoryMenu.DATA_ANALYSIS_PROGRESS -> ObservatoryBlockEntity.this.analysisProgress;
                    case ObservatoryMenu.DATA_ANALYZING -> ObservatoryBlockEntity.this.analyzing ? 1 : 0;
                    case ObservatoryMenu.DATA_POWER_BLOCKED -> powerBlocked ? 1 : 0;
                    case ObservatoryMenu.DATA_ASTEROID_JOB -> searchingAsteroid ? 1 : scanningAsteroid != null ? 2 : 0;
                    case ObservatoryMenu.DATA_SELECTED_MOON -> ObservatoryBlockEntity.this.selectedMoon;
                    case ObservatoryMenu.DATA_SELECTED_ANALYZED -> {
                        AnalysisTarget target = ObservatoryBlockEntity.this.selectedAnalysisTarget(space);
                        yield target != null && space != null
                                && space.isAnalyzed(target.systemName(), target.planetName(), target.moonName()) ? 1 : 0;
                    }
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return ObservatoryMenu.DATA_COUNT;
            }
        };
    }

    private void clampSelection(SpaceSavedData space) {
        if (this.view == VIEW_SOLAR) {
            if (!space.isSolarPlanetRevealed(this.selectedPlanet)) {
                this.selectedPlanet = SolarSystemCatalog.EARTH_INDEX;
                this.selectedMoon = -1;
            }
            PlanetSnapshot planet = SolarSystemCatalog.snapshot().planets().get(this.selectedPlanet);
            if (this.selectedMoon < 0 || this.selectedMoon >= planet.moons().size()) {
                this.selectedMoon = -1;
            }
            this.selectedSystem = Math.max(0, this.selectedSystem);
            return;
        }
        if (space.systems().isEmpty()) {
            this.selectedSystem = 0;
            this.selectedPlanet = 0;
            return;
        }
        this.selectedSystem = Math.max(0, Math.min(this.selectedSystem, space.systems().size() - 1));
        StarSystemData system = space.system(this.selectedSystem);
        this.selectedPlanet = system == null || system.planets().isEmpty()
                ? 0
                : Math.max(0, Math.min(this.selectedPlanet, system.planets().size() - 1));
        PlanetData planet = system == null ? null : system.planet(this.selectedPlanet);
        if (planet == null || this.selectedMoon < 0 || this.selectedMoon >= planet.moons().size()) {
            this.selectedMoon = -1;
        }
    }

    private PlanetData selectedPlanet(SpaceSavedData space) {
        StarSystemData system = space.system(this.selectedSystem);
        return system == null ? null : system.planet(this.selectedPlanet);
    }

    @Nullable
    private String[] selectedDataTarget(SpaceSavedData space) {
        if (this.view == VIEW_SOLAR) {
            if (!space.isSolarPlanetRevealed(this.selectedPlanet)) {
                return null;
            }
            List<PlanetSnapshot> planets = SolarSystemCatalog.snapshot().planets();
            if (this.selectedPlanet < 0 || this.selectedPlanet >= planets.size()) {
                return null;
            }
            return new String[]{"sol", planets.get(this.selectedPlanet).name()};
        }
        StarSystemData system = space.system(this.selectedSystem);
        PlanetData planet = system == null ? null : system.planet(this.selectedPlanet);
        return system == null || planet == null ? null : new String[]{system.name(), planet.name()};
    }

    private long downloadData(ServerLevel level) {
        Set<UUID> linkedSatellites = new LinkedHashSet<>();
        for (var bus : this.itemBuses(PartRole.ITEM_INPUT)) {
            for (Map.Entry<Integer, ItemStack> entry : bus.storedItems()) {
                ItemStack stack = entry.getValue();
                if (stack.getItem() instanceof RocketLinkerItem) {
                    RocketLinkerItem.satelliteUuid(stack).ifPresent(linkedSatellites::add);
                }
            }
        }
        if (linkedSatellites.isEmpty()) {
            return 0L;
        }
        long downloaded = 0L;
        var hatches = dataHatches();
        if (hatches.isEmpty()) return 0;
        SpaceSavedData space = SpaceSavedData.get(level);
        for (UUID satelliteUuid : linkedSatellites) {
            ArtificialSatelliteData satellite = space.findSatellite(satelliteUuid).orElse(null);
            if (satellite == null || satellite.astronomicalRdu() <= 0L) continue;
            long remaining = satellite.astronomicalRdu();
            for (var hatch : hatches) {
                var offered = RduStack.astronomical(remaining, satellite.systemName(), satellite.planetName());
                // Charge once per receiving tick, even when several sticks or satellites contribute.
                if (downloaded == 0) {
                    if (hatch.insert(offered, true) <= 0) continue;
                    if (!consumeInfrastructureEnergy(level, OPERATING_FE)) {
                        powerBlocked = true;
                        return 0;
                    }
                }
                long moved = hatch.insert(offered, false);
                if (moved <= 0) continue;
                space.drainSatelliteData(satelliteUuid, moved);
                downloaded += Math.min(Long.MAX_VALUE - downloaded, moved);
                remaining -= moved;
                if (remaining == 0) break;
            }
        }
        if (downloaded > 0L) {
            this.setChanged();
        }
        return downloaded;
    }

    private static int packPrefix(@Nullable StarSystemData system) {
        if (system == null || system.name().length() < 2) {
            return 0;
        }
        return (system.name().charAt(0) << 8) | system.name().charAt(1);
    }

    private static int systemNumber(@Nullable StarSystemData system) {
        if (system == null || system.name().length() < 10) {
            return 0;
        }
        try {
            return Integer.parseInt(system.name().substring(2, 10));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static int clampToInt(long value) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("ObservationProgress", this.observationProgress);
        tag.putInt("AnalysisProgress", this.analysisProgress);
        tag.putInt("MiningProgress", this.miningProgress);
        tag.putBoolean("Observing", this.observing);
        tag.putUUID("DiscoverySource", discoverySource);
        tag.putInt("AutoSearchLimit", autoSearchLimit);
        var filters = new net.minecraft.nbt.ListTag();
        for (String type : discardedTypes) filters.add(net.minecraft.nbt.StringTag.valueOf(type));
        tag.put("DiscardedAsteroidTypes", filters);
        tag.putBoolean("SearchingAsteroid", searchingAsteroid);
        if (scanningAsteroid != null) tag.putUUID("ScanningAsteroid", scanningAsteroid);
        tag.putBoolean("Analyzing", this.analyzing);
        tag.putBoolean("Mining", this.mining);
        tag.putInt("View", this.view);
        tag.putInt("SelectedSystem", this.selectedSystem);
        tag.putInt("SelectedPlanet", this.selectedPlanet);
        tag.putInt("SelectedMoon", this.selectedMoon);
        tag.putString("AnalysisSourceSystem", this.analysisSourceSystem);
        tag.putString("AnalysisSourcePlanet", this.analysisSourcePlanet);
        tag.putString("AnalysisTargetSystem", this.analysisTargetSystem);
        tag.putString("AnalysisTargetPlanet", this.analysisTargetPlanet);
        tag.putString("AnalysisTargetMoon", this.analysisTargetMoon);
        tag.putInt("LastDiscoveredSystem", this.lastDiscoveredSystem);
        tag.putInt("Status", this.status);
        tag.putInt("LastIron", this.lastIron);
        tag.putInt("LastGold", this.lastGold);
        tag.putInt("LastTitanium", this.lastTitanium);
        tag.putInt("LastLithium", this.lastLithium);
        tag.putInt("BuildType", this.buildType);
        tag.putInt("BuildProgress", this.buildProgress);
        tag.putString("BuildSystem", this.buildSystem);
        tag.putString("BuildPlanet", this.buildPlanet);
        tag.putInt("SelectedResourceIndex", this.selectedResourceIndex);
        tag.putInt("SelectedAmountMode", this.selectedAmountMode);
        tag.putInt("GroundOrderProgress", this.groundOrderProgress);
        tag.putBoolean("DownloadDataEnabled", this.downloadDataEnabled);
        tag.putBoolean("ScreenStateInitialized", this.screenStateInitialized);
        tag.putInt("ScreenFocusSystem", this.screenFocusSystemIndex);
        tag.putInt("ScreenSelectedSolarPlanet", this.screenSelectedSolarPlanet);
        tag.putDouble("ScreenLocalZoom", this.screenLocalZoom);
        tag.putDouble("ScreenOverviewZoom", this.screenOverviewZoom);
        tag.putDouble("ScreenOverviewCenterX", this.screenOverviewCenterX);
        tag.putDouble("ScreenOverviewCenterY", this.screenOverviewCenterY);
        tag.putDouble("ScreenLocalCenterXAu", this.screenLocalCenterXAu);
        tag.putDouble("ScreenLocalCenterYAu", this.screenLocalCenterYAu);
        tag.putInt("ScreenLockedPlanetSystem", this.screenLockedPlanetSystem);
        tag.putInt("ScreenLockedPlanetIndex", this.screenLockedPlanetIndex);
        tag.putInt("ScreenTrackingOffsetX", this.screenTrackingOffsetX);
        tag.putInt("ScreenTrackingOffsetY", this.screenTrackingOffsetY);
        tag.putInt("ScreenLocallySelectedSystem", this.screenLocallySelectedSystem);
        tag.putInt("ScreenLocallySelectedPlanet", this.screenLocallySelectedPlanet);
        tag.putInt("ScreenSelectedBody", this.screenSelectedBody);
        tag.putInt("ScreenSelectedMoonIndex", this.screenSelectedMoonIndex);
        if (this.screenSelectedSatelliteUuid != null) {
            tag.putString("ScreenSelectedSatelliteUuid", this.screenSelectedSatelliteUuid.toString());
        }
        tag.putInt("ScreenOverviewReturnSystem", this.screenOverviewReturnSystem);
        tag.putInt("ScreenCatalogScroll", this.screenCatalogScroll);
        tag.putBoolean("ScreenCatalogCollapsed", this.screenCatalogCollapsed);
        tag.putBoolean("ScreenAsteroidMode", this.screenAsteroidMode);
        if (this.screenAsteroid != null) tag.putUUID("ScreenAsteroid", this.screenAsteroid);
        if (this.screenFlight != null) tag.putUUID("ScreenFlight", this.screenFlight);
        tag.putString("ScreenMassUnit", this.screenMassUnit.name());
        tag.putInt("ScreenConstructionAction", this.screenConstructionAction);
        tag.putInt("ScreenDeliveryAction", this.screenDeliveryAction);
        tag.putString("GroundOrderResource", this.groundOrderResource);
        tag.putString("GroundOrderRemainingItems", this.groundOrderRemainingItems.toString());
        ContainerHelper.saveAllItems(tag, this.items, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.observationProgress = Math.max(0, Math.min(OBSERVATION_TIME, tag.getInt("ObservationProgress")));
        this.analysisProgress = Math.max(0, Math.min(ANALYSIS_TIME, tag.getInt("AnalysisProgress")));
        this.miningProgress = Math.max(0, Math.min(MINING_TIME, tag.getInt("MiningProgress")));
        this.observing = tag.getBoolean("Observing");
        this.analyzing = tag.getBoolean("Analyzing");
        if (tag.hasUUID("DiscoverySource")) discoverySource = tag.getUUID("DiscoverySource");
        autoSearchLimit = tag.getInt("AutoSearchLimit");
        discardedTypes.clear();
        var filters = tag.getList("DiscardedAsteroidTypes", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < filters.size(); i++) {
            String type = filters.getString(i);
            if (!type.isBlank() && type.length() <= 32) discardedTypes.add(type);
        }
        filterRevision++;
        searchingAsteroid = observing && tag.getBoolean("SearchingAsteroid");
        scanningAsteroid = analyzing && tag.hasUUID("ScanningAsteroid") ? tag.getUUID("ScanningAsteroid") : null;
        this.mining = tag.getBoolean("Mining");
        this.view = tag.getInt("View") == VIEW_EXOPLANET ? VIEW_EXOPLANET : VIEW_SOLAR;
        this.selectedSystem = Math.max(0, tag.getInt("SelectedSystem"));
        this.selectedPlanet = Math.max(0, tag.getInt("SelectedPlanet"));
        this.selectedMoon = tag.contains("SelectedMoon") ? tag.getInt("SelectedMoon") : -1;
        if (this.view == VIEW_SOLAR && this.selectedPlanet >= SolarSystemCatalog.SOLAR_PLANET_COUNT) {
            this.selectedPlanet = SolarSystemCatalog.EARTH_INDEX;
            this.selectedMoon = -1;
        }
        this.analysisSourceSystem = tag.getString("AnalysisSourceSystem");
        this.analysisSourcePlanet = tag.getString("AnalysisSourcePlanet");
        this.analysisTargetSystem = tag.getString("AnalysisTargetSystem");
        this.analysisTargetPlanet = tag.getString("AnalysisTargetPlanet");
        this.analysisTargetMoon = tag.getString("AnalysisTargetMoon");
        this.lastDiscoveredSystem = tag.contains("LastDiscoveredSystem")
                ? tag.getInt("LastDiscoveredSystem")
                : -1;
        this.status = Math.max(STATUS_NONE, Math.min(STATUS_ANALYSIS_FAILED, tag.getInt("Status")));
        if (this.analyzing && scanningAsteroid == null && "sol".equals(this.analysisTargetSystem)
                && solarPlanetIndex(this.analysisTargetPlanet) < 0) {
            this.clearAnalysisSelection();
            this.analyzing = false;
            this.analysisProgress = 0;
            this.status = STATUS_ANALYSIS_FAILED;
        }
        this.lastIron = Math.max(0, tag.getInt("LastIron"));
        this.lastGold = Math.max(0, tag.getInt("LastGold"));
        this.lastTitanium = Math.max(0, tag.getInt("LastTitanium"));
        this.lastLithium = Math.max(0, tag.getInt("LastLithium"));
        this.buildType = Math.max(BUILD_NONE, Math.min(BUILD_CARGO_SHIP, tag.getInt("BuildType")));
        this.buildProgress = Math.max(0, Math.min(BUILD_TIME, tag.getInt("BuildProgress")));
        this.buildSystem = tag.getString("BuildSystem");
        this.buildPlanet = tag.getString("BuildPlanet");
        this.selectedResourceIndex = Math.max(0, tag.getInt("SelectedResourceIndex"));
        this.selectedAmountMode = Math.floorMod(tag.getInt("SelectedAmountMode"), 3);
        this.groundOrderProgress = Math.max(0, Math.min(GROUND_ORDER_TIME, tag.getInt("GroundOrderProgress")));
        this.downloadDataEnabled = tag.getBoolean("DownloadDataEnabled");
        this.screenStateInitialized = tag.getBoolean("ScreenStateInitialized");
        this.screenFocusSystemIndex = clamp(tag.getInt("ScreenFocusSystem"), -2, 16_384);
        this.screenSelectedSolarPlanet = clamp(tag.getInt("ScreenSelectedSolarPlanet"), 0, 1_024);
        this.screenLocalZoom = finiteClamp(tag.getDouble("ScreenLocalZoom"), 0.001D, 2_000_000.0D, 5.0D);
        this.screenOverviewZoom = finiteClamp(tag.getDouble("ScreenOverviewZoom"), 0.01D, 1_000.0D, 2.8D);
        this.screenOverviewCenterX = finiteClamp(tag.getDouble("ScreenOverviewCenterX"), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenOverviewCenterY = finiteClamp(tag.getDouble("ScreenOverviewCenterY"), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenLocalCenterXAu = finiteClamp(tag.getDouble("ScreenLocalCenterXAu"), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenLocalCenterYAu = finiteClamp(tag.getDouble("ScreenLocalCenterYAu"), -1_000_000_000.0D, 1_000_000_000.0D, 0.0D);
        this.screenLockedPlanetSystem = clamp(tag.getInt("ScreenLockedPlanetSystem"), Integer.MIN_VALUE, 16_384);
        this.screenLockedPlanetIndex = clamp(tag.getInt("ScreenLockedPlanetIndex"), -1, 1_024);
        this.screenTrackingOffsetX = clamp(tag.getInt("ScreenTrackingOffsetX"), -1_000_000, 1_000_000);
        this.screenTrackingOffsetY = clamp(tag.getInt("ScreenTrackingOffsetY"), -1_000_000, 1_000_000);
        this.screenLocallySelectedSystem = clamp(tag.getInt("ScreenLocallySelectedSystem"), Integer.MIN_VALUE, 16_384);
        this.screenLocallySelectedPlanet = clamp(tag.getInt("ScreenLocallySelectedPlanet"), 0, 1_024);
        this.screenSelectedBody = clamp(tag.getInt("ScreenSelectedBody"), 0, 2);
        this.screenSelectedMoonIndex = clamp(tag.getInt("ScreenSelectedMoonIndex"), 0, 1_024);
        this.screenSelectedSatelliteUuid = parseUuid(tag.getString("ScreenSelectedSatelliteUuid"));
        this.selectedSatelliteUuid = this.screenSelectedSatelliteUuid;
        this.screenOverviewReturnSystem = clamp(tag.getInt("ScreenOverviewReturnSystem"), Integer.MIN_VALUE, 16_384);
        this.screenCatalogScroll = clamp(tag.getInt("ScreenCatalogScroll"), 0, 1_024);
        this.screenCatalogCollapsed = tag.getBoolean("ScreenCatalogCollapsed");
        this.screenAsteroidMode = tag.getBoolean("ScreenAsteroidMode");
        if (this.screenSelectedSolarPlanet >= SolarSystemCatalog.SOLAR_PLANET_COUNT) {
            this.screenSelectedSolarPlanet = SolarSystemCatalog.EARTH_INDEX;
            if (this.screenFocusSystemIndex == -1 && !this.screenAsteroidMode) this.screenStateInitialized = false;
        }
        if (this.screenLockedPlanetSystem == -1 && this.screenLockedPlanetIndex >= SolarSystemCatalog.SOLAR_PLANET_COUNT) {
            this.screenLockedPlanetSystem = Integer.MIN_VALUE;
            this.screenLockedPlanetIndex = -1;
        }
        this.screenAsteroid = tag.hasUUID("ScreenAsteroid") ? tag.getUUID("ScreenAsteroid") : null;
        this.screenFlight = tag.hasUUID("ScreenFlight") ? tag.getUUID("ScreenFlight") : null;
        this.screenMassUnit = CelestialMass.Unit.KILOGRAM;
        for (var unit : CelestialMass.Unit.values()) {
            if (unit.name().equals(tag.getString("ScreenMassUnit"))) this.screenMassUnit = unit;
        }
        this.setScreenActions(tag.getInt("ScreenConstructionAction"), tag.getInt("ScreenDeliveryAction"));
        this.groundOrderResource = tag.getString("GroundOrderResource");
        this.groundOrderRemainingItems = CelestialMass.parseKilograms(tag.getString("GroundOrderRemainingItems"));
        ContainerHelper.loadAllItems(tag, this.items, registries);
        if (!(this.items.get(0).getItem() instanceof RocketLinkerItem)) {
            this.items.set(0, ItemStack.EMPTY);
        } else {
            this.items.set(0, this.items.get(0).copyWithCount(1));
        }
    }
}
