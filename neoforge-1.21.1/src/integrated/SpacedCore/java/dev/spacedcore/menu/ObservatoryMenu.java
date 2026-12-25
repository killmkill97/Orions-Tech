package dev.spacedcore.menu;

import dev.spacedcore.block.entity.ObservatoryBlockEntity;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.PlanetEnvironment;
import dev.spacedcore.network.ObservatoryScreenStatePayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import dev.spacedcore.network.AsteroidPayload;
import dev.spacedcore.network.OrbitalStationPayload;
import dev.spacedcore.rocket.OrbitalStations;
import dev.spacedcore.rocket.RocketStructure;
import dev.spacedcore.space.OrbitDimensions;
import net.minecraft.network.chat.Component;
import dev.spacedcore.rocket.AsteroidMission.Flight;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.space.AsteroidBelt;
import dev.spacedcore.space.AsteroidConfig;
import dev.spacedcore.space.SpaceSavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Synchronizes the selected catalog entry and observatory job state to the client. */
public final class ObservatoryMenu extends AbstractContainerMenu {
    public static final int PLAYER_INVENTORY_X = 8;
    public static final int PLAYER_INVENTORY_Y = 258;
    public static final int PLAYER_HOTBAR_Y = 316;
    public static final int BUTTON_SOLAR = 0;
    public static final int BUTTON_EXOPLANET = 1;
    public static final int BUTTON_OBSERVE = 2;
    public static final int BUTTON_PREVIOUS_SYSTEM = 3;
    public static final int BUTTON_NEXT_SYSTEM = 4;
    public static final int BUTTON_PREVIOUS_PLANET = 5;
    public static final int BUTTON_NEXT_PLANET = 6;
    public static final int BUTTON_EXPLORE = 7;
    public static final int BUTTON_MINE = 8;
    public static final int BUTTON_BUILD_MINER = 9;
    public static final int BUTTON_BUILD_SYSTEM_LOGISTICS = 10;
    public static final int BUTTON_BUILD_SOLAR_LOGISTICS = 11;
    public static final int BUTTON_LAUNCH_CARGO_SHIP = 12;
    public static final int BUTTON_CYCLE_RESOURCE = 13;
    public static final int BUTTON_CYCLE_AMOUNT = 14;
    public static final int BUTTON_START_TRANSPORT = 15;
    public static final int BUTTON_START_GROUND_ORDER = 16;
    public static final int BUTTON_START_CREATIVE_TRANSPORT = 17;
    public static final int BUTTON_CANCEL_TRANSPORT = 18;
    /** Starts the solar-system-only planet reveal scan. */
    public static final int BUTTON_SOLAR_OBSERVE = 19;
    /** Engraves the currently selected discovered planet into the linker slot. */
    public static final int BUTTON_ENGRAVE_ORBIT = 20;
    /** Downloads buffered satellite data into an astronomical data stick. */
    public static final int BUTTON_DOWNLOAD_DATA = 21;
    /** Starts a one-minute analysis using data stored in the selected data hatch. */
    public static final int BUTTON_ANALYZE = 22;
    /** Engraves the selected, analyzed body as a direct linker destination. */
    public static final int BUTTON_ENGRAVE_EXPLORATION = 23;
    /** Connects the linker to the installed satellite selected on the orbital map. */
    public static final int BUTTON_CONNECT_SATELLITE = 24;
    /** Selects an installed satellite by its shared catalog index. */
    public static final int BUTTON_SELECT_SATELLITE_BASE = 12_000;
    public static final int BUTTON_SELECT_SATELLITE_LIMIT = 8_192;
    public static final int BUTTON_SELECT_PLANET_BASE = 100;
    public static final int BUTTON_SELECT_MOON_BASE = 2_000;
    public static final int BUTTON_SELECT_SYSTEM_BASE = 1_000;
    public static final int BUTTON_SELECT_RESOURCE_BASE = 10_000;
    public static final int BUTTON_SELECT_RESOURCE_LIMIT = 1_024;

    public static final int DATA_OBSERVATION_PROGRESS = 0;
    public static final int DATA_MINING_PROGRESS = 1;
    public static final int DATA_OBSERVING = 2;
    public static final int DATA_MINING = 3;
    public static final int DATA_VIEW = 4;
    public static final int DATA_SYSTEM_INDEX = 5;
    public static final int DATA_SYSTEM_COUNT = 6;
    public static final int DATA_PLANET_INDEX = 7;
    public static final int DATA_PLANET_COUNT = 8;
    public static final int DATA_PREFIX = 9;
    public static final int DATA_SYSTEM_NUMBER = 10;
    public static final int DATA_ENVIRONMENT = 11;
    public static final int DATA_GRAVITY = 12;
    public static final int DATA_TEMPERATURE = 13;
    public static final int DATA_OXYGEN = 14;
    public static final int DATA_EXPLORED = 15;
    public static final int DATA_STATUS = 16;
    public static final int DATA_LAST_IRON = 17;
    public static final int DATA_LAST_GOLD = 18;
    public static final int DATA_LAST_TITANIUM = 19;
    public static final int DATA_LAST_LITHIUM = 20;
    public static final int DATA_TOTAL_IRON = 21;
    public static final int DATA_TOTAL_GOLD = 22;
    public static final int DATA_TOTAL_TITANIUM = 23;
    public static final int DATA_TOTAL_LITHIUM = 24;
    public static final int DATA_MINERAL_IRON = 25;
    public static final int DATA_MINERAL_GOLD = 26;
    public static final int DATA_MINERAL_TITANIUM = 27;
    public static final int DATA_MINERAL_LITHIUM = 28;
    public static final int DATA_LAST_DISCOVERED_SYSTEM = 29;
    public static final int DATA_CONTROLLER_KIND = 30;
    public static final int DATA_STRUCTURE_FORMED = 31;
    public static final int DATA_BUILD_PROGRESS = 32;
    public static final int DATA_BUILD_TYPE = 33;
    public static final int DATA_SELECTED_RESOURCE = 34;
    public static final int DATA_SELECTED_AMOUNT = 35;
    public static final int DATA_GROUND_ORDER_PROGRESS = 36;
    public static final int DATA_DOWNLOAD_DATA_ENABLED = 37;
    public static final int DATA_ANALYSIS_PROGRESS = 38;
    public static final int DATA_ANALYZING = 39;
    public static final int DATA_SELECTED_MOON = 40;
    public static final int DATA_SELECTED_ANALYZED = 41;
    public static final int DATA_ASTEROID_JOB = 42;
    public static final int DATA_POWER_BLOCKED = 43;
    public static final int DATA_COUNT = 44;

    private ServerPlayer viewer;
    private AsteroidBelt belt;
    @Nullable private OrbitalStationPayload stationPage;
    private long stationRevision = -1;
    private long nextStationAction;
    private long filterRevision = -1;
    private AsteroidPayload.Filters filters = new AsteroidPayload.Filters(0, java.util.List.of(), java.util.List.of());
    public void updateFilters(AsteroidPayload.Filters filters) { this.filters = filters; }
    public AsteroidPayload.Filters filters() { return filters; }

    private long asteroidRevision = -1;
    private long catalogRevision = -1;
    private int[] sentRemaining;
    private int syncCooldown;
    private java.util.List<Flight> flights = java.util.List.of();
    private final java.util.Map<java.util.UUID, java.util.UUID> flightRockets = new java.util.HashMap<>();
    private long flightSyncTick;
    private AsteroidPayload catalog = new AsteroidPayload(0, 0, java.util.List.of());

    private final ContainerData data;
    private final Container linkerContainer;
    @Nullable
    private final ObservatoryBlockEntity observatory;

    // Seed the view before the first screen init. Ordinary data slots arrive after the open packet.
    private static final int[] VIEW_FIELDS = {DATA_CONTROLLER_KIND, DATA_VIEW, DATA_SYSTEM_INDEX,
            DATA_SYSTEM_COUNT, DATA_PLANET_INDEX, DATA_STATUS, DATA_STRUCTURE_FORMED};
    @Nullable private ObservatoryScreenStatePayload initialView;

    public ObservatoryMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, new SimpleContainerData(DATA_COUNT), null);
        for (int field : VIEW_FIELDS) data.set(field, buffer.readVarInt());
        initialView = ObservatoryScreenStatePayload.STREAM_CODEC.decode(buffer);
    }

    public void writeView(RegistryFriendlyByteBuf buffer) {
        for (int field : VIEW_FIELDS) buffer.writeVarInt(data.get(field));
        ObservatoryScreenStatePayload.STREAM_CODEC.encode(buffer, observatory.screenStatePayload(containerId));
    }

    @Nullable public ObservatoryScreenStatePayload initialView() {
        return initialView;
    }

    public ObservatoryMenu(int containerId, Inventory inventory, ObservatoryBlockEntity observatory) {
        this(containerId, inventory, observatory.menuData(), observatory);
    }

    private ObservatoryMenu(
            int containerId,
            Inventory inventory,
            ContainerData data,
            @Nullable ObservatoryBlockEntity observatory
    ) {
        super(NFContent.OBSERVATORY_MENU.get(), containerId);
        this.data = data;
        this.observatory = observatory;
        if (observatory != null && inventory.player instanceof ServerPlayer player
                && observatory.controllerKind() == dev.spacedcore.block.ObservatoryBlock.Kind.OBSERVATORY) {
            viewer = player;
            belt = SpaceSavedData.get(player.serverLevel()).asteroids;
        }
        this.linkerContainer = observatory == null ? new SimpleContainer(1) : observatory;
        checkContainerDataCount(data, DATA_COUNT);
        this.addSlot(new Slot(this.linkerContainer, 0, 390, 22) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return canOperatePanel() && stack.getItem() instanceof RocketLinkerItem;
            }

            @Override
            public boolean mayPickup(Player player) {
                return canOperatePanel() && super.mayPickup(player);
            }

            @Override
            public boolean isActive() {
                return canOperatePanel() && (data.get(DATA_CONTROLLER_KIND)
                        == dev.spacedcore.block.ObservatoryBlock.Kind.OBSERVATORY.ordinal()
                        || data.get(DATA_CONTROLLER_KIND)
                        == dev.spacedcore.block.ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER.ordinal());
            }

        });
        this.addPlayerInventory(inventory);
        this.addDataSlots(data);
    }

    private void addPlayerInventory(Inventory inventory) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(
                        inventory,
                        column + row * 9 + 9,
                        PLAYER_INVENTORY_X + column * 18,
                        PLAYER_INVENTORY_Y + row * 18
                ) {
                    @Override
                    public boolean isActive() {
                        int kind = data.get(DATA_CONTROLLER_KIND);
                        return kind == dev.spacedcore.block.ObservatoryBlock.Kind.OBSERVATORY.ordinal()
                                || kind == dev.spacedcore.block.ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER.ordinal();
                    }
                });
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(
                    inventory,
                    column,
                    PLAYER_INVENTORY_X + column * 18,
                    PLAYER_HOTBAR_Y
            ) {
                @Override
                    public boolean isActive() {
                        int kind = data.get(DATA_CONTROLLER_KIND);
                        return kind == dev.spacedcore.block.ObservatoryBlock.Kind.OBSERVATORY.ordinal()
                                || kind == dev.spacedcore.block.ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER.ordinal();
                }
            });
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.observatory == null || this.observatory.getLevel() == null) {
            return true;
        }
        BlockPos pos = this.observatory.getBlockPos();
        return !this.observatory.isRemoved()
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!canOperatePanel() || index < 0 || index >= this.slots.size()) return ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack source = slot.getItem();
        ItemStack copy = source.copy();
        int playerStart = 1;
        int playerEnd = this.slots.size();
        if (index == 0) {
            if (!this.moveItemStackTo(source, playerStart, playerEnd, true)) return ItemStack.EMPTY;
        } else if (source.getItem() instanceof RocketLinkerItem) {
            if (!this.moveItemStackTo(source, 0, 1, false)) return ItemStack.EMPTY;
        } else {
            return ItemStack.EMPTY;
        }
        if (source.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!canOperatePanel() || player.isSpectator() || !stillValid(player)) return false;
        boolean ordinaryButton = id >= BUTTON_SOLAR && id <= BUTTON_CONNECT_SATELLITE;
        boolean planetButton = id >= BUTTON_SELECT_PLANET_BASE && id < BUTTON_SELECT_PLANET_BASE + 26;
        boolean moonButton = id >= BUTTON_SELECT_MOON_BASE && id < BUTTON_SELECT_MOON_BASE + 64;
        boolean systemButton = id >= BUTTON_SELECT_SYSTEM_BASE
                && id < BUTTON_SELECT_RESOURCE_BASE;
        boolean resourceButton = id >= BUTTON_SELECT_RESOURCE_BASE
                && id < BUTTON_SELECT_RESOURCE_BASE + BUTTON_SELECT_RESOURCE_LIMIT;
        boolean satelliteButton = id >= BUTTON_SELECT_SATELLITE_BASE
                && id < BUTTON_SELECT_SATELLITE_BASE + BUTTON_SELECT_SATELLITE_LIMIT;
        if (!ordinaryButton && !planetButton && !moonButton && !systemButton
                && !resourceButton && !satelliteButton) {
            return false;
        }
        if (this.observatory == null) {
            return true;
        }
        return player instanceof ServerPlayer serverPlayer && this.observatory.handleButton(serverPlayer, id);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (belt == null || !canOperatePanel() || --syncCooldown > 0) return;
        syncCooldown = 10;
        syncStations(0);
        syncFlights();
        if (filterRevision != observatory.filterRevision() || catalogRevision != belt.catalogRevision()) {
            filterRevision = observatory.filterRevision();
            var pinned = observatory.discardedTypes();
            var types = new java.util.LinkedHashSet<>(AsteroidConfig.typeIds());
            types.addAll(pinned);
            for (var body : belt.bodies()) if (body.scanned()) types.add(body.type().id());
            var updated = new AsteroidPayload.Filters(containerId, java.util.List.copyOf(types), pinned);
            if (!updated.equals(filters)) {
                filters = updated;
                PacketDistributor.sendToPlayer(viewer, filters);
            }
        }
        if (asteroidRevision == belt.revision()) return;
        asteroidRevision = belt.revision();
        if (catalogRevision != belt.catalogRevision()) {
            catalogRevision = belt.catalogRevision();
            sentRemaining = belt.bodies().stream().mapToInt(AsteroidBelt.Body::remaining).toArray();
            PacketDistributor.sendToPlayer(viewer, new AsteroidPayload(containerId, AsteroidConfig.limit(),
                    belt.bodies().stream().map(AsteroidPayload.Entry::from).toList()));
            return;
        }
        // Insertion order is stable until the next catalog revision.
        var changes = new java.util.ArrayList<AsteroidPayload.Remaining.Change>();
        int index = 0;
        for (var body : belt.bodies()) {
            if (sentRemaining[index] != body.remaining()) {
                sentRemaining[index] = body.remaining();
                changes.add(new AsteroidPayload.Remaining.Change(body.id(), body.remaining()));
            }
            index++;
        }
        if (!changes.isEmpty()) PacketDistributor.sendToPlayer(viewer, new AsteroidPayload.Remaining(containerId, changes));
    }

    private void syncFlights() {
        var level = viewer.serverLevel();
        var active = new java.util.ArrayList<Flight>();
        flightRockets.clear();
        belt.forEachFlight((id, target) -> {
            if (active.size() >= 4096 || !(level.getEntity(id) instanceof RocketEntity rocket)) return;
            var flight = rocket.miningFlight();
            if (flight != null && target.equals(flight.target())) {
                active.add(flight);
                flightRockets.put(flight.id(), id);
            }
        });
        if (active.equals(flights)) return;
        flights = java.util.List.copyOf(active);
        PacketDistributor.sendToPlayer(viewer, new AsteroidPayload.Flights(containerId, flights));
    }

    public void updateFlights(java.util.List<Flight> entries, long tick) {
        flights = entries;
        flightSyncTick = tick;
    }

    public java.util.List<Flight> flights() { return flights; }
    public long flightSyncTick() { return flightSyncTick; }

    public void asteroidAction(ServerPlayer player, AsteroidPayload.Action action) {
        if (!canOperatePanel() || player.isSpectator() || !stillValid(player)) return;
        if (action.operation() == AsteroidPayload.RECALL) {
            if (observatory == null || player != viewer || player.level() != observatory.getLevel()
                    || !stillValid(player) || !observatory.availableForMissions()) return;
            var rocketId = flightRockets.get(action.id());
            if (rocketId != null && player.serverLevel().getEntity(rocketId) instanceof RocketEntity rocket
                    && rocket.recallMining(action.id())) syncCooldown = 0;
            return;
        }
        if (observatory != null && player == viewer) {
            observatory.asteroidAction(player, action);
            syncCooldown = 0;
        }
    }

    public void updateAsteroids(AsteroidPayload payload) { catalog = payload; }
    public boolean hasAsteroidCatalog() { return catalog.containerId() == containerId; }
    public AsteroidPayload asteroids() { return catalog; }
    public boolean powerBlocked() { return data.get(DATA_POWER_BLOCKED) != 0; }
    public int asteroidJob() { return data.get(DATA_ASTEROID_JOB); }

    public int observationProgress() {
        return Math.max(0, this.data.get(DATA_OBSERVATION_PROGRESS));
    }

    public int miningProgress() {
        return Math.max(0, this.data.get(DATA_MINING_PROGRESS));
    }

    public boolean observing() {
        return this.data.get(DATA_OBSERVING) != 0;
    }

    public boolean mining() {
        return this.data.get(DATA_MINING) != 0;
    }

    public int analysisProgress() {
        return Math.max(0, this.data.get(DATA_ANALYSIS_PROGRESS));
    }

    public boolean analyzing() {
        return this.data.get(DATA_ANALYZING) != 0;
    }

    public int selectedMoon() {
        return this.data.get(DATA_SELECTED_MOON);
    }

    public boolean selectedAnalyzed() {
        return this.data.get(DATA_SELECTED_ANALYZED) != 0;
    }

    public boolean busy() {
        return this.observing() || this.mining() || this.analyzing();
    }

    public int view() {
        return this.data.get(DATA_VIEW);
    }

    public int systemIndex() {
        return Math.max(0, this.data.get(DATA_SYSTEM_INDEX));
    }

    public int systemCount() {
        return Math.max(0, this.data.get(DATA_SYSTEM_COUNT));
    }

    public int planetIndex() {
        return Math.max(0, this.data.get(DATA_PLANET_INDEX));
    }

    public int planetCount() {
        return Math.max(0, this.data.get(DATA_PLANET_COUNT));
    }

    public String systemName() {
        int packed = this.data.get(DATA_PREFIX);
        char first = (char) ((packed >>> 8) & 0xFF);
        char second = (char) (packed & 0xFF);
        if (first < 'a' || first > 'z' || second < 'a' || second > 'z') {
            return "??????????";
        }
        return "" + first + second + Math.max(0, this.data.get(DATA_SYSTEM_NUMBER));
    }

    public String planetName() {
        return this.systemName() + (char) ('a' + Math.min(25, this.planetIndex()));
    }

    public PlanetEnvironment environment() {
        return PlanetEnvironment.byOrdinal(this.data.get(DATA_ENVIRONMENT));
    }

    public int gravityMilliG() {
        return Math.max(0, this.data.get(DATA_GRAVITY));
    }

    public int temperatureCelsius() {
        return this.data.get(DATA_TEMPERATURE);
    }

    public int oxygenPermille() {
        return Math.max(0, this.data.get(DATA_OXYGEN));
    }

    public boolean explored() {
        return this.data.get(DATA_EXPLORED) != 0;
    }

    public int status() {
        return this.data.get(DATA_STATUS);
    }

    public int lastDiscoveredSystemIndex() {
        return this.data.get(DATA_LAST_DISCOVERED_SYSTEM);
    }

    public int lastMined(int dataIndex) {
        return Math.max(0, this.data.get(dataIndex));
    }

    public int totalMined(int dataIndex) {
        return Math.max(0, this.data.get(dataIndex));
    }

    public int mineralAbundance(int dataIndex) {
        return Math.max(0, this.data.get(dataIndex));
    }

    public int controllerKind() {
        return Math.max(0, this.data.get(DATA_CONTROLLER_KIND));
    }

    public boolean structureFormed() {
        return this.data.get(DATA_STRUCTURE_FORMED) != 0;
    }

    public boolean canOperatePanel() {
        int kind = controllerKind();
        return structureFormed() || (kind != dev.spacedcore.block.ObservatoryBlock.Kind.OBSERVATORY.ordinal()
                && kind != dev.spacedcore.block.ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER.ordinal());
    }

    public int buildProgress() {
        return Math.max(0, this.data.get(DATA_BUILD_PROGRESS));
    }

    public int buildType() {
        return Math.max(0, this.data.get(DATA_BUILD_TYPE));
    }

    public int selectedResourceIndex() {
        return Math.max(0, this.data.get(DATA_SELECTED_RESOURCE));
    }

    public int selectedAmountMode() {
        return Math.max(0, this.data.get(DATA_SELECTED_AMOUNT));
    }

    public int groundOrderProgress() {
        return Math.max(0, this.data.get(DATA_GROUND_ORDER_PROGRESS));
    }

    public boolean downloadDataEnabled() {
        return this.data.get(DATA_DOWNLOAD_DATA_ENABLED) != 0;
    }

    @Nullable public OrbitalStationPayload stations() { return stationPage; }
    public void receiveStations(OrbitalStationPayload payload) { stationPage = payload; }

    private void syncStations(int step) {
        if (observatory == null || viewer == null) return;
        var dimension = observatory.selectedOrbit();
        if (dimension == null) return;
        var data = OrbitalStations.get(viewer.serverLevel().getServer());
        boolean sameBody = stationPage != null && stationPage.orbit().equals(dimension.location());
        if (sameBody && step == 0 && stationRevision == data.revision()) return;
        stationRevision = data.revision();
        var entries = data.stations(dimension);
        int size = OrbitalStationPayload.PAGE_SIZE;
        int pages = Math.max(1, (entries.size() + size - 1) / size);
        int page = sameBody ? Math.clamp(stationPage.page() + step, 0, pages - 1) : 0;
        var rows = entries.subList(page * size, Math.min(entries.size(), (page + 1) * size)).stream()
                .map(s -> new OrbitalStationPayload.Row(s.id(), s.location().pos(), s.name(), s.dock())).toList();
        stationPage = new OrbitalStationPayload(containerId, dimension.location(), page, pages, rows);
        PacketDistributor.sendToPlayer(viewer, stationPage);
    }

    public void stationAction(ServerPlayer player, OrbitalStationPayload.Action action) {
        if (player != viewer || player.isSpectator() || observatory == null || stationPage == null
                || player.level() != observatory.getLevel() || !stillValid(player) || !canOperatePanel()
                || busy() || asteroidJob() != 0 || player.level().getGameTime() < nextStationAction) return;
        var dimension = observatory.selectedOrbit();
        if (dimension == null || !stationPage.orbit().equals(dimension.location())) return;
        nextStationAction = player.level().getGameTime() + 2;
        if (action.step() == 1 || action.step() == -1) {
            syncStations(action.step());
            return;
        }
        if (action.step() != 0 || !hasLinker() || stationPage.rows().stream()
                .noneMatch(row -> row.id().equals(action.station()))) return;
        var server = player.serverLevel().getServer();
        var station = OrbitalStations.get(server).station(action.station());
        if (station == null || !station.built() || !station.location().dimension().equals(dimension)) return;
        var level = OrbitDimensions.ensure(server, dimension);
        BlockPos pos = station.location().pos();
        BlockPos center = null;
        if (level != null) {
            if (station.dock()) {
                var pad = RocketStructure.findStationPad(level, pos).pad();
                if (pad != null) center = pad.center();
            } else if (OrbitalStations.validPlatform(level, pos)) {
                center = pos;
            }
        }
        if (center == null || level == null) {
            player.displayClientMessage(Component.translatable(station.dock()
                    ? "message.orionstech.rocket.invalid_pad" : "message.orionstech.orbit.missing"), true);
            return;
        }
        if (OrbitalStations.occupied(level, center)) {
            player.displayClientMessage(Component.translatable("message.orionstech.orbit.occupied"), true);
            return;
        }
        var stack = linkerContainer.getItem(0);
        boolean linked = station.dock()
                ? RocketLinkerItem.setStationWithConfirmation(stack, dimension, pos, station.name(), player)
                : RocketLinkerItem.setTargetWithConfirmation(stack, dimension, pos, player);
        linkerContainer.setChanged();
        if (linked) player.displayClientMessage(Component.translatable("message.orionstech.orbit.linked", center.toShortString()), true);
    }

    public boolean hasLinker() {
        return this.getSlot(0).hasItem() && this.getSlot(0).getItem().getItem() instanceof RocketLinkerItem;
    }

    public void saveScreenState(ObservatoryScreenStatePayload payload) {
        if (this.observatory != null && canOperatePanel()) {
            this.observatory.setScreenState(payload);
        }
    }
}
