package dev.spacedcore.client;

import dev.spacedcore.client.OrbitalMap.BodyPosition;
import dev.spacedcore.client.OrbitalMap.MapViewport;
import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.oriontech.neoforge.client.ModGuiStyle;

import dev.spacedcore.block.entity.ObservatoryBlockEntity;
import dev.spacedcore.block.ObservatoryBlock;
import dev.spacedcore.menu.ObservatoryMenu;
import dev.spacedcore.network.RenameCelestialPayload;
import dev.spacedcore.network.AsteroidPayload;
import dev.spacedcore.network.OrbitalStationPayload;
import dev.spacedcore.space.AsteroidOrbit;
import dev.spacedcore.space.SpaceTravelTrajectory;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.rocket.AsteroidMission.Flight;
import dev.spacedcore.rocket.AsteroidMission.Stage;
import net.neoforged.neoforge.network.PacketDistributor;
import dev.spacedcore.network.SpaceNetwork;
import dev.spacedcore.network.ObservatoryScreenStatePayload;
import dev.spacedcore.space.MoonSnapshot;
import dev.spacedcore.space.CelestialMass;
import dev.spacedcore.space.PlanetSnapshot;
import dev.spacedcore.space.SpaceCatalogSnapshot;
import dev.spacedcore.space.SpaceDisplayName;
import dev.spacedcore.space.SpaceIndustryData;
import dev.spacedcore.space.SpaceIndustrySnapshot;
import dev.spacedcore.space.SpaceNameFormatter;
import dev.spacedcore.space.SolarSystemCatalog;
import dev.spacedcore.space.ArtificialSatelliteData;
import dev.spacedcore.space.StarSystemSnapshot;
import dev.spacedcore.space.StarType;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.math.BigInteger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Interactive, physically scaled orbital map and zoomed-out star-system overview. */
public final class ObservatoryScreen extends AbstractContainerScreen<ObservatoryMenu> {
    private static final int OVERVIEW_FOCUS = -2;
    private static final int SOLAR_FOCUS = -1;
    private static final double AU_KILOMETERS = 149_597_870.7D;
    private static final double EARTH_MOON_DISTANCE_KILOMETERS = 384_400.0D;
    private static final double EARTH_MOON_DISTANCE_AU = EARTH_MOON_DISTANCE_KILOMETERS / AU_KILOMETERS;
    private static final double EARTH_MOON_TRAVEL_SECONDS = 10.0D;
    private static final double KILOMETERS_PER_LIGHT_YEAR = 9_460_730_472_580.8D;
    private static final double LOGISTICS_ORBIT_AU = EARTH_MOON_DISTANCE_KILOMETERS / AU_KILOMETERS * 0.2D;
    private static final double SIMULATED_SECONDS_PER_REAL_SECOND = AsteroidOrbit.SECONDS_PER_REAL_SECOND;
    private static final double MIN_LOCAL_ZOOM = 0.6D;
    private static final double MIN_SOLAR_LOCAL_ZOOM = 0.001D;
    private static final double MAX_LOCAL_ZOOM = 2_000_000.0D;
    private static final double MIN_OVERVIEW_ZOOM = 0.35D;
    private static final double MAX_OVERVIEW_ZOOM = 50.0D;
    private static final int CATALOG_LIST_WIDTH = 118;
    private static final int CATALOG_COLLAPSED_WIDTH = 16;
    private static final int CATALOG_ROW_HEIGHT = 16;
    private static final int CATALOG_VISIBLE_ROWS = 10;
    private static final int RESOURCE_DROPDOWN_ROWS = 6;

    private int focusSystemIndex = SOLAR_FOCUS;
    private boolean asteroidMode;
    private UUID selectedAsteroid;
    private UUID selectedFlight;
    private Button previousFlight, nextFlight, recallFlight;
    private final OrbitalMap.Targets<MapHit> mapTargets = new OrbitalMap.Targets<>();
    private int previousAsteroidCount;
    private Button asteroidManage, previousType, nextType, deleteScanned, pinType;
    private boolean managingAsteroids;
    private String managedType = "";
    private int confirmCount = -1;
    private long confirmUntil;
    private Button asteroidButton, asteroidSearch, asteroidPrevious, asteroidNext, asteroidAction;
    private boolean awaitingDiscovery;
    private int selectedSolarPlanet = 2;
    private double localZoom = 5.0D;
    private double overviewZoom = 2.8D;
    private double overviewCenterX;
    private double overviewCenterY;
    private double localCenterXAu;
    private double localCenterYAu;
    private int lockedPlanetSystem = Integer.MIN_VALUE;
    private int lockedPlanetIndex = -1;
    private int trackingOffsetX;
    private int trackingOffsetY;
    private boolean draggingMap;
    private boolean panelEnabled;
    private double dragStartMouseX;
    private double dragStartMouseY;
    private double dragStartCenterX;
    private double dragStartCenterY;
    private int locallySelectedSystem = Integer.MIN_VALUE;
    private int locallySelectedPlanet;
    private SelectedBody selectedBody = SelectedBody.PLANET;
    private int selectedMoonIndex;
    @Nullable
    private UUID selectedSatelliteUuid;
    private int lastCatalogSize = 1;
    private int lastSolarRevealPlanet = -1;
    private int catalogScroll;
    private int overviewReturnSystem = Integer.MIN_VALUE;
    private boolean catalogCollapsed;
    private boolean draggingCatalogScrollbar;

    private Button exoplanetButton;
    private Button observeButton;
    private Button solarObserveButton;
    private Button orbitEngraveButton;
    private Button previousStationPage, nextStationPage;
    private final Button[] stationRows = new Button[OrbitalStationPayload.PAGE_SIZE];
    private Button exploreButton;
    private Button explorationEngraveButton;
    private Button mineButton;
    private Button connectSatelliteButton;
    private Button renameButton;
    private Button saveRenameButton;
    private Button constructionSelectorButton;
    private Button constructionExecuteButton;
    private final List<Button> constructionOptionButtons = new ArrayList<>();
    private int selectedConstructionAction = ObservatoryBlockEntity.BUILD_MINING_MEGASTRUCTURE;
    private boolean constructionListOpen;
    private Button resourceButton;
    private Button amountButton;
    private Button deliverySelectorButton;
    private Button deliveryExecuteButton;
    private final List<Button> resourceOptionButtons = new ArrayList<>();
    private final List<Button> deliveryOptionButtons = new ArrayList<>();
    private boolean resourceListOpen;
    private int resourceListScroll;
    private int selectedDeliveryAction = ObservatoryMenu.BUTTON_START_TRANSPORT;
    private boolean deliveryListOpen;
    private EditBox renameField;
    private boolean renameArmed;
    private boolean renaming;
    private CelestialMass.Unit massUnit = CelestialMass.Unit.KILOGRAM;

    public ObservatoryScreen(ObservatoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 520;
        this.imageHeight = 340;
        this.inventoryLabelY = 10_000;
        if (menu.view() == ObservatoryBlockEntity.VIEW_SOLAR) {
            this.selectedSolarPlanet = menu.planetIndex();
        }
        if (menu.view() == ObservatoryBlockEntity.VIEW_EXOPLANET && menu.systemCount() > 0) {
            this.focusSystemIndex = menu.systemIndex();
            this.selectedBody = SelectedBody.STAR;
        }
        if (menu.initialView() != null && menu.initialView().initialized()) {
            this.restoreView(menu.initialView());
            if (menu.status() == ObservatoryBlockEntity.STATUS_SOLAR_PLANET_REVEALED) {
                this.lastSolarRevealPlanet = menu.planetIndex();
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        constructionOptionButtons.clear();
        resourceOptionButtons.clear();
        deliveryOptionButtons.clear();
        this.panelEnabled = this.menu.canOperatePanel();
        if (!this.panelEnabled) {
            this.draggingMap = this.draggingCatalogScrollbar = false;
            this.renameArmed = this.renaming = false;
            this.constructionListOpen = this.resourceListOpen = this.deliveryListOpen = false;
            this.setFocused(null);
            return;
        }
        this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.solar_system"),
                button -> this.focusSolarSystem()
        ).bounds(this.leftPos + 8, this.topPos + 22, 84, 18).build());
        this.exoplanetButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.star_map"),
                button -> this.openOverview()
        ).bounds(this.leftPos + 94, this.topPos + 22, 84, 18).build());
        this.observeButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.observe"),
                button -> this.sendButton(ObservatoryMenu.BUTTON_OBSERVE)
        ).bounds(this.leftPos + 180, this.topPos + 22, 76, 18).build());
        asteroidButton = addRenderableWidget(Button.builder(asteroidText("belt"), b -> {
            boolean enter = !asteroidMode;
            focusSolarSystem();
            if (enter) {
                asteroidMode = true;
                localZoom = 27.0D;
                selectAsteroid(0);
            }
            updateButtons();
        }).bounds(leftPos + 180, topPos + 22, 76, 18).build());
        asteroidManage = addRenderableWidget(Button.builder(asteroidText("manage"), b -> {
            managingAsteroids = !managingAsteroids;
            managedType = "";
            confirmCount = -1;
            updateButtons();
        }).bounds(leftPos + 367, topPos + 226, 142, 16).build());
        previousType = addRenderableWidget(Button.builder(Component.literal("<"), b -> cycleType(-1))
                .bounds(leftPos + 367, topPos + 69, 18, 18).build());
        nextType = addRenderableWidget(Button.builder(Component.literal(">"), b -> cycleType(1))
                .bounds(leftPos + 491, topPos + 69, 18, 18).build());
        deleteScanned = addRenderableWidget(Button.builder(asteroidText("bulk"), b -> {
            int count = managedCount();
            if (count <= 0) return;
            if (confirmCount == count && menuTime() < confirmUntil) {
                sendManagement(AsteroidPayload.DELETE_SCANNED);
            } else {
                confirmCount = count;
                confirmUntil = menuTime() + 80;
            }
            updateButtons();
        }).bounds(leftPos + 367, topPos + 110, 142, 18).build());
        pinType = addRenderableWidget(Button.builder(Component.empty(), b ->
                sendManagement(menu.filters().pinned().contains(managedType) ? AsteroidPayload.UNPIN : AsteroidPayload.PIN))
                .bounds(leftPos + 367, topPos + 164, 142, 18).build());
        asteroidPrevious = addRenderableWidget(Button.builder(Component.literal("<"), b -> selectAsteroid(-1))
                .bounds(leftPos + 367, topPos + 248, 20, 18).build());
        asteroidNext = addRenderableWidget(Button.builder(Component.literal(">"), b -> selectAsteroid(1))
                .bounds(leftPos + 489, topPos + 248, 20, 18).build());
        previousFlight = addRenderableWidget(Button.builder(Component.literal("<"), b -> selectFlight(-1))
                .bounds(leftPos + 182, topPos + 261, 19, 16).build());
        nextFlight = addRenderableWidget(Button.builder(Component.literal(">"), b -> selectFlight(1))
                .bounds(leftPos + 335, topPos + 261, 19, 16).build());
        recallFlight = addRenderableWidget(Button.builder(Component.translatable("gui.orionstech.mining.recall"), b -> {
            var selected = currentFlight();
            if (selected == null || !selected.canRecall()) return;
            b.active = false;
            PacketDistributor.sendToServer(new AsteroidPayload.Action(menu.containerId, AsteroidPayload.RECALL, selected.id()));
        }).bounds(leftPos + 182, topPos + 310, 172, 18).build());
        asteroidSearch = addRenderableWidget(Button.builder(asteroidText("search"), b -> sendAsteroid(AsteroidPayload.SEARCH))
                .bounds(leftPos + 389, topPos + 248, 98, 18).build());
        asteroidAction = addRenderableWidget(Button.builder(asteroidText("scan"), b -> {
            var body = currentAsteroid();
            if (body != null) sendAsteroid(!body.scanned() ? AsteroidPayload.SCAN
                    : body.remaining() == 0 ? AsteroidPayload.DELETE : AsteroidPayload.LINK);
        }).bounds(leftPos + 367, topPos + 270, 142, 18).build());
        this.solarObserveButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.solar_observe"),
                button -> this.sendButton(ObservatoryMenu.BUTTON_SOLAR_OBSERVE)
        ).bounds(this.leftPos + 258, this.topPos + 22, 76, 18).build());
        this.addRenderableWidget(Button.builder(
                Component.literal("-"),
                button -> this.zoomOut()
        ).bounds(this.leftPos + 336, this.topPos + 22, 20, 18).build());
        this.addRenderableWidget(Button.builder(
                Component.literal("+"),
                button -> this.zoomIn()
        ).bounds(this.leftPos + 358, this.topPos + 22, 20, 18).build());
        this.orbitEngraveButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.engrave_orbit"),
                button -> this.sendButton(ObservatoryMenu.BUTTON_ENGRAVE_ORBIT)
        ).bounds(this.leftPos + 366, this.topPos + 300, 146, 18).build());
        previousStationPage = addRenderableWidget(Button.builder(Component.literal("<"), button -> stationAction(-1, -1))
                .bounds(leftPos + 319, topPos + 246, 18, 16).build());
        nextStationPage = addRenderableWidget(Button.builder(Component.literal(">"), button -> stationAction(1, -1))
                .bounds(leftPos + 339, topPos + 246, 18, 16).build());
        for (int i = 0; i < stationRows.length; i++) {
            int row = i;
            stationRows[i] = addRenderableWidget(Button.builder(Component.empty(), button -> stationAction(0, row))
                    .bounds(leftPos + 182, topPos + 264 + 20 * i, 175, 18).build());
        }
        this.exploreButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.analyze"),
                button -> this.sendButton(ObservatoryMenu.BUTTON_ANALYZE)
        ).bounds(this.leftPos + 370, this.topPos + 248, 68, 18).build());
        this.mineButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.mine"),
                button -> this.sendButton(ObservatoryMenu.BUTTON_MINE)
        ).bounds(this.leftPos + 440, this.topPos + 248, 70, 18).build());
        this.connectSatelliteButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.connect_satellite"),
                button -> this.sendButton(ObservatoryMenu.BUTTON_CONNECT_SATELLITE)
        ).bounds(this.leftPos + 370, this.topPos + 248, 140, 18).build());
        this.explorationEngraveButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.observatory.engrave_exploration"),
                button -> this.sendButton(ObservatoryMenu.BUTTON_ENGRAVE_EXPLORATION)
        ).bounds(this.leftPos + 366, this.topPos + 318, 146, 18).build());
        this.renameButton = this.addRenderableWidget(Button.builder(
                Component.literal("\u270E"),
                button -> this.beginRename()
        ).bounds(this.leftPos + 492, this.topPos + 50, 16, 16).build());
        this.renameField = this.addRenderableWidget(new EditBox(
                this.font,
                this.leftPos + 370,
                this.topPos + 50,
                116,
                18,
                Component.translatable("screen.spaced_core.observatory.rename_hint")
        ));
        this.renameField.setMaxLength(SpaceDisplayName.MAX_LENGTH);
        this.saveRenameButton = this.addRenderableWidget(Button.builder(
                Component.literal("\u2713"),
                button -> this.submitRename()
        ).bounds(this.leftPos + 488, this.topPos + 50, 20, 18).build());
        this.constructionSelectorButton = this.addRenderableWidget(Button.builder(
                Component.empty(), button -> this.toggleConstructionList()
        ).bounds(this.leftPos + 8, this.topPos + 276, 360, 18).build());
        this.constructionExecuteButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.space.execute_action"),
                button -> this.executeConstructionAction()
        ).bounds(this.leftPos + 370, this.topPos + 276, 142, 18).build());
        for (int action = ObservatoryBlockEntity.BUILD_MINING_MEGASTRUCTURE;
             action <= ObservatoryBlockEntity.BUILD_CARGO_SHIP; action++) {
            final int selectedAction = action;
            Button option = this.addRenderableWidget(Button.builder(
                    Component.translatable(constructionActionKey(action)),
                    button -> this.selectConstructionAction(selectedAction)
            ).bounds(this.leftPos + 8, this.topPos + 276 - action * 18, 360, 18).build());
            this.constructionOptionButtons.add(option);
        }
        this.resourceButton = this.addRenderableWidget(Button.builder(
                Component.empty(),
                button -> this.toggleResourceList()
        ).bounds(this.leftPos + 8, this.topPos + 298, 180, 18).build());
        for (int index = 0; index < RESOURCE_DROPDOWN_ROWS; index++) {
            final int optionIndex = index;
            Button option = this.addRenderableWidget(Button.builder(
                    Component.empty(),
                    button -> this.selectResourceOption(optionIndex)
            ).bounds(this.leftPos + 8, this.topPos + 280 - index * 18, 180, 18).build());
            this.resourceOptionButtons.add(option);
        }
        this.amountButton = this.addRenderableWidget(Button.builder(
                Component.empty(),
                button -> this.sendButton(ObservatoryMenu.BUTTON_CYCLE_AMOUNT)
        ).bounds(this.leftPos + 190, this.topPos + 298, 130, 18).build());
        this.deliverySelectorButton = this.addRenderableWidget(Button.builder(
                Component.empty(), button -> this.toggleDeliveryList()
        ).bounds(this.leftPos + 322, this.topPos + 298, 130, 18).build());
        this.deliveryExecuteButton = this.addRenderableWidget(Button.builder(
                Component.translatable("screen.spaced_core.space.execute_action"),
                button -> this.executeDeliveryAction()
        ).bounds(this.leftPos + 454, this.topPos + 298, 58, 18).build());
        int[] deliveryActions = {
                ObservatoryMenu.BUTTON_START_TRANSPORT,
                ObservatoryMenu.BUTTON_START_CREATIVE_TRANSPORT,
                ObservatoryMenu.BUTTON_CANCEL_TRANSPORT
        };
        for (int index = 0; index < deliveryActions.length; index++) {
            final int selectedAction = deliveryActions[index];
            Button option = this.addRenderableWidget(Button.builder(
                    Component.translatable(deliveryActionKey(selectedAction)),
                    button -> this.selectDeliveryAction(selectedAction)
            ).bounds(this.leftPos + 322, this.topPos + 280 - index * 18, 190, 18).build());
            this.deliveryOptionButtons.add(option);
        }
        this.lastCatalogSize = this.catalog().systems().size();
        this.updateButtons();
    }

    private void restoreView(ObservatoryScreenStatePayload state) {
        this.focusSystemIndex = state.focusSystemIndex();
        this.selectedSolarPlanet = state.selectedSolarPlanet();
        this.localZoom = state.localZoom();
        this.overviewZoom = state.overviewZoom();
        this.overviewCenterX = state.overviewCenterX();
        this.overviewCenterY = state.overviewCenterY();
        this.localCenterXAu = state.localCenterXAu();
        this.localCenterYAu = state.localCenterYAu();
        this.lockedPlanetSystem = state.lockedPlanetSystem();
        this.lockedPlanetIndex = state.lockedPlanetIndex();
        this.trackingOffsetX = state.trackingOffsetX();
        this.trackingOffsetY = state.trackingOffsetY();
        this.locallySelectedSystem = state.locallySelectedSystem();
        this.locallySelectedPlanet = state.locallySelectedPlanet();
        this.selectedBody = switch (state.selectedBody()) {
            case 0 -> SelectedBody.STAR;
            case 2 -> SelectedBody.MOON;
            default -> SelectedBody.PLANET;
        };
        this.selectedMoonIndex = state.selectedMoonIndex();
        this.selectedSatelliteUuid = parseUuid(state.selectedSatelliteUuid());
        this.overviewReturnSystem = state.overviewReturnSystem();
        this.catalogScroll = state.catalogScroll();
        this.catalogCollapsed = state.catalogCollapsed();
        this.asteroidMode = state.asteroidMode();
        this.selectedAsteroid = state.selectedAsteroid();
        this.selectedFlight = state.selectedFlight();
        this.massUnit = state.massUnit();
        this.selectedConstructionAction = state.constructionAction();
        this.selectedDeliveryAction = state.deliveryAction();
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

    @Override
    public void onClose() {
        if (this.menu.canOperatePanel() && this.minecraft.player != null && !this.minecraft.player.isSpectator()) {
            SpaceNetwork.sendObservatoryScreenState(this.snapshotView());
        }
        super.onClose();
    }

    private ObservatoryScreenStatePayload snapshotView() {
        return new ObservatoryScreenStatePayload(
                this.menu.containerId,
                true,
                this.focusSystemIndex,
                this.selectedSolarPlanet,
                this.localZoom,
                this.overviewZoom,
                this.overviewCenterX,
                this.overviewCenterY,
                this.localCenterXAu,
                this.localCenterYAu,
                this.lockedPlanetSystem,
                this.lockedPlanetIndex,
                this.trackingOffsetX,
                this.trackingOffsetY,
                this.locallySelectedSystem,
                this.locallySelectedPlanet,
                this.selectedBody.ordinal(),
                this.selectedMoonIndex,
                this.selectedSatelliteUuid == null ? "" : this.selectedSatelliteUuid.toString(),
                this.overviewReturnSystem,
                this.catalogScroll,
                this.catalogCollapsed,
                this.asteroidMode,
                this.selectedAsteroid,
                this.selectedFlight,
                this.massUnit,
                this.selectedConstructionAction,
                this.selectedDeliveryAction
        );
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.panelEnabled != this.menu.canOperatePanel()) this.rebuildWidgets();
        if (!this.panelEnabled) return;
        int currentSize = this.catalog().systems().size();
        if (currentSize > this.lastCatalogSize && this.menu.systemCount() > 0) {
            this.focusSystemIndex = this.menu.systemIndex();
            this.localZoom = this.defaultLocalZoom(this.currentSystem());
            this.selectedBody = SelectedBody.STAR;
        }
        this.lastCatalogSize = currentSize;
        StarSystemSnapshot solar = this.catalog().systems().stream()
                .filter(StarSystemSnapshot::solar)
                .findFirst()
                .orElse(null);
        if (this.menu.status() == ObservatoryBlockEntity.STATUS_SOLAR_PLANET_REVEALED
                && solar != null
                && this.isPlanetVisible(solar, this.menu.planetIndex())
                && this.lastSolarRevealPlanet != this.menu.planetIndex()) {
            this.selectedSolarPlanet = this.menu.planetIndex();
            this.lastSolarRevealPlanet = this.menu.planetIndex();
        }
        if (this.focusSystemIndex == SOLAR_FOCUS && solar != null
                && !this.isPlanetVisible(solar, this.selectedSolarPlanet)) {
            int serverSelection = this.menu.planetIndex();
            this.selectedSolarPlanet = this.isPlanetVisible(solar, serverSelection)
                    ? serverSelection
                    : SolarSystemCatalog.EARTH_INDEX;
        }
        if (solar != null && this.lockedPlanetSystem == solar.serverIndex()
                && !this.isPlanetVisible(solar, this.lockedPlanetIndex)) {
            this.clearPlanetLock();
        }
        this.updateButtons();
    }

    private void updateButtons() {
        if (this.exoplanetButton == null) {
            return;
        }
        boolean hasExternalSystems = this.catalog().systems().size() > 1 || this.menu.systemCount() > 0;
        boolean externalFocused = this.focusSystemIndex >= 0;
        PlanetSnapshot focusedPlanet = this.selectedPlanet(this.currentSystem());
        boolean planetFocused = this.selectedBody == SelectedBody.PLANET && focusedPlanet != null;
        boolean bodyFocused = (this.selectedBody == SelectedBody.PLANET || this.selectedBody == SelectedBody.MOON)
                && focusedPlanet != null;
        boolean earthFocused = planetFocused
                && this.focusSystemIndex == SOLAR_FOCUS
                && focusedPlanet != null
                && focusedPlanet.name().equals("earth");
        boolean infrastructureController = this.isInfrastructureController();
        boolean celestialControlTower = this.isCelestialControlTower();
        boolean solarFocused = this.focusSystemIndex == SOLAR_FOCUS;
        boolean solarPlanetsRemain = this.hasUnrevealedSolarPlanet();
        this.exoplanetButton.active = hasExternalSystems;
        this.exoplanetButton.setMessage(Component.translatable(hasExternalSystems
                ? "screen.spaced_core.observatory.star_map"
                : "screen.spaced_core.observatory.exoplanet_locked"));
        this.observeButton.visible = !infrastructureController && !celestialControlTower && !solarFocused;
        this.observeButton.active = this.observeButton.visible && !this.menu.busy();
        this.solarObserveButton.visible = !infrastructureController && !celestialControlTower && solarFocused;
        this.solarObserveButton.active = this.solarObserveButton.visible
                && solarPlanetsRemain
                && !this.menu.busy();
        this.solarObserveButton.setMessage(Component.translatable(solarPlanetsRemain
                ? "screen.spaced_core.observatory.solar_observe"
                : "screen.spaced_core.observatory.solar_observe_complete"));
        boolean canEngraveOrbit = !infrastructureController && !celestialControlTower
                && this.menu.controllerKind() == ObservatoryBlock.Kind.OBSERVATORY.ordinal()
                && this.menu.structureFormed()
                && bodyFocused
                && this.menu.hasLinker();
        this.orbitEngraveButton.visible = !infrastructureController && !celestialControlTower;
        this.orbitEngraveButton.active = canEngraveOrbit && !this.menu.busy();
        this.exploreButton.visible = !infrastructureController && (externalFocused && planetFocused || earthFocused);
        this.mineButton.visible = !infrastructureController && externalFocused && planetFocused;
        if (celestialControlTower) {
            this.exploreButton.visible = false;
            this.mineButton.visible = false;
        }
        boolean observatory = this.menu.controllerKind() == ObservatoryBlock.Kind.OBSERVATORY.ordinal();
        this.exploreButton.visible = observatory && !celestialControlTower && bodyFocused;
        this.exploreButton.setMessage(Component.translatable("screen.spaced_core.observatory.analyze"));
        this.exploreButton.active = this.exploreButton.visible
                && !this.menu.busy() && !this.menu.selectedAnalyzed() && this.menu.structureFormed();
        this.mineButton.active = externalFocused && planetFocused && this.menu.explored() && !this.menu.busy();
        this.explorationEngraveButton.visible = observatory && bodyFocused && this.menu.selectedAnalyzed();
        this.explorationEngraveButton.active = this.explorationEngraveButton.visible
                && this.menu.hasLinker() && !this.menu.busy() && this.menu.structureFormed();
        this.connectSatelliteButton.visible = celestialControlTower;
        this.connectSatelliteButton.active = celestialControlTower
                && this.menu.structureFormed()
                && this.menu.hasLinker()
                && this.selectedSatelliteUuid != null;
        this.updateInfrastructureButtons();
        updateAsteroidButtons(observatory && solarFocused);
        updateStationButtons(observatory && bodyFocused && !asteroidMode && !menu.busy() && menu.asteroidJob() == 0);
        this.updateRenameControls();
    }

    private static Component asteroidText(String key, Object... args) {
        return Component.translatable("screen.orionstech.asteroid." + key, args);
    }

    private void cycleType(int step) {
        var types = menu.filters().available();
        int index = Math.floorMod(types.indexOf(managedType) + 1 + step, types.size() + 1);
        managedType = index == 0 ? "" : types.get(index - 1);
        confirmCount = -1;
        updateButtons();
    }

    private int managedCount() {
        int count = 0;
        for (var entry : menu.asteroids().entries()) {
            if (entry.scanned() && (managedType.isEmpty() || managedType.equals(entry.type()))) count++;
        }
        return count;
    }

    private void sendManagement(int operation) {
        confirmCount = -1;
        PacketDistributor.sendToServer(new AsteroidPayload.Action(menu.containerId, operation, new UUID(0, 0), managedType));
    }

    private void updateManagement() {
        if (!asteroidMode) {
            managingAsteroids = false;
            confirmCount = -1;
        }
        asteroidManage.visible = asteroidMode;
        asteroidManage.setMessage(asteroidText(managingAsteroids ? "details" : "manage"));
        previousType.visible = nextType.visible = deleteScanned.visible = pinType.visible = managingAsteroids;
        if (!managingAsteroids) return;
        if (!managedType.isEmpty() && !menu.filters().available().contains(managedType)) {
            managedType = "";
            confirmCount = -1;
        }
        previousType.active = nextType.active = !menu.filters().available().isEmpty();
        int count = managedCount();
        if (menuTime() >= confirmUntil || confirmCount != count) confirmCount = -1;
        deleteScanned.active = count > 0;
        deleteScanned.setMessage(asteroidText(confirmCount > 0 ? "confirm" : "bulk", count));
        pinType.active = !managedType.isEmpty();
        pinType.setMessage(asteroidText(menu.filters().pinned().contains(managedType) ? "pinned" : "pin"));
    }

    private void sendAsteroid(int operation) {
        awaitingDiscovery = operation == AsteroidPayload.SEARCH;
        PacketDistributor.sendToServer(new AsteroidPayload.Action(menu.containerId, operation,
                selectedAsteroid == null ? new UUID(0, 0) : selectedAsteroid));
    }

    private AsteroidPayload.Entry currentAsteroid() {
        for (var body : menu.asteroids().entries()) if (body.id().equals(selectedAsteroid)) return body;
        return null;
    }

    private void selectAsteroid(int offset) {
        var list = menu.asteroids().entries();
        if (list.isEmpty()) {
            selectedAsteroid = null;
            return;
        }
        int index = list.indexOf(currentAsteroid());
        selectedAsteroid = list.get(Math.floorMod(index + offset, list.size())).id();
        selectedFlight = null;
    }

    private Flight currentFlight() {
        for (var flight : menu.flights()) if (flight.id().equals(selectedFlight)) return flight;
        return null;
    }

    private void focusFlight(Flight flight) {
        selectedFlight = flight.id();
        for (var body : menu.asteroids().entries()) {
            if (body.id().equals(flight.target())) {
                selectedAsteroid = body.id();
                break;
            }
        }
    }

    private void selectFlight(int offset) {
        var flights = menu.flights();
        if (flights.isEmpty()) return;
        int index = flights.indexOf(currentFlight());
        focusFlight(flights.get(Math.floorMod(index + offset, flights.size())));
        updateButtons();
    }

    private void stationAction(int step, int row) {
        var page = menu.stations();
        if (page == null || row >= page.rows().size()) return;
        var id = row < 0 ? new UUID(0, 0) : page.rows().get(row).id();
        PacketDistributor.sendToServer(new OrbitalStationPayload.Action(menu.containerId, step, id));
    }

    private void updateStationButtons(boolean show) {
        var page = menu.stations();
        var system = currentSystem();
        var planet = selectedPlanet(system);
        var moon = selectedBody == SelectedBody.MOON ? selectedMoon(planet) : null;
        boolean visible = show && page != null && !page.rows().isEmpty() && system != null && planet != null
                && page.orbit().equals(OrbitDimensions.key(system.solar() ? "sol" : system.name(),
                moon == null ? planet.name() : moon.name()).location());
        previousStationPage.visible = nextStationPage.visible = visible && page.pages() > 1;
        previousStationPage.active = visible && page.page() > 0;
        nextStationPage.active = visible && page.page() + 1 < page.pages();
        for (int i = 0; i < stationRows.length; i++) {
            var button = stationRows[i];
            button.visible = visible && i < page.rows().size();
            if (!button.visible) continue;
            button.active = menu.hasLinker();
            var entry = page.rows().get(i);
            String label = Component.translatable("screen.orionstech.orbit." + (entry.dock() ? "dock" : "platform")).getString();
            String position = "  " + entry.position().toShortString();
            String name = entry.name().isBlank() ? label : label + " " + entry.name();
            button.setMessage(Component.literal(font.plainSubstrByWidth(name, Math.max(0, 166 - font.width(position))) + position));
        }
    }

    private void updateAsteroidButtons(boolean solar) {
        if (!solar) asteroidMode = false;
        asteroidButton.visible = solar;
        updateManagement();
        previousFlight.visible = nextFlight.visible = recallFlight.visible = asteroidMode && !menu.flights().isEmpty();
        asteroidButton.setMessage(asteroidText(asteroidMode ? "back" : "belt"));
        asteroidSearch.visible = asteroidPrevious.visible = asteroidNext.visible = asteroidAction.visible = asteroidMode && !managingAsteroids;
        if (!asteroidMode) return;
        renameArmed = renaming = false;
        solarObserveButton.visible = orbitEngraveButton.visible = false;
        exploreButton.visible = mineButton.visible = explorationEngraveButton.visible = false;
        var list = menu.asteroids().entries();
        // The initial belt snapshot can arrive a few ticks after the menu opens.
        if (menu.hasAsteroidCatalog() && ((awaitingDiscovery && list.size() > previousAsteroidCount) || currentAsteroid() == null)) {
            selectedAsteroid = list.isEmpty() ? null : list.getLast().id();
            if (selectedAsteroid != null) awaitingDiscovery = false;
        }
        previousAsteroidCount = list.size();
        boolean ready = !menu.busy() && menu.structureFormed();
        asteroidPrevious.active = asteroidNext.active = list.size() > 1;
        asteroidSearch.active = ready && list.size() < menu.asteroids().limit();
        var body = currentAsteroid();
        boolean scan = body == null || !body.scanned();
        boolean exhausted = !scan && body.remaining() == 0;
        asteroidAction.visible = body != null && !managingAsteroids;
        asteroidAction.active = ready && (scan || exhausted || menu.hasLinker());
        asteroidAction.setMessage(asteroidText(scan ? "scan" : exhausted ? "delete" : "link"));
        var flight = currentFlight();
        if (flight == null && !menu.flights().isEmpty()) {
            flight = menu.flights().getFirst();
            for (var candidate : menu.flights()) {
                if (candidate.target().equals(selectedAsteroid)) {
                    flight = candidate;
                    break;
                }
            }
            selectedFlight = flight.id();
        }
        previousFlight.active = nextFlight.active = menu.flights().size() > 1;
        recallFlight.active = menu.structureFormed() && flight != null && flight.canRecall();
    }

    private void updateInfrastructureButtons() {
        if (this.constructionSelectorButton == null) {
            return;
        }
        boolean spaceCenter = this.isSpaceCenter();
        boolean ground = this.isGroundLogistics();
        boolean infrastructure = spaceCenter || ground;
        boolean ready = this.menu.structureFormed() && this.menu.buildType() == ObservatoryBlockEntity.BUILD_NONE;
        StarSystemSnapshot selectedSystem = this.currentSystem();
        PlanetSnapshot selectedPlanet = this.selectedPlanet(selectedSystem);
        boolean proceduralPlanet = selectedSystem != null && selectedPlanet != null
                && !selectedSystem.solar() && selectedSystem.fixedCatalogId().isBlank()
                && !selectedPlanet.planetType().equals("orionstech:gas_giant");
        this.constructionSelectorButton.visible = spaceCenter;
        this.constructionExecuteButton.visible = spaceCenter;
        this.constructionSelectorButton.setMessage(Component.translatable(
                constructionActionKey(this.selectedConstructionAction)
        ));
        boolean selectedConstructionAllowed = this.constructionActionAllowed(
                this.selectedConstructionAction, ready, proceduralPlanet
        );
        this.constructionSelectorButton.active = ready;
        this.constructionExecuteButton.active = selectedConstructionAllowed;
        for (int index = 0; index < this.constructionOptionButtons.size(); index++) {
            int action = index + ObservatoryBlockEntity.BUILD_MINING_MEGASTRUCTURE;
            Button option = this.constructionOptionButtons.get(index);
            option.visible = spaceCenter && this.constructionListOpen;
            option.active = this.constructionActionAllowed(action, ready, proceduralPlanet);
        }
        List<String> resources = this.availableIndustryResources();
        if (!infrastructure || resources.isEmpty()) {
            this.resourceListOpen = false;
        }
        int resourceCount = resources.size();
        int selectedResourceIndex = resourceCount == 0
                ? 0
                : Math.floorMod(this.menu.selectedResourceIndex(), resourceCount);
        int maxResourceScroll = Math.max(0, resourceCount - RESOURCE_DROPDOWN_ROWS);
        if (!this.resourceListOpen) {
            this.resourceListScroll = Mth.clamp(
                    selectedResourceIndex - RESOURCE_DROPDOWN_ROWS / 2,
                    0,
                    maxResourceScroll
            );
        } else {
            this.resourceListScroll = Mth.clamp(this.resourceListScroll, 0, maxResourceScroll);
        }
        this.resourceButton.visible = infrastructure;
        this.amountButton.visible = infrastructure;
        boolean creativeTransport = spaceCenter && this.minecraft != null
                && this.minecraft.player != null && this.minecraft.player.isCreative();
        this.deliverySelectorButton.visible = spaceCenter;
        this.deliveryExecuteButton.visible = infrastructure;
        this.deliveryExecuteButton.setX(this.leftPos + (ground ? 322 : 454));
        this.deliveryExecuteButton.setWidth(ground ? 190 : 58);
        this.deliveryExecuteButton.setMessage(Component.translatable(ground
                ? "screen.spaced_core.space.request_delivery"
                : "screen.spaced_core.space.execute_action"));
        this.deliverySelectorButton.setMessage(Component.translatable(
                deliveryActionKey(this.selectedDeliveryAction)
        ));
        for (int index = 0; index < this.deliveryOptionButtons.size(); index++) {
            int action = switch (index) {
                case 1 -> ObservatoryMenu.BUTTON_START_CREATIVE_TRANSPORT;
                case 2 -> ObservatoryMenu.BUTTON_CANCEL_TRANSPORT;
                default -> ObservatoryMenu.BUTTON_START_TRANSPORT;
            };
            Button option = this.deliveryOptionButtons.get(index);
            option.visible = spaceCenter && this.deliveryListOpen
                    && (action != ObservatoryMenu.BUTTON_START_CREATIVE_TRANSPORT || creativeTransport);
            option.active = action == ObservatoryMenu.BUTTON_CANCEL_TRANSPORT
                    ? this.catalog().industry().transport().active()
                    : !this.catalog().industry().transport().active();
        }
        String resource = resources.isEmpty()
                ? "-"
                : resources.get(selectedResourceIndex);
        this.resourceButton.setMessage(Component.translatable(
                "screen.spaced_core.space.resource", resourceDisplayName(resource)
        ));
        for (int index = 0; index < this.resourceOptionButtons.size(); index++) {
            int resourceIndex = this.resourceListScroll + index;
            Button option = this.resourceOptionButtons.get(index);
            option.visible = infrastructure && this.resourceListOpen && resourceIndex < resources.size();
            option.active = this.menu.structureFormed();
            if (resourceIndex < resources.size()) {
                option.setMessage(Component.literal(resourceDisplayName(resources.get(resourceIndex))));
            }
        }
        BigInteger amount = this.selectedIndustryAmount();
        this.amountButton.setMessage(Component.translatable(
                "screen.spaced_core.space.amount", CelestialMass.Unit.TONNE.format(amount)
        ));
        this.resourceButton.active = this.menu.structureFormed() && !resources.isEmpty();
        this.amountButton.active = this.resourceButton.active;
        if (ground) {
            this.deliveryExecuteButton.active = this.resourceButton.active && this.menu.groundOrderProgress() == 0;
        } else if (this.selectedDeliveryAction == ObservatoryMenu.BUTTON_CANCEL_TRANSPORT) {
            this.deliveryExecuteButton.active = this.catalog().industry().transport().active()
                    && !this.catalog().industry().transport().cancelled();
        } else {
            this.deliveryExecuteButton.active = this.resourceButton.active
                    && !this.catalog().industry().transport().active()
                    && (this.selectedDeliveryAction != ObservatoryMenu.BUTTON_START_CREATIVE_TRANSPORT
                    || creativeTransport);
        }
    }

    private boolean constructionActionAllowed(int action, boolean ready, boolean proceduralPlanet) {
        if (!ready) {
            return false;
        }
        return switch (action) {
            case ObservatoryBlockEntity.BUILD_MINING_MEGASTRUCTURE,
                 ObservatoryBlockEntity.BUILD_SYSTEM_LOGISTICS ->
                    proceduralPlanet && this.selectedBody == SelectedBody.PLANET;
            case ObservatoryBlockEntity.BUILD_SOLAR_LOGISTICS,
                 ObservatoryBlockEntity.BUILD_CARGO_SHIP -> true;
            default -> false;
        };
    }

    private void toggleConstructionList() {
        this.constructionListOpen = !this.constructionListOpen;
        this.resourceListOpen = false;
        this.deliveryListOpen = false;
        this.updateInfrastructureButtons();
    }

    private void selectConstructionAction(int action) {
        this.selectedConstructionAction = action;
        this.constructionListOpen = false;
        this.updateInfrastructureButtons();
    }

    private void executeConstructionAction() {
        int button = switch (this.selectedConstructionAction) {
            case ObservatoryBlockEntity.BUILD_SYSTEM_LOGISTICS -> ObservatoryMenu.BUTTON_BUILD_SYSTEM_LOGISTICS;
            case ObservatoryBlockEntity.BUILD_SOLAR_LOGISTICS -> ObservatoryMenu.BUTTON_BUILD_SOLAR_LOGISTICS;
            case ObservatoryBlockEntity.BUILD_CARGO_SHIP -> ObservatoryMenu.BUTTON_LAUNCH_CARGO_SHIP;
            default -> ObservatoryMenu.BUTTON_BUILD_MINER;
        };
        this.sendButton(button);
    }

    private void toggleDeliveryList() {
        this.deliveryListOpen = !this.deliveryListOpen;
        this.constructionListOpen = false;
        this.resourceListOpen = false;
        this.updateInfrastructureButtons();
    }

    private void selectDeliveryAction(int action) {
        this.selectedDeliveryAction = action;
        this.deliveryListOpen = false;
        this.updateInfrastructureButtons();
    }

    private void executeDeliveryAction() {
        this.sendButton(this.isGroundLogistics()
                ? ObservatoryMenu.BUTTON_START_GROUND_ORDER
                : this.selectedDeliveryAction);
    }

    private void toggleResourceList() {
        List<String> resources = this.availableIndustryResources();
        if (resources.isEmpty()) {
            this.resourceListOpen = false;
            this.updateInfrastructureButtons();
            return;
        }
        if (!this.resourceListOpen) {
            int selectedIndex = Math.floorMod(this.menu.selectedResourceIndex(), resources.size());
            this.resourceListScroll = Mth.clamp(
                    selectedIndex - RESOURCE_DROPDOWN_ROWS / 2,
                    0,
                    Math.max(0, resources.size() - RESOURCE_DROPDOWN_ROWS)
            );
        }
        this.resourceListOpen = !this.resourceListOpen;
        this.constructionListOpen = false;
        this.deliveryListOpen = false;
        this.updateInfrastructureButtons();
    }

    private void selectResourceOption(int visibleOptionIndex) {
        int resourceIndex = this.resourceListScroll + visibleOptionIndex;
        List<String> resources = this.availableIndustryResources();
        if (resourceIndex >= 0 && resourceIndex < resources.size()) {
            this.sendButton(ObservatoryMenu.BUTTON_SELECT_RESOURCE_BASE + resourceIndex);
        }
        this.resourceListOpen = false;
        this.updateInfrastructureButtons();
    }

    private static String constructionActionKey(int action) {
        return switch (action) {
            case ObservatoryBlockEntity.BUILD_SYSTEM_LOGISTICS -> "screen.spaced_core.space.build_system_logistics";
            case ObservatoryBlockEntity.BUILD_SOLAR_LOGISTICS -> "screen.spaced_core.space.build_solar_logistics";
            case ObservatoryBlockEntity.BUILD_CARGO_SHIP -> "screen.spaced_core.space.launch_cargo";
            default -> "screen.spaced_core.space.build_miner";
        };
    }

    private static String deliveryActionKey(int action) {
        return switch (action) {
            case ObservatoryMenu.BUTTON_START_CREATIVE_TRANSPORT -> "screen.spaced_core.space.creative_transport";
            case ObservatoryMenu.BUTTON_CANCEL_TRANSPORT -> "screen.spaced_core.space.cancel_transport";
            default -> "screen.spaced_core.space.start_transport";
        };
    }

    private void focusSolarSystem() {
        asteroidMode = false;
        this.clearPlanetLock();
        this.clearSatelliteSelection();
        this.renameArmed = false;
        this.renaming = false;
        this.focusSystemIndex = SOLAR_FOCUS;
        this.overviewReturnSystem = SOLAR_FOCUS;
        this.localZoom = 5.0D;
        this.localCenterXAu = 0.0D;
        this.localCenterYAu = 0.0D;
        this.selectedBody = SelectedBody.PLANET;
        this.selectedMoonIndex = 0;
        this.sendButton(ObservatoryMenu.BUTTON_SOLAR);
        this.sendButton(ObservatoryMenu.BUTTON_SELECT_PLANET_BASE + this.selectedSolarPlanet);
    }

    private void openOverview() {
        if (this.catalog().systems().size() <= 1 && this.menu.systemCount() <= 0) {
            return;
        }
        StarSystemSnapshot focused = this.currentSystem();
        if (focused != null) {
            this.overviewReturnSystem = focused.serverIndex();
        }
        this.clearPlanetLock();
        this.clearSatelliteSelection();
        this.renameArmed = false;
        this.renaming = false;
        this.focusSystemIndex = OVERVIEW_FOCUS;
        this.overviewCenterX = 0.0D;
        this.overviewCenterY = 0.0D;
        this.sendButton(ObservatoryMenu.BUTTON_EXOPLANET);
    }

    private void focusSystem(StarSystemSnapshot system) {
        this.clearPlanetLock();
        this.clearSatelliteSelection();
        this.renameArmed = false;
        this.renaming = false;
        if (system.solar()) {
            this.focusSolarSystem();
            this.selectedBody = SelectedBody.STAR;
            return;
        }
        this.focusSystemIndex = system.serverIndex();
        this.localZoom = this.defaultLocalZoom(system);
        this.localCenterXAu = 0.0D;
        this.localCenterYAu = 0.0D;
        this.locallySelectedSystem = system.serverIndex();
        this.overviewReturnSystem = system.serverIndex();
        this.locallySelectedPlanet = 0;
        this.selectedBody = SelectedBody.STAR;
        this.selectedMoonIndex = 0;
        this.sendButton(ObservatoryMenu.BUTTON_SELECT_SYSTEM_BASE + system.serverIndex());
    }

    private double defaultLocalZoom(StarSystemSnapshot system) {
        if (system == null || system.planets().isEmpty()) {
            return 5.0D;
        }
        double outerOrbit = system.planets().get(system.planets().size() - 1).orbitalDistanceAu();
        return Mth.clamp(150.0D / Math.max(0.1D, outerOrbit), 0.8D, 300.0D);
    }

    private void sendButton(int id) {
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.gameMode == null) {
            return;
        }
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
    }

    private boolean canRenameSelection() {
        StarSystemSnapshot system = this.currentSystem();
        if (this.selectedSatelliteUuid != null) {
            return this.selectedSatellite() != null;
        }
        if (system == null
                || system.solar()
                || system.serverIndex() < 0
                || !system.fixedCatalogId().isBlank()) {
            return false;
        }
        return switch (this.selectedBody) {
            case STAR -> true;
            case PLANET -> this.selectedPlanet(system) != null;
            case MOON -> this.selectedMoon(this.selectedPlanet(system)) != null;
        };
    }

    private void updateRenameControls() {
        if (this.renameButton == null || this.renameField == null || this.saveRenameButton == null) {
            return;
        }
        if (!this.canRenameSelection()) {
            this.renaming = false;
            this.renameArmed = false;
        }
        this.renameButton.visible = this.renameArmed && !this.renaming;
        this.renameButton.active = this.renameButton.visible;
        this.renameField.visible = this.renaming;
        this.renameField.setEditable(this.renaming);
        this.saveRenameButton.visible = this.renaming;
        this.saveRenameButton.active = this.renaming;
    }

    private void beginRename() {
        if (!this.canRenameSelection()) {
            return;
        }
        this.renaming = true;
        String customName = this.selectedCustomName();
        this.renameField.setValue(customName.isBlank() ? this.selectedDisplayName() : customName);
        this.renameField.setFocused(true);
        this.setFocused(this.renameField);
        this.updateRenameControls();
    }

    private void submitRename() {
        StarSystemSnapshot system = this.currentSystem();
        if (!this.renaming || system == null) {
            this.cancelRename();
            return;
        }
        if (this.selectedSatelliteUuid != null) {
            SpaceNetwork.sendRename(new RenameCelestialPayload(
                    system.serverIndex(),
                    RenameCelestialPayload.SATELLITE,
                    -1,
                    -1,
                    this.renameField.getValue(),
                    this.selectedSatelliteUuid.toString()
            ));
        } else {
            if (system.solar() || system.serverIndex() < 0) {
                this.cancelRename();
                return;
            }
        int planetIndex = this.selectedPlanetIndex(system);
        int bodyType = switch (this.selectedBody) {
            case STAR -> RenameCelestialPayload.STAR;
            case PLANET -> RenameCelestialPayload.PLANET;
            case MOON -> RenameCelestialPayload.MOON;
        };
        SpaceNetwork.sendRename(new RenameCelestialPayload(
                system.serverIndex(),
                bodyType,
                planetIndex,
                this.selectedBody == SelectedBody.MOON ? this.selectedMoonIndex : -1,
                this.renameField.getValue()
        ));
        }
        this.renaming = false;
        this.renameField.setFocused(false);
        this.setFocused(null);
        this.updateRenameControls();
    }

    private void cancelRename() {
        this.renaming = false;
        if (this.renameField != null) {
            this.renameField.setFocused(false);
        }
        this.setFocused(null);
        this.updateRenameControls();
    }

    private String selectedCustomName() {
        if (this.selectedSatelliteUuid != null) {
            ArtificialSatelliteData satellite = this.selectedSatellite();
            return satellite == null ? "" : satellite.customName();
        }
        StarSystemSnapshot system = this.currentSystem();
        if (system == null) {
            return "";
        }
        return switch (this.selectedBody) {
            case STAR -> system.customName();
            case PLANET -> {
                PlanetSnapshot planet = this.selectedPlanet(system);
                yield planet == null ? "" : planet.customName();
            }
            case MOON -> {
                MoonSnapshot moon = this.selectedMoon(this.selectedPlanet(system));
                yield moon == null ? "" : moon.customName();
            }
        };
    }

    private String selectedDisplayName() {
        if (this.selectedSatelliteUuid != null) {
            ArtificialSatelliteData satellite = this.selectedSatellite();
            if (satellite == null) {
                return "";
            }
            return this.satelliteDisplayName(satellite);
        }
        StarSystemSnapshot system = this.currentSystem();
        if (system == null) {
            return "";
        }
        return switch (this.selectedBody) {
            case STAR -> this.systemName(system).getString();
            case PLANET -> {
                PlanetSnapshot planet = this.selectedPlanet(system);
                yield planet == null ? "" : this.planetName(system, planet).getString();
            }
            case MOON -> {
                MoonSnapshot moon = this.selectedMoon(this.selectedPlanet(system));
                yield moon == null ? "" : this.moonName(system, moon).getString();
            }
        };
    }

    private String satelliteDisplayName(ArtificialSatelliteData satellite) {
        return satellite.customName().isBlank()
                ? Component.translatable("screen.spaced_core.observatory.satellite").getString()
                : satellite.customName();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MultiblockTerminal.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        if (!this.panelEnabled) {
            this.drawPlayerInventory(graphics);
            return;
        }

        MapViewport fullViewport = this.mapViewport();
        MapViewport viewport = this.activeMapViewport();
        this.mapTargets.begin(this.focusSystemIndex, viewport);
        graphics.fill(fullViewport.left(), fullViewport.top(), fullViewport.right(), fullViewport.bottom(), 0xFF010207);
        graphics.enableScissor(viewport.left(), viewport.top(), viewport.right(), viewport.bottom());
        this.renderBackgroundStars(graphics, viewport);
        if (this.focusSystemIndex == OVERVIEW_FOCUS) {
            this.renderSystemOverview(graphics, viewport, mouseX, mouseY);
        } else {
            this.renderOrbitalSystem(graphics, viewport, mouseX, mouseY, partialTick);
        }
        graphics.disableScissor();
        if (this.focusSystemIndex == OVERVIEW_FOCUS) {
            this.renderCatalogList(graphics, mouseX, mouseY);
        }
        if (!this.isInfrastructureController()) {
            graphics.fill(this.leftPos + 384, this.topPos + 17, this.leftPos + 512, this.topPos + 43, ModGuiStyle.BORDER);
            graphics.fill(this.leftPos + 385, this.topPos + 18, this.leftPos + 511, this.topPos + 42, 0xFF1A2330);
        }
        if (!this.isInfrastructureController()) this.drawPlayerInventory(graphics);
        graphics.fill(this.leftPos + 364, this.topPos + 46, this.leftPos + 512, this.topPos + 242, ModGuiStyle.BORDER);

        if (this.isInfrastructureController()) {
            graphics.fill(this.leftPos + 4, this.topPos + 272, this.leftPos + 516, this.topPos + 336, ModGuiStyle.BORDER);
            if (this.menu.buildType() != ObservatoryBlockEntity.BUILD_NONE) {
                MultiblockTerminal.progress(graphics, leftPos + 8, topPos + 322, 504,
                        menu.buildProgress(), ObservatoryBlockEntity.BUILD_TIME);
            }
        }

        if (this.menu.observing()) {
            this.drawProgress(graphics, this.menu.observationProgress(), ObservatoryBlockEntity.OBSERVATION_TIME);
        } else if (this.menu.analyzing()) {
            this.drawProgress(graphics, this.menu.analysisProgress(), ObservatoryBlockEntity.ANALYSIS_TIME);
        } else if (this.menu.mining()) {
            this.drawProgress(graphics, this.menu.miningProgress(), ObservatoryBlockEntity.MINING_TIME);
        }
    }

    private void drawPlayerInventory(GuiGraphics graphics) {
        graphics.fill(
                this.leftPos + 4,
                this.topPos + 242,
                this.leftPos + 516,
                this.topPos + this.imageHeight - 4,
                ModGuiStyle.BORDER
        );
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                drawSlot(
                        graphics,
                        this.leftPos + ObservatoryMenu.PLAYER_INVENTORY_X + column * 18,
                        this.topPos + ObservatoryMenu.PLAYER_INVENTORY_Y + row * 18
                );
            }
        }
        for (int column = 0; column < 9; column++) {
            drawSlot(
                    graphics,
                    this.leftPos + ObservatoryMenu.PLAYER_INVENTORY_X + column * 18,
                    this.topPos + ObservatoryMenu.PLAYER_HOTBAR_Y
            );
        }
    }

    private void renderBackgroundStars(GuiGraphics graphics, MapViewport viewport) {
        for (int index = 0; index < 95; index++) {
            int x = viewport.left() + Math.floorMod(index * 97 + index * index * 13, viewport.width());
            int y = viewport.top() + Math.floorMod(index * 53 + index * index * 7, viewport.height());
            int brightness = 90 + Math.floorMod(index * 47, 150);
            graphics.fill(x, y, x + 1, y + 1, 0xFF000000 | brightness << 16 | brightness << 8 | brightness);
        }
    }

    private void renderCatalogList(GuiGraphics graphics, int mouseX, int mouseY) {
        MapViewport full = this.mapViewport();
        int left = full.left();
        int top = full.top();
        int bottom = full.bottom();
        if (this.catalogCollapsed) {
            int right = left + CATALOG_COLLAPSED_WIDTH;
            graphics.fill(left, top, right, bottom, 0xF00A0E17);
            graphics.fill(right - 1, top, right, bottom, 0xFF283448);
            graphics.fill(left + 2, top + 3, right - 2, top + 17, 0xFF263245);
            graphics.drawCenteredString(this.font, ">", left + CATALOG_COLLAPSED_WIDTH / 2, top + 6, 0xDCE7F5);
            return;
        }
        int right = left + CATALOG_LIST_WIDTH;
        graphics.fill(left, top, right, bottom, 0xF00A0E17);
        graphics.fill(right - 1, top, right, bottom, 0xFF283448);
        graphics.drawString(
                this.font,
                Component.translatable("screen.spaced_core.observatory.discovered_objects"),
                left + 5,
                top + 5,
                0x8EC8FF,
                false
        );

        List<StarSystemSnapshot> systems = this.catalog().systems();
        this.clampCatalogScroll(systems.size());
        int rowTop = top + 22;
        for (int visibleIndex = 0; visibleIndex < CATALOG_VISIBLE_ROWS; visibleIndex++) {
            int catalogIndex = this.catalogScroll + visibleIndex;
            if (catalogIndex >= systems.size()) {
                break;
            }
            StarSystemSnapshot system = systems.get(catalogIndex);
            int y = rowTop + visibleIndex * CATALOG_ROW_HEIGHT;
            boolean hovered = mouseX >= left + 3 && mouseX < right - 8
                    && mouseY >= y && mouseY < y + CATALOG_ROW_HEIGHT - 1;
            boolean selected = system.serverIndex() == this.overviewReturnSystem;
            if (selected || hovered) {
                graphics.fill(
                        left + 3,
                        y,
                        right - 8,
                        y + CATALOG_ROW_HEIGHT - 1,
                        selected ? 0xAA23455A : 0x88404B5C
                );
            }
            String name = this.systemName(system).getString();
            String clipped = this.font.plainSubstrByWidth(name, CATALOG_LIST_WIDTH - 19);
            graphics.drawString(
                    this.font,
                    Component.literal(clipped),
                    left + 6,
                    y + 4,
                    selected ? 0x72FFB0 : hovered ? 0xFFFFFF : 0xC8D3E0,
                    false
            );
        }

        int arrowX = right - 14;
        graphics.fill(arrowX, top + 3, right - 2, top + 17, 0xFF263245);
        graphics.drawCenteredString(this.font, "<", arrowX + 6, top + 6, 0xDCE7F5);
        graphics.fill(arrowX, top + 19, right - 2, top + 31, 0xFF263245);
        graphics.drawCenteredString(this.font, "^", arrowX + 6, top + 21, 0xDCE7F5);
        graphics.fill(arrowX, bottom - 15, right - 2, bottom - 3, 0xFF263245);
        graphics.drawCenteredString(this.font, "v", arrowX + 6, bottom - 14, 0xDCE7F5);

        int trackTop = top + 34;
        int trackBottom = bottom - 18;
        int trackX = right - 6;
        graphics.fill(trackX, trackTop, trackX + 3, trackBottom, 0xFF151C28);
        int maxScroll = this.catalogMaxScroll(systems.size());
        int trackHeight = trackBottom - trackTop;
        int thumbHeight = maxScroll == 0
                ? trackHeight
                : Math.max(12, trackHeight * CATALOG_VISIBLE_ROWS / Math.max(CATALOG_VISIBLE_ROWS, systems.size()));
        int thumbY = maxScroll == 0
                ? trackTop
                : trackTop + (trackHeight - thumbHeight) * this.catalogScroll / maxScroll;
        graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbHeight, 0xFF6E819A);
    }

    private int catalogMaxScroll(int systemCount) {
        return Math.max(0, systemCount - CATALOG_VISIBLE_ROWS);
    }

    private void clampCatalogScroll(int systemCount) {
        this.catalogScroll = Mth.clamp(this.catalogScroll, 0, this.catalogMaxScroll(systemCount));
    }

    private void scrollCatalog(int amount) {
        this.catalogScroll += amount;
        this.clampCatalogScroll(this.catalog().systems().size());
    }

    private boolean catalogListContains(double mouseX, double mouseY) {
        MapViewport full = this.mapViewport();
        int width = this.catalogCollapsed ? CATALOG_COLLAPSED_WIDTH : CATALOG_LIST_WIDTH;
        return mouseX >= full.left() && mouseX < full.left() + width
                && mouseY >= full.top() && mouseY < full.bottom();
    }

    private void handleCatalogClick(double mouseX, double mouseY) {
        MapViewport full = this.mapViewport();
        if (this.catalogCollapsed) {
            if (mouseY < full.top() + 20) {
                this.catalogCollapsed = false;
            }
            return;
        }
        int right = full.left() + CATALOG_LIST_WIDTH;
        if (mouseX >= right - 16) {
            if (mouseY < full.top() + 18) {
                this.catalogCollapsed = true;
                this.draggingCatalogScrollbar = false;
                return;
            }
            if (mouseY < full.top() + 33) {
                this.scrollCatalog(-1);
                return;
            }
            if (mouseY >= full.bottom() - 17) {
                this.scrollCatalog(1);
                return;
            }
            int trackTop = full.top() + 34;
            int trackBottom = full.bottom() - 18;
            int maxScroll = this.catalogMaxScroll(this.catalog().systems().size());
            if (maxScroll > 0 && mouseY >= trackTop && mouseY < trackBottom) {
                this.draggingCatalogScrollbar = true;
                this.updateCatalogScrollFromMouse(mouseY);
            }
            return;
        }

        int row = (int) Math.floor((mouseY - (full.top() + 22)) / CATALOG_ROW_HEIGHT);
        if (row < 0 || row >= CATALOG_VISIBLE_ROWS) {
            return;
        }
        int catalogIndex = this.catalogScroll + row;
        List<StarSystemSnapshot> systems = this.catalog().systems();
        if (catalogIndex < 0 || catalogIndex >= systems.size()) {
            return;
        }
        StarSystemSnapshot selected = systems.get(catalogIndex);
        if (selected.solar()) {
            this.focusSolarSystem();
        } else {
            this.focusSystem(selected);
        }
    }

    private void updateCatalogScrollFromMouse(double mouseY) {
        MapViewport full = this.mapViewport();
        int trackTop = full.top() + 34;
        int trackBottom = full.bottom() - 18;
        int maxScroll = this.catalogMaxScroll(this.catalog().systems().size());
        if (maxScroll <= 0) {
            this.catalogScroll = 0;
            return;
        }
        double fraction = Mth.clamp(
                (mouseY - trackTop) / Math.max(1.0D, trackBottom - trackTop),
                0.0D,
                1.0D
        );
        this.catalogScroll = Mth.clamp((int) Math.round(fraction * maxScroll), 0, maxScroll);
    }

    private void renderSystemOverview(GuiGraphics graphics, MapViewport viewport, int mouseX, int mouseY) {
        for (StarSystemSnapshot system : this.catalog().systems()) {
            BodyPosition point = this.overviewPosition(system.mapXLightYears(), system.mapYLightYears(), viewport);
            int x = point.x(), y = point.y();
            if (!viewport.contains(x, y)) {
                continue;
            }
            int radius = system.solar() ? 4 : 3;
            this.mapTargets.add(new SystemHit(system), point, radius, 8);
            boolean hovered = distanceSquared(mouseX, mouseY, x, y) <= 64.0D;
            if (system.starType() == StarType.NEBULA) {
                this.drawNebula(graphics, x, y, 8, system.starColor(), hovered, system.name().hashCode());
            } else if (system.starType() == StarType.BLACK_HOLE) {
                this.drawAccretionDisk(graphics, x, y, 7, hovered, system.name().hashCode());
            } else if (system.starType() == StarType.STAR_CLUSTER) {
                this.drawStarCluster(graphics, x, y, 7, system.starColor(), hovered, system.name().hashCode());
            } else {
                this.drawGlow(graphics, x, y, radius, system.starColor(), hovered);
            }
            if (this.overviewZoom >= 1.5D || hovered) {
                graphics.drawString(this.font, this.systemName(system), x + 6, y - 4, hovered ? 0xFFFFFF : 0xAEBBD0, false);
            }
        }
        this.renderOverviewCargoTransport(graphics, viewport);
        graphics.drawString(
                this.font,
                Component.translatable("screen.spaced_core.observatory.overview_scale", format(this.overviewZoom)),
                viewport.left() + 6,
                viewport.bottom() - 13,
                0x718096,
                false
        );
    }

    private void renderOrbitalSystem(GuiGraphics graphics, MapViewport viewport, int mouseX, int mouseY, float partialTick) {
        StarSystemSnapshot system = this.currentSystem();
        if (system == null) {
            return;
        }
        long timeMillis = menuTime() * 50L + (long) (partialTick * 50);
        BodyPosition renderCenter = this.orbitalRenderCenter(system, viewport, timeMillis);
        double centerX = renderCenter.px(), centerY = renderCenter.py();
        if (system.solar()) {
            this.renderSolarRegions(graphics, viewport, centerX, centerY);
        }
        for (int index = 0; index < system.planets().size(); index++) {
            if (!this.isPlanetVisible(system, index)) {
                continue;
            }
            PlanetSnapshot planet = system.planets().get(index);
            double orbitRadius = planet.orbitalDistanceAu() * this.localZoom;
            if (orbitRadius > 1) {
                this.drawCircleOutline(graphics, centerX, centerY, orbitRadius, 0x443D526E);
            }
            if (system.solar()) {
                var binary = SolarSystemCatalog.binaryOrbit(planet.name());
                if (binary != null) this.renderBinaryOrbit(graphics, binary, centerX, centerY, timeMillis);
            }
        }
        this.renderStar(graphics, viewport, system, renderCenter, mouseX, mouseY);
        for (int index = 0; index < system.planets().size(); index++) {
            if (!this.isPlanetVisible(system, index)) {
                continue;
            }
            PlanetSnapshot planet = system.planets().get(index);
            BodyPosition position = this.bodyPosition(planet, centerX, centerY, timeMillis);
            int visibleRadius = OrbitalMap.bodyRadius(planet.radiusEarths(), this.localZoom, 1);
            this.renderPlanetInfrastructure(graphics, system, planet, position, visibleRadius, timeMillis);
            if (viewport.intersects(position.x(), position.y(), visibleRadius + 3)) {
                int reach = Math.max(8, visibleRadius + 2);
                this.mapTargets.add(new PlanetHit(index), position, visibleRadius, reach);
                boolean hovered = distanceSquared(mouseX, mouseY, position.x(), position.y()) <= (double) reach * reach;
                this.drawFilledCircle(graphics, position.x(), position.y(), visibleRadius, 0xFF000000 | planet.mapColor());
                boolean selected = !asteroidMode && this.selectedBody == SelectedBody.PLANET && this.selectedPlanetIndex(system) == index;
                if (selected || hovered) {
                    this.drawCircleOutline(graphics, position.x(), position.y(), Math.max(4, visibleRadius + 3),
                            selected ? 0xFF63F5A5 : 0xFFFFFFFF);
                }
                if (hovered || this.localZoom >= 18.0D) {
                    graphics.drawString(this.font, this.planetName(system, planet), position.x() + 6, position.y() - 4, 0xDCE7F5, false);
                }
            }
            // Children and their arcs can be visible even if the parent is offscreen.
            this.renderMoons(graphics, system, planet, index, position, timeMillis, viewport, mouseX, mouseY);
            this.renderArtificialSatellites(graphics, system, planet, index, position, timeMillis, viewport, mouseX, mouseY);
        }
        long tick = menuTime();
        if (system.solar()) renderAsteroids(graphics, viewport, centerX, centerY, tick);
        this.renderCargoTransport(graphics, system, viewport, centerX, centerY, timeMillis);
        if (system.solar()) renderMiningFlights(graphics, viewport, centerX, centerY, timeMillis, tick);
        graphics.drawString(this.font, this.systemName(system), viewport.left() + 6, viewport.top() + 6, 0xFFE69A, false);
        if (this.isPlanetLocked(system)) {
            graphics.drawString(
                    this.font,
                    Component.translatable(
                            "screen.spaced_core.observatory.planet_focus_locked",
                            this.planetName(system, system.planets().get(this.lockedPlanetIndex))
                    ),
                    viewport.left() + 6,
                    viewport.top() + 18,
                    0x72FFB0,
                    false
            );
        }
        graphics.drawString(
                this.font,
                Component.translatable("screen.spaced_core.observatory.orbit_scale", format(this.localZoom)),
                viewport.left() + 6,
                viewport.bottom() - 13,
                0x718096,
                false
        );
    }

    private void renderStar(GuiGraphics graphics, MapViewport viewport, StarSystemSnapshot system,
                            BodyPosition center, int mouseX, int mouseY) {
        int minimum = switch (system.starType()) {
            case NEBULA -> 18;
            case STAR_CLUSTER -> 12;
            default -> 2;
        };
        int visibleStarRadius = OrbitalMap.bodyRadius(system.starRadiusEarths(), this.localZoom, minimum);
        int radius = system.starType() == StarType.BLACK_HOLE ? Math.max(9, visibleStarRadius + 6) : visibleStarRadius;
        if (!viewport.intersects(center.px(), center.py(), radius * 1.3 + 5)) return;
        int centerX = center.x(), centerY = center.y();
        int reach = Math.max(8, radius + 3);
        this.mapTargets.add(new StarHit(), center, radius, reach);
        boolean highlighted = distanceSquared(mouseX, mouseY, centerX, centerY) <= (double) reach * reach
                || (!asteroidMode && this.selectedBody == SelectedBody.STAR);
        switch (system.starType()) {
            case NEBULA -> this.drawNebula(graphics, centerX, centerY, radius, system.starColor(), highlighted, system.name().hashCode());
            case BLACK_HOLE -> this.drawAccretionDisk(graphics, centerX, centerY, radius, highlighted, system.name().hashCode());
            case STAR_CLUSTER -> this.drawStarCluster(graphics, centerX, centerY, radius, system.starColor(), highlighted, system.name().hashCode());
            default -> this.drawGlow(graphics, centerX, centerY, radius, system.starColor(), highlighted);
        }
    }

    private void renderArtificialSatellites(
            GuiGraphics graphics,
            StarSystemSnapshot system,
            PlanetSnapshot planet,
            int planetIndex,
            BodyPosition planetPosition,
            long timeMillis,
            MapViewport viewport,
            int mouseX,
            int mouseY
    ) {
        for (ArtificialSatelliteData satellite : this.catalog().satellites()) {
            if (!satellite.systemName().equals(system.name())
                    || !satellite.planetName().equals(planet.name())) {
                continue;
            }
            // Artificial satellites use their real catalog radius directly and
            // disappear at the same minimum screen-space orbit as natural moons.
            double radius = satellite.orbitRadiusAu() * this.localZoom;
            if (radius < 8) continue;
            this.drawCircleOutline(graphics, planetPosition.px(), planetPosition.py(), radius, 0x6658D8FF);
            BodyPosition position = this.satellitePosition(satellite, planetPosition, timeMillis, radius);
            int x = position.x();
            int y = position.y();
            if (!viewport.intersects(x, y, 3)) continue;
            this.mapTargets.add(new SatelliteHit(satellite.uuid(), planetIndex), position, 3, 6);
            boolean hovered = distanceSquared(mouseX, mouseY, x, y) <= 36.0D;
            boolean selected = satellite.uuid().equals(this.selectedSatelliteUuid);
            int iconRadius = hovered ? 3 : 2;
            this.drawFilledCircle(graphics, x, y, iconRadius, 0xFFB9F2FF);
            this.drawCircleOutline(graphics, x, y, iconRadius + 1,
                    selected ? 0xFFFFFFFF : 0xFF4B9BD1);
            if (hovered || this.localZoom >= 18_000.0D) {
                graphics.drawString(
                        this.font,
                        Component.literal(this.satelliteDisplayName(satellite)),
                        x + 5,
                        y - 4,
                        0xB9F2FF,
                        false
                );
            }
        }
    }

    private BodyPosition satellitePosition(
            ArtificialSatelliteData satellite,
            BodyPosition planetPosition,
            long timeMillis,
            double radius
    ) {
        double simulatedSeconds = timeMillis / 1_000.0D * SIMULATED_SECONDS_PER_REAL_SECOND;
        double angle = satellite.phaseRadians()
                + simulatedSeconds * Math.PI * 2.0D / satellite.orbitalPeriodSeconds() * 0.5D;
        return planetPosition.orbit(radius, angle);
    }

    private void renderPlanetInfrastructure(
            GuiGraphics graphics,
            StarSystemSnapshot system,
            PlanetSnapshot planet,
            BodyPosition planetPosition,
            int visibleRadius,
            long timeMillis
    ) {
        SpaceIndustrySnapshot industry = this.catalog().industry();
        if (industry.miningSites().containsKey(planet.name())) {
            this.drawMiningMegastructure(graphics, planetPosition.x(), planetPosition.y(), visibleRadius);
        }
        boolean hasLogistics = industry.logisticsCenters().containsKey(planet.name())
                || (system.solar() && planet.name().equals("earth") && industry.solarLogisticsInstalled());
        if (hasLogistics) {
            BodyPosition logistics = this.logisticsOrbitPosition(planet, planetPosition, timeMillis);
            double orbitRadius = this.logisticsOrbitRadius();
            if (orbitRadius >= 1) {
                this.drawCircleOutline(graphics, planetPosition.px(), planetPosition.py(), orbitRadius, 0x3355C8FF);
            }
            if (this.activeMapViewport().intersects(logistics.x(), logistics.y(), 4)) {
                this.drawLogisticsCenter(graphics, logistics.x(), logistics.y());
            }
        }
    }

    private BodyPosition logisticsOrbitPosition(
            PlanetSnapshot planet,
            BodyPosition planetPosition,
            long timeMillis
    ) {
        double angle = timeMillis / 1_000.0D * 1.25D + (planet.name().hashCode() & 0xFFFF) * 0.00037D;
        return planetPosition.orbit(this.logisticsOrbitRadius(), angle);
    }

    /**
     * Display orbit scaled only by the starmap zoom.
     *
     * <p>Do not add a fixed pixel radius here. A fixed offset or minimum clamp
     * makes the logistics orbit stop shrinking while the rest of the system
     * continues to zoom out.</p>
     */
    private double logisticsOrbitRadius() {
        return LOGISTICS_ORBIT_AU * this.localZoom;
    }

    private void drawMiningMegastructure(GuiGraphics graphics, int x, int y, int planetRadius) {
        int radius = Math.max(6, planetRadius + 5);
        this.drawCircleOutline(graphics, x, y, radius - 1, 0x99FFB347);
        this.drawCircleOutline(graphics, x, y, radius, 0xCCFFD75A);
        this.drawCircleOutline(graphics, x, y, radius + 1, 0x99FF8A3D);
    }

    private void drawLogisticsCenter(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 4, y - 4, x + 5, y + 5, 0xFF07111C);
        graphics.fill(x - 3, y - 3, x + 4, y + 4, 0xFF55C8FF);
        graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFFE8FBFF);
    }

    private void renderCargoTransport(
            GuiGraphics graphics,
            StarSystemSnapshot system,
            MapViewport viewport,
            double centerX,
            double centerY,
            long timeMillis
    ) {
        SpaceIndustrySnapshot.CargoTransportSnapshot transport = this.catalog().industry().transport();
        if (!transport.active()) {
            return;
        }
        if (system.solar()) {
            this.renderSolarCargoRocket(graphics, system, viewport, centerX, centerY, timeMillis, transport);
            return;
        }
        StarSystemSnapshot targetSystem = this.transportTargetSystem(transport);
        if (targetSystem == null || targetSystem.serverIndex() != system.serverIndex()) {
            return;
        }
        PlanetSnapshot targetPlanet = this.planetByName(system, transport.targetPlanet());
        if (targetPlanet == null) {
            return;
        }

        double ticks = this.estimatedTransportTicks(transport);
        long outboundTicks = SpaceIndustryData.outboundTicks(transport.durationTicks());
        long returnStartTick = SpaceIndustryData.returnStartTick(transport.durationTicks());
        long returnTicks = Math.max(1L, transport.durationTicks() - returnStartTick);
        long startMillis = timeMillis - (long) (ticks * 50.0D);
        long arrivalMillis = startMillis + outboundTicks * 50L;
        long departureMillis = startMillis + returnStartTick * 50L;
        BodyPosition arrivalPlanet = this.bodyPosition(targetPlanet, centerX, centerY, arrivalMillis);
        BodyPosition arrivalDock = this.logisticsOrbitPosition(targetPlanet, arrivalPlanet, arrivalMillis);
        BodyPosition departurePlanet = this.bodyPosition(targetPlanet, centerX, centerY, departureMillis);
        BodyPosition departureDock = this.logisticsOrbitPosition(targetPlanet, departurePlanet, departureMillis);
        BodyPosition staging = this.interstellarStagingPoint(centerX, centerY, arrivalDock, viewport);

        BodyPosition ship;
        double angle;
        if (transport.cancelled()) {
            double reached = Math.min(1.0D, transport.cancelStartTick() / (double) outboundTicks);
            BodyPosition turnaround = interpolate(staging, arrivalDock, easeOutCubic(reached));
            double returnPhase = (ticks - transport.cancelStartTick())
                    / Math.max(1.0D, transport.cancelReturnTicks());
            ship = interpolate(turnaround, staging, easeInOutCubic(returnPhase));
            angle = direction(turnaround, staging);
        } else if (ticks < outboundTicks) {
            double phase = easeOutCubic(ticks / outboundTicks);
            ship = interpolate(staging, arrivalDock, phase);
            angle = direction(staging, arrivalDock);
        } else if (ticks < returnStartTick) {
            BodyPosition currentPlanet = this.bodyPosition(targetPlanet, centerX, centerY, timeMillis);
            ship = this.logisticsOrbitPosition(targetPlanet, currentPlanet, timeMillis);
            angle = direction(staging, arrivalDock);
            this.drawDockingPulse(graphics, ship.x(), ship.y(), ticks);
        } else {
            double phase = easeInCubic(
                    (ticks - returnStartTick) / returnTicks
            );
            BodyPosition returnStaging = this.interstellarStagingPoint(centerX, centerY, departureDock, viewport);
            ship = interpolate(departureDock, returnStaging, phase);
            angle = direction(departureDock, returnStaging);
            this.drawDottedLine(graphics, departureDock, returnStaging, 0x6655C8FF);
        }
        if (transport.cancelled() || ticks < outboundTicks) {
            this.drawDottedLine(graphics, staging, arrivalDock, 0x6655C8FF);
        }
        if (viewport.contains(ship.x(), ship.y())) {
            this.drawCargoRocket(graphics, ship.x(), ship.y(), angle);
        }
    }

    private void renderSolarCargoRocket(
            GuiGraphics graphics,
            StarSystemSnapshot system,
            MapViewport viewport,
            double centerX,
            double centerY,
            long timeMillis,
            SpaceIndustrySnapshot.CargoTransportSnapshot transport
    ) {
        if (!this.catalog().industry().solarLogisticsInstalled()) {
            return;
        }
        PlanetSnapshot earth = system.planets().stream()
                .filter(planet -> planet.name().equals("earth"))
                .findFirst()
                .orElse(null);
        if (earth == null) {
            return;
        }
        double ticks = this.estimatedTransportTicks(transport);
        long outboundTicks = SpaceIndustryData.outboundTicks(transport.durationTicks());
        long returnStartTick = SpaceIndustryData.returnStartTick(transport.durationTicks());
        long returnTicks = Math.max(1L, transport.durationTicks() - returnStartTick);
        long startMillis = timeMillis - (long) (ticks * 50.0D);
        BodyPosition ship;
        BodyPosition routeStart;
        BodyPosition routeEnd;
        if (transport.cancelled()) {
            BodyPosition earthAtStart = this.bodyPosition(earth, centerX, centerY, startMillis);
            BodyPosition departureDock = this.logisticsOrbitPosition(earth, earthAtStart, startMillis);
            BodyPosition staging = this.interstellarStagingPoint(centerX, centerY, departureDock, viewport);
            double reached = Math.min(1.0D, transport.cancelStartTick() / (double) outboundTicks);
            BodyPosition turnaround = interpolate(departureDock, staging, easeInCubic(reached));
            double returnPhase = (ticks - transport.cancelStartTick())
                    / Math.max(1.0D, transport.cancelReturnTicks());
            routeStart = turnaround;
            routeEnd = departureDock;
            ship = interpolate(routeStart, routeEnd, easeInOutCubic(returnPhase));
        } else if (ticks < outboundTicks) {
            BodyPosition earthAtStart = this.bodyPosition(earth, centerX, centerY, startMillis);
            BodyPosition departureDock = this.logisticsOrbitPosition(earth, earthAtStart, startMillis);
            BodyPosition staging = this.interstellarStagingPoint(centerX, centerY, departureDock, viewport);
            double phase = easeInCubic(ticks / outboundTicks);
            routeStart = departureDock;
            routeEnd = staging;
            ship = interpolate(routeStart, routeEnd, phase);
        } else if (ticks < returnStartTick) {
            return;
        } else {
            long arrivalMillis = startMillis + transport.durationTicks() * 50L;
            BodyPosition earthAtArrival = this.bodyPosition(earth, centerX, centerY, arrivalMillis);
            BodyPosition arrivalDock = this.logisticsOrbitPosition(earth, earthAtArrival, arrivalMillis);
            BodyPosition staging = this.interstellarStagingPoint(centerX, centerY, arrivalDock, viewport);
            double phase = easeOutCubic(
                    (ticks - returnStartTick) / returnTicks
            );
            routeStart = staging;
            routeEnd = arrivalDock;
            ship = interpolate(routeStart, routeEnd, phase);
        }
        this.drawDottedLine(graphics, routeStart, routeEnd, 0x66FFD75A);
        if (viewport.contains(ship.x(), ship.y())) {
            this.drawCargoRocket(graphics, ship.x(), ship.y(), direction(routeStart, routeEnd));
        }
    }

    /** Draws the complete Sol -> target system -> Sol journey on the interstellar overview. */
    private void renderOverviewCargoTransport(GuiGraphics graphics, MapViewport viewport) {
        SpaceIndustrySnapshot.CargoTransportSnapshot transport = this.catalog().industry().transport();
        StarSystemSnapshot target = this.transportTargetSystem(transport);
        if (!transport.active() || target == null) {
            return;
        }
        BodyPosition sol = this.overviewPosition(0.0D, 0.0D, viewport);
        BodyPosition destination = this.overviewPosition(target.mapXLightYears(), target.mapYLightYears(), viewport);
        double ticks = this.estimatedTransportTicks(transport);
        long outboundTicks = SpaceIndustryData.outboundTicks(transport.durationTicks());
        long returnStartTick = SpaceIndustryData.returnStartTick(transport.durationTicks());
        long returnTicks = Math.max(1L, transport.durationTicks() - returnStartTick);
        BodyPosition ship;
        double angle;
        if (transport.cancelled()) {
            double reached = Math.min(1.0D, transport.cancelStartTick() / (double) outboundTicks);
            BodyPosition turnaround = interpolate(sol, destination, easeOutCubic(reached));
            double returnPhase = (ticks - transport.cancelStartTick())
                    / Math.max(1.0D, transport.cancelReturnTicks());
            ship = interpolate(turnaround, sol, easeInOutCubic(returnPhase));
            angle = direction(turnaround, sol);
        } else if (ticks < outboundTicks) {
            ship = interpolate(sol, destination, easeOutCubic(ticks / outboundTicks));
            angle = direction(sol, destination);
        } else if (ticks < returnStartTick) {
            ship = destination;
            angle = direction(sol, destination);
            this.drawDockingPulse(graphics, ship.x(), ship.y(), ticks);
        } else {
            ship = interpolate(destination, sol, easeInOutCubic(
                    (ticks - returnStartTick) / returnTicks
            ));
            angle = direction(destination, sol);
        }
        this.drawDottedLine(graphics, sol, destination, 0x7755C8FF);
        if (viewport.contains(ship.x(), ship.y())) {
            this.drawCargoRocket(graphics, ship.x(), ship.y(), angle);
        }
    }

    private BodyPosition overviewPosition(double xLightYears, double yLightYears, MapViewport viewport) {
        double projectedX = viewport.centerX() + (xLightYears - this.overviewCenterX) * this.overviewZoom;
        double projectedY = viewport.centerY() + (yLightYears - this.overviewCenterY) * this.overviewZoom;
        return new BodyPosition(projectedX, projectedY);
    }

    @Nullable
    private StarSystemSnapshot transportTargetSystem(SpaceIndustrySnapshot.CargoTransportSnapshot transport) {
        if (transport == null) {
            return null;
        }
        for (StarSystemSnapshot system : this.catalog().systems()) {
            if ((!transport.targetSystem().isBlank() && system.name().equals(transport.targetSystem()))
                    || this.planetByName(system, transport.targetPlanet()) != null) {
                return system;
            }
        }
        return null;
    }

    private double estimatedTransportTicks(SpaceIndustrySnapshot.CargoTransportSnapshot transport) {
        double elapsedTicks = Math.max(0L, System.currentTimeMillis() - ClientSpaceCatalog.updatedAtMillis()) / 50.0D;
        return Mth.clamp(
                transport.progressTicks() + Math.min(5.0D, elapsedTicks),
                0.0D,
                transport.completionTick()
        );
    }

    private void drawDockingPulse(GuiGraphics graphics, int x, int y, double ticks) {
        int pulse = 5 + (int) Math.round(Math.sin(ticks * 0.7D) * 1.5D);
        this.drawCircleOutline(graphics, x, y, pulse, 0xAA72FF9D);
    }

    private BodyPosition asteroidPosition(UUID id, double centerX, double centerY, long tick) {
        var orbit = AsteroidOrbit.at(id, tick);
        return new BodyPosition(centerX, centerY).orbit(orbit.radiusAu() * localZoom, orbit.angle());
    }

    private long menuTime() { return minecraft.level == null ? 0 : minecraft.level.getGameTime(); }

    private void renderAsteroids(GuiGraphics graphics, MapViewport viewport, double cx, double cy, long tick) {
        for (var body : menu.asteroids().entries()) {
            var pos = asteroidPosition(body.id(), cx, cy, tick);
            int x = pos.x(), y = pos.y();
            if (!viewport.contains(x, y)) continue;
            if (asteroidButton.visible) {
                mapTargets.add(new AsteroidHit(body.id()), pos, asteroidMode ? 2 : 1, asteroidMode ? 6 : 2);
            }
            boolean selected = asteroidMode && body.id().equals(selectedAsteroid);
            int color = !body.scanned() ? 0xFFFFD486 : body.remaining() == 0 ? 0xFFFF5555 : 0xFF8DF5CD;
            if (asteroidMode) {
                graphics.fill(x - 2, y - 1, x + 3, y + 2, color);
                graphics.fill(x - 1, y - 2, x + 2, y + 3, color);
                if (selected) {
                    drawCircleOutline(graphics, x, y, 6, 0xFF66DCFF);
                    graphics.drawString(font, body.code(), x + 8, y - 4, 0xA6EBFF, false);
                }
            } else graphics.fill(x, y, x + 2, y + 2, color);
        }
    }

    private void renderMiningFlights(GuiGraphics graphics, MapViewport viewport,
                                     double cx, double cy, long timeMillis, long tick) {
        if (menu.flights().isEmpty()) return;
        var berths = new java.util.HashMap<UUID, Integer>();
        long elapsed = Math.clamp(tick - menu.flightSyncTick(), 0L, 10L);
        for (var flight : menu.flights()) {
            var start = AsteroidOrbit.originMetres(flight.origin(), timeMillis / 50.0);
            double scale = localZoom / SpaceTravelTrajectory.AU_METRES;
            var origin = new BodyPosition(cx + start.x * scale, cy + start.z * scale);
            var asteroid = asteroidPosition(flight.target(), cx, cy, tick);
            boolean mining = flight.stage() == Stage.MINING;
            boolean selected = asteroidMode && flight.id().equals(selectedFlight);
            // Berths are a display offset for stationary ships only. Both legs use the same centerline.
            BodyPosition ship;
            if (mining) {
                int berth = berths.merge(flight.target(), 1, Integer::sum) - 1;
                // Keep the right side clear for the asteroid code. Spread ships over successive arcs.
                double angle = Math.PI + switch (berth % 5) {
                    case 1 -> -0.93;
                    case 2 -> 0.93;
                    case 3 -> -1.86;
                    case 4 -> 1.86;
                    default -> 0.0;
                };
                int radius = 16 + (berth / 5) * 16;
                ship = asteroid.orbit(radius, angle);
            } else {
                ship = origin.towards(asteroid, flight.progress(elapsed));
                if (selected && (flight.stage() == Stage.OUTBOUND || flight.stage() == Stage.RETURN)) {
                    viewport.route(graphics, origin, asteroid, 0x996ACCE6);
                }
            }
            if (!viewport.intersects(ship.x(), ship.y(), 9)) continue;
            if (asteroidButton.visible) mapTargets.add(new FlightHit(flight.id()), ship, 5, 7);
            double heading = switch (flight.stage()) {
                case MINING -> ship.heading(asteroid);
                case RETURN -> asteroid.heading(origin);
                case ASCENT -> -Math.PI / 2;
                case LANDING -> Math.PI / 2;
                case OUTBOUND -> origin.heading(asteroid);
            };
            if (selected) drawCircleOutline(graphics, ship.x(), ship.y(), 9, 0xFF63F5D6);
            drawMiningRocket(graphics, ship, heading, mining);
        }
    }

    private void drawMiningRocket(GuiGraphics g, BodyPosition ship, double angle, boolean mining) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(ship.x(), ship.y(), 0);
        pose.mulPose(com.mojang.math.Axis.ZP.rotation((float) angle));
        if (mining) {
            g.fill(7, 0, 12, 1, 0xFF7FFFE1);
        } else {
            g.fill(-8, -1, -4, 1, 0xFFFF903D);
            g.fill(-6, -1, -4, 1, 0xFFFFEB96);
        }
        g.fill(-5, -4, -3, 4, 0xFFD65443);
        g.fill(-3, -3, -1, 3, 0xFFFF8161);
        g.fill(-5, -2, 4, 2, 0xFFE3F2FE);
        g.fill(-5, 1, 4, 2, 0xFF829CB9);
        g.fill(0, -1, 2, 1, 0xFF196C9C);
        g.fill(4, -2, 5, 2, 0xFFFF765E);
        g.fill(5, -1, 7, 1, 0xFFFF765E);
        pose.popPose();
    }

    private void renderSolarRegions(
            GuiGraphics graphics,
            MapViewport viewport,
            double centerX,
            double centerY
    ) {
        this.drawSolarRegion(
                graphics,
                viewport,
                centerX,
                centerY,
                2.1D,
                3.3D,
                150,
                0xB7A178,
                "screen.spaced_core.observatory.asteroid_belt",
                0xA57E201L
        );
        this.drawSolarRegion(
                graphics,
                viewport,
                centerX,
                centerY,
                30.0D,
                50.0D,
                190,
                0x7798B8,
                "screen.spaced_core.observatory.kuiper_belt",
                0x4B17E2L
        );
        this.drawSolarRegion(
                graphics,
                viewport,
                centerX,
                centerY,
                2_000.0D,
                100_000.0D,
                300,
                0x71809E,
                "screen.spaced_core.observatory.oort_cloud",
                0x00A7C10DL
        );
    }

    private void drawSolarRegion(
            GuiGraphics graphics,
            MapViewport viewport,
            double centerX,
            double centerY,
            double innerAu,
            double outerAu,
            int particleCount,
            int rgb,
            String labelKey,
            long seed
    ) {
        double innerPixels = innerAu * this.localZoom;
        double outerPixels = outerAu * this.localZoom;
        if (outerPixels < 1 || !viewport.intersectsBand(centerX, centerY, innerPixels, outerPixels)) {
            return;
        }
        long state = mix64(seed);
        double innerSquared = innerAu * innerAu;
        double outerSquared = outerAu * outerAu;
        for (int index = 0; index < particleCount; index++) {
            state = mix64(state + 0x9E3779B97F4A7C15L + index);
            double angle = unit(state) * Math.PI * 2.0D;
            state = mix64(state);
            double radiusAu = Math.sqrt(innerSquared + unit(state) * (outerSquared - innerSquared));
            int x = OrbitalMap.pixel(centerX + Math.cos(angle) * radiusAu * this.localZoom);
            int y = OrbitalMap.pixel(centerY + Math.sin(angle) * radiusAu * this.localZoom);
            if (viewport.contains(x, y)) {
                int alpha = 80 + (int) Math.round(unit(mix64(state + 17L)) * 100.0D);
                graphics.fill(x, y, x + 1, y + 1, alpha << 24 | rgb);
            }
        }
        double labelRadius = Math.sqrt((innerSquared + outerSquared) * 0.5D) * this.localZoom;
        int labelX = OrbitalMap.pixel(centerX + labelRadius);
        int labelY = OrbitalMap.pixel(centerY) - 5;
        if (viewport.contains(labelX, labelY)) {
            graphics.drawString(this.font, Component.translatable(labelKey), labelX + 3, labelY, rgb, false);
        }
    }

    private void renderMoons(
            GuiGraphics graphics,
            StarSystemSnapshot system,
            PlanetSnapshot planet,
            int planetIndex,
            BodyPosition planetPosition,
            long timeMillis,
            MapViewport viewport,
            int mouseX,
            int mouseY
    ) {
        for (int moonIndex = 0; moonIndex < planet.moons().size(); moonIndex++) {
            MoonSnapshot moon = planet.moons().get(moonIndex);
            double orbitRadius = moon.orbitalDistanceAu() * this.localZoom;
            if (orbitRadius < 8) continue;
            BodyPosition moonParent = this.moonParentPosition(planet, moon, planetPosition, timeMillis);
            this.drawCircleOutline(graphics, moonParent.px(), moonParent.py(), orbitRadius, 0x334D6078);
            BodyPosition moonPosition = this.moonBodyPosition(moon, moonParent, timeMillis);
            int radius = OrbitalMap.bodyRadius(moon.radiusEarths(), this.localZoom, 1);
            if (!viewport.intersects(moonPosition.x(), moonPosition.y(), radius + 2)) continue;
            int reach = Math.max(6, radius + 2);
            this.mapTargets.add(new MoonHit(planetIndex, moonIndex), moonPosition, radius, reach);
            this.drawFilledCircle(graphics, moonPosition.x(), moonPosition.y(), radius, 0xFF000000 | moon.mapColor());
            boolean selected = !asteroidMode && this.selectedBody == SelectedBody.MOON
                    && this.selectedPlanetIndex(system) == planetIndex
                    && this.selectedMoonIndex == moonIndex;
            boolean hovered = distanceSquared(mouseX, mouseY, moonPosition.x(), moonPosition.y())
                    <= (double) reach * reach;
            if (selected || hovered) {
                this.drawCircleOutline(
                        graphics,
                        moonPosition.x(),
                        moonPosition.y(),
                        Math.max(3, radius + 2),
                        selected ? 0xFFB8D8FF : 0xFFFFFFFF
                );
            }
            if (selected || hovered || this.localZoom >= 8_000.0D) {
                graphics.drawString(
                        this.font,
                        this.moonName(system, moon),
                        moonPosition.x() + 5,
                        moonPosition.y() - 4,
                        0xC9D8EA,
                        false
                );
            }
        }
    }

    private BodyPosition bodyPosition(PlanetSnapshot planet, double centerX, double centerY, long timeMillis) {
        BodyPosition offset = this.orbitalOffset(planet, timeMillis);
        return new BodyPosition(centerX + offset.px(), centerY + offset.py());
    }

    private BodyPosition orbitalOffset(PlanetSnapshot planet, long timeMillis) {
        StarSystemSnapshot currentSystem = this.currentSystem();
        SolarSystemCatalog.BinaryOrbit binary = currentSystem != null && currentSystem.solar()
                ? SolarSystemCatalog.binaryOrbit(planet.name())
                : null;
        if (binary != null) {
            BodyPosition pairCenter = this.solarOrbitalOffset(
                    binary.centerDistanceAu(),
                    binary.centerOrbitalSpeedKmPerSecond(),
                    binary.centerOrbitalPhaseRadians(),
                    timeMillis
            );
            double simulatedSeconds = timeMillis / 1_000.0D * SIMULATED_SECONDS_PER_REAL_SECOND;
            double angle = binary.relativePhaseRadians()
                    + simulatedSeconds * binary.relativeAngularVelocityRadiansPerSecond();
            return pairCenter.orbit(binary.bodySemimajorAxisAu() * this.localZoom, angle);
        }
        return this.solarOrbitalOffset(
                planet.orbitalDistanceAu(),
                planet.orbitalSpeedKmPerSecond(),
                planet.orbitalPhaseRadians(),
                timeMillis
        );
    }

    private BodyPosition solarOrbitalOffset(
            double distanceAu,
            double speedKmPerSecond,
            double phaseRadians,
            long timeMillis
    ) {
        double simulatedSeconds = timeMillis / 1_000.0D * SIMULATED_SECONDS_PER_REAL_SECOND;
        double angularVelocity = speedKmPerSecond / Math.max(1.0D, distanceAu * AU_KILOMETERS);
        double angle = phaseRadians + simulatedSeconds * angularVelocity;
        double radius = distanceAu * this.localZoom;
        return new BodyPosition(0, 0).orbit(radius, angle);
    }

    private void renderBinaryOrbit(GuiGraphics graphics, SolarSystemCatalog.BinaryOrbit binary,
                                   double centerX, double centerY, long timeMillis) {
        double radius = binary.bodySemimajorAxisAu() * this.localZoom;
        if (radius <= 1) return;
        BodyPosition offset = this.solarOrbitalOffset(binary.centerDistanceAu(),
                binary.centerOrbitalSpeedKmPerSecond(), binary.centerOrbitalPhaseRadians(), timeMillis);
        this.drawCircleOutline(graphics, centerX + offset.px(), centerY + offset.py(), radius, 0x554F6480);
    }

    /** Follow the moving planet at a fixed screen offset, independent of orbital phase and zoom. */
    private BodyPosition orbitalRenderCenter(StarSystemSnapshot system, MapViewport viewport, long timeMillis) {
        if (this.isPlanetLocked(system)) {
            BodyPosition targetOffset = this.orbitalOffset(system.planets().get(this.lockedPlanetIndex), timeMillis);
            return new BodyPosition(viewport.centerX() + this.trackingOffsetX - targetOffset.px(),
                    viewport.centerY() + this.trackingOffsetY - targetOffset.py());
        }
        return new BodyPosition(
                viewport.centerX() - (this.localCenterXAu * this.localZoom),
                viewport.centerY() - (this.localCenterYAu * this.localZoom)
        );
    }

    private boolean isPlanetLocked(StarSystemSnapshot system) {
        return system != null
                && this.lockedPlanetSystem == system.serverIndex()
                && this.lockedPlanetIndex >= 0
                && this.lockedPlanetIndex < system.planets().size()
                && this.isPlanetVisible(system, this.lockedPlanetIndex);
    }

    private void lockPlanet(StarSystemSnapshot system, int planetIndex) {
        if (system == null || planetIndex < 0 || planetIndex >= system.planets().size()
                || !this.isPlanetVisible(system, planetIndex)) {
            this.clearPlanetLock();
            return;
        }
        this.lockedPlanetSystem = system.serverIndex();
        this.lockedPlanetIndex = planetIndex;
        this.draggingMap = false;
        this.trackingOffsetX = this.trackingOffsetY = 0;
    }

    private void clearPlanetLock() {
        this.lockedPlanetSystem = Integer.MIN_VALUE;
        this.lockedPlanetIndex = -1;
        this.draggingMap = false;
        this.trackingOffsetX = this.trackingOffsetY = 0;
    }

    private void clearSatelliteSelection() {
        this.selectedSatelliteUuid = null;
    }

    private BodyPosition moonBodyPosition(MoonSnapshot moon, BodyPosition parent, long timeMillis) {
        double simulatedSeconds = timeMillis / 1_000.0D * SIMULATED_SECONDS_PER_REAL_SECOND;
        double angularVelocity = moon.orbitalSpeedKmPerSecond()
                / Math.max(1.0D, moon.orbitalDistanceAu() * AU_KILOMETERS);
        double angle = moon.orbitalPhaseRadians() + simulatedSeconds * angularVelocity;
        return parent.orbit(moon.orbitalDistanceAu() * this.localZoom, angle);
    }

    /** Resolves a moon's direct parent, allowing a moon to orbit another moon. */
    private BodyPosition moonParentPosition(
            PlanetSnapshot planet,
            MoonSnapshot moon,
            BodyPosition planetPosition,
            long timeMillis
    ) {
        if (moon.parentPlanet().equals(planet.name())) {
            return planetPosition;
        }
        for (MoonSnapshot candidate : planet.moons()) {
            if (candidate.name().equals(moon.parentPlanet())) {
                return this.moonBodyPosition(candidate, planetPosition, timeMillis);
            }
        }
        return planetPosition;
    }

    private void drawGlow(GuiGraphics graphics, int x, int y, int radius, int rgb, boolean highlighted) {
        int glowRadius = Math.max(3, radius + 3);
        this.drawFilledCircle(graphics, x, y, glowRadius, 0x33000000 | rgb);
        this.drawFilledCircle(graphics, x, y, Math.max(1, radius), 0xFF000000 | rgb);
        if (highlighted) {
            this.drawCircleOutline(graphics, x, y, glowRadius + 2, 0xFFFFFFFF);
        }
    }

    /** Draws a bright flattened accretion disk around an opaque event-horizon shadow. */
    private void drawAccretionDisk(
            GuiGraphics graphics,
            int centerX,
            int centerY,
            int radius,
            boolean highlighted,
            int seed
    ) {
        int safeRadius = Math.max(6, radius);
        int diskHeight = Math.max(2, safeRadius / 3);
        MapViewport view = this.activeMapViewport();
        int first = Math.max(-diskHeight, view.top() - centerY);
        int last = Math.min(diskHeight, view.bottom() - 1 - centerY);
        for (int y = first; y <= last; y++) {
            double normalized = y / (double) diskHeight;
            int halfWidth = Math.max(1, (int) Math.round(safeRadius * Math.sqrt(Math.max(0.0D, 1.0D - normalized * normalized))));
            int color = y == 0
                    ? 0xFFFFE3A0
                    : y < 0 ? 0xE8FF9D35 : 0xD8E45B24;
            graphics.fill(centerX - halfWidth, centerY + y, centerX + halfWidth + 1, centerY + y + 1, color);
        }
        int offset = Math.floorMod(seed, Math.max(2, safeRadius / 2));
        graphics.fill(centerX - safeRadius + offset, centerY - 1, centerX - 1, centerY, 0xFFFFF4C7);
        graphics.fill(centerX + 2, centerY + 1, centerX + safeRadius - offset + 1, centerY + 2, 0xFFFFB347);
        int shadowRadius = Math.max(2, safeRadius / 3);
        this.drawFilledCircle(graphics, centerX, centerY, shadowRadius + 1, 0x99000000);
        this.drawFilledCircle(graphics, centerX, centerY, shadowRadius, 0xFF010207);
        if (highlighted) {
            this.drawCircleOutline(graphics, centerX, centerY, safeRadius + 2, 0xFFFFFFFF);
        }
    }

    private void drawNebula(
            GuiGraphics graphics,
            int centerX,
            int centerY,
            int radius,
            int rgb,
            boolean highlighted,
            int seed
    ) {
        int safeRadius = Math.max(radius, 5);
        long state = mix64(seed ^ 0x5A17D3C9B8426E0FL);
        for (int index = 0; index < 14; index++) {
            state = mix64(state + index * 0x9E3779B97F4A7C15L);
            double angle = unit(state) * Math.PI * 2.0D;
            state = mix64(state);
            double distance = unit(state) * safeRadius * 0.72D;
            state = mix64(state);
            int blobRadius = Math.max(2, (int) Math.round(safeRadius * (0.24D + unit(state) * 0.34D)));
            int x = centerX + (int) Math.round(Math.cos(angle) * distance);
            int y = centerY + (int) Math.round(Math.sin(angle) * distance * 0.72D);
            int alpha = 38 + (int) Math.round(unit(mix64(state + 3L)) * 58.0D);
            this.drawFilledCircle(graphics, x, y, blobRadius, alpha << 24 | rgb);
        }
        this.drawFilledCircle(graphics, centerX, centerY, Math.max(2, safeRadius / 4), 0x66000000 | rgb);
        if (highlighted) {
            this.drawCircleOutline(graphics, centerX, centerY, safeRadius + 3, 0xFFFFFFFF);
        }
    }

    private void drawStarCluster(
            GuiGraphics graphics,
            int centerX,
            int centerY,
            int radius,
            int rgb,
            boolean highlighted,
            int seed
    ) {
        int safeRadius = Math.max(radius, 4);
        long state = mix64(seed ^ 0x6C8E9CF570932BD5L);
        for (int index = 0; index < 26; index++) {
            state = mix64(state + index * 0x9E3779B97F4A7C15L);
            double angle = unit(state) * Math.PI * 2.0D;
            state = mix64(state);
            double distance = Math.sqrt(unit(state)) * safeRadius;
            int x = centerX + (int) Math.round(Math.cos(angle) * distance);
            int y = centerY + (int) Math.round(Math.sin(angle) * distance);
            int color = index % 4 == 0 ? 0xFFFFFFFF : 0xFF000000 | rgb;
            graphics.fill(x, y, x + 1, y + 1, color);
        }
        if (highlighted) {
            this.drawCircleOutline(graphics, centerX, centerY, safeRadius + 2, 0xFFFFFFFF);
        }
    }

    private void drawFilledCircle(GuiGraphics graphics, int x, int y, int radius, int color) {
        this.activeMapViewport().circle(graphics, x, y, radius, color, true);
    }

    private void drawCircleOutline(GuiGraphics graphics, double x, double y, double radius, int color) {
        this.activeMapViewport().circle(graphics, x, y, radius, color, false);
    }

    private void drawDottedLine(GuiGraphics graphics, BodyPosition start, BodyPosition end, int color) {
        this.activeMapViewport().route(graphics, start, end, color);
    }

    private void drawCargoRocket(GuiGraphics graphics, int x, int y, double angle) {
        double noseX = x + Math.cos(angle) * 8.0D;
        double noseY = y + Math.sin(angle) * 8.0D;
        double tailX = x - Math.cos(angle) * 5.0D;
        double tailY = y - Math.sin(angle) * 5.0D;
        double sideX = Math.cos(angle + Math.PI * 0.5D) * 4.0D;
        double sideY = Math.sin(angle + Math.PI * 0.5D) * 4.0D;
        this.drawFilledTriangle(
                graphics,
                noseX,
                noseY,
                tailX + sideX,
                tailY + sideY,
                tailX - sideX,
                tailY - sideY,
                0xFFFFF1A8
        );
        this.drawFilledTriangle(
                graphics,
                x - Math.cos(angle) * 1.0D,
                y - Math.sin(angle) * 1.0D,
                tailX + sideX * 0.55D,
                tailY + sideY * 0.55D,
                tailX - sideX * 0.55D,
                tailY - sideY * 0.55D,
                0xFFFF7A3D
        );
    }

    private void drawFilledTriangle(
            GuiGraphics graphics,
            double ax,
            double ay,
            double bx,
            double by,
            double cx,
            double cy,
            int color
    ) {
        int minX = (int) Math.floor(Math.min(ax, Math.min(bx, cx)));
        int maxX = (int) Math.ceil(Math.max(ax, Math.max(bx, cx)));
        int minY = (int) Math.floor(Math.min(ay, Math.min(by, cy)));
        int maxY = (int) Math.ceil(Math.max(ay, Math.max(by, cy)));
        double area = edge(ax, ay, bx, by, cx, cy);
        if (Math.abs(area) < 0.0001D) {
            return;
        }
        for (int py = minY; py <= maxY; py++) {
            for (int px = minX; px <= maxX; px++) {
                double x = px + 0.5D;
                double y = py + 0.5D;
                double w0 = edge(bx, by, cx, cy, x, y);
                double w1 = edge(cx, cy, ax, ay, x, y);
                double w2 = edge(ax, ay, bx, by, x, y);
                if ((w0 >= 0.0D && w1 >= 0.0D && w2 >= 0.0D)
                        || (w0 <= 0.0D && w1 <= 0.0D && w2 <= 0.0D)) {
                    graphics.fill(px, py, px + 1, py + 1, color);
                }
            }
        }
    }

    private static double edge(double ax, double ay, double bx, double by, double px, double py) {
        return (px - ax) * (by - ay) - (py - ay) * (bx - ax);
    }

    private void drawProgress(GuiGraphics graphics, int progress, int duration) {
        int x = this.leftPos + 8;
        int y = this.topPos + (this.isInfrastructureController() ? 276 : 242);
        int trackWidth = this.isInfrastructureController() ? 504 : 350;
        MultiblockTerminal.progress(graphics, x, y, trackWidth, progress, duration);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(graphics, font, title);
        if (panelEnabled && menu.powerBlocked()) {
            var warning = asteroidText("power", ObservatoryBlockEntity.OPERATING_FE);
            graphics.drawString(font, warning, imageWidth - 8 - font.width(warning), 6, 0xA51C15, false);
        }
        if (!this.panelEnabled) {
            MultiblockTerminal.formation(graphics, font, false);
            return;
        }
        if (!this.isInfrastructureController()) {
            graphics.drawString(
                    this.font,
                    Component.translatable("screen.spaced_core.observatory.linker_slot"),
                    410,
                    26,
                    MultiblockTerminal.TEXT,
                    false
            );
        }
        if (!this.isInfrastructureController()
                && !this.menu.observing()
                && !this.menu.analyzing()
                && !this.menu.mining()) {
            graphics.drawString(
                    this.font,
                    Component.translatable("screen.spaced_core.observatory.inventory"),
                    ObservatoryMenu.PLAYER_INVENTORY_X,
                    ObservatoryMenu.PLAYER_INVENTORY_Y - 13,
                    MultiblockTerminal.TEXT,
                    false
            );
        }
        if (asteroidMode) {
            renderAsteroidDetails(graphics);
            return;
        }
        this.renderDetails(graphics);
        if (stationRows[0].visible && menu.stations() != null) {
            var page = menu.stations();
            graphics.drawString(font, Component.translatable("screen.orionstech.orbit.stations", page.page() + 1,
                    page.pages()), 184, 250, MultiblockTerminal.TEXT, false);
        }
        if (menu.asteroidJob() != 0) {
            graphics.drawString(font, asteroidText(menu.asteroidJob() == 1 ? "searching" : "scanning"), 184, 262, 0x86DFFF, false);
            return;
        }
        if (this.isInfrastructureController()
                || this.menu.analyzing()
                || this.menu.status() == ObservatoryBlockEntity.STATUS_ANALYSIS_COMPLETE
                || this.menu.status() == ObservatoryBlockEntity.STATUS_ANALYSIS_FAILED) {
            this.renderStatus(graphics);
        }
    }

    private void renderAsteroidDetails(GuiGraphics graphics) {
        var flight = currentFlight();
        if (flight != null) {
            int number = menu.flights().indexOf(flight) + 1;
            var name = asteroidText("rocket", number, menu.flights().size());
            graphics.drawString(font, name, 268 - font.width(name) / 2, 265, 0xFFE3F2FE, false);
            String target = flight.target().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            var phase = Component.translatable("screen.orionstech.snet." + flight.stage().name().toLowerCase(Locale.ROOT));
            graphics.drawString(font, Component.literal("#" + target + "  ·  ").append(phase), 184, 282, 0xFF83DAFF, false);
            int progress = (int) Math.round(flight.progress(menuTime() - menu.flightSyncTick()) * 1000);
            if (flight.stage() == Stage.RETURN || flight.stage() == Stage.LANDING) progress = 1000 - progress;
            MultiblockTerminal.progress(graphics, 182, 294, 172, progress, 1000);
        }
        var body = currentAsteroid();
        var list = menu.asteroids().entries();
        int x = 371, y = 53;
        if (managingAsteroids) {
            var types = menu.filters().available();
            graphics.drawString(font, asteroidText("manage_title", types.indexOf(managedType) + 2, types.size() + 1),
                    x, y, 0x83DAFF, false);
            String label = managedType.isEmpty() ? asteroidText("all_types").getString()
                    : Component.translatableWithFallback("screen.orionstech.asteroid.type." + managedType, managedType).getString();
            graphics.drawCenteredString(font, font.plainSubstrByWidth(label, 103), 438, 74, 0xFFDA91);
            graphics.drawString(font, asteroidText("scanned_count", managedCount()), x, 95, 0xFFFFFF, false);
            graphics.drawWordWrap(font, asteroidText("bulk_hint"), x, 132, 136, 0xFFB590);
            graphics.drawWordWrap(font, asteroidText(managedType.isEmpty() ? "select_type" : "pin_hint"),
                    x, 187, 136, 0xCAD9E4);
            return;
        }
        graphics.drawString(font, asteroidText("catalog", list.size(), menu.asteroids().limit()), x, y, 0x83DAFF, false);
        if (body == null) {
            graphics.drawWordWrap(font, asteroidText("empty"), x, y + 22, 134, 0xCEDAE6);
        } else {
            graphics.drawString(font, "#" + body.code() + "   " + (list.indexOf(body) + 1) + "/" + list.size(), x, y + 15, 0xFFFFFF, false);
            if (!body.scanned()) {
                graphics.drawWordWrap(font, asteroidText("unknown"), x, y + 36, 134, 0xFFCE80);
            } else {
                String type = I18n.get("screen.orionstech.asteroid.type." + body.type());
                String size = I18n.get("screen.orionstech.asteroid.size." + body.size());
                if (type.startsWith("screen.")) type = body.type();
                if (size.startsWith("screen.")) size = body.size();
                graphics.drawString(font, font.plainSubstrByWidth(type, 134), x, y + 30, 0xFFDA91, false);
                graphics.drawString(font, font.plainSubstrByWidth(size, 134), x, y + 43, 0xCAD9E4, false);
                double percent = 100.0 * body.remaining() / body.total();
                graphics.drawString(font, body.remaining() == 0 ? asteroidText("depleted").copy().append("  0%")
                        : asteroidText("remaining", String.format(Locale.ROOT, "%.2f%%", percent)),
                        x, y + 58, body.remaining() == 0 ? 0xFF5555 : 0x87F6CC, false);
                graphics.drawString(font, body.remaining() + " / " + body.total(), x, y + 70, 0xB0BBC9, false);
                int columns = body.drops().size() > 10 ? 4 : 2;
                for (int i = 0; i < body.drops().size(); i++) {
                    var drop = body.drops().get(i);
                    int dx = x + i % columns * (columns == 2 ? 69 : 34), dy = y + 84 + i / columns * 18;
                    graphics.renderItem(drop.item().getDefaultInstance(), dx, dy);
                    if (columns == 2) graphics.drawString(font, BigDecimal.valueOf(drop.chance()).stripTrailingZeros().toPlainString() + "%",
                            dx + 18, dy + 4, 0xCFDCE8, false);
                }
            }
        }
        if (menu.asteroidJob() != 0) {
            graphics.drawString(font, asteroidText(menu.asteroidJob() == 1 ? "searching" : "scanning"), 368, 299, 0x86DFFF, false);
        } else if (menu.asteroids().limit() == 0) {
            graphics.drawWordWrap(font, asteroidText("disabled"), 368, 299, 140, 0xFF5555);
        } else if (list.size() >= menu.asteroids().limit()) {
            graphics.drawWordWrap(font, asteroidText("full"), 368, 299, 140, 0xFFBB72);
        }
    }

    private void renderDetails(GuiGraphics graphics) {
        int x = 372;
        int y = 54;
        if (this.isInfrastructureController()) {
            this.renderInfrastructureDetails(graphics, x, y);
            return;
        }
        if (this.focusSystemIndex == OVERVIEW_FOCUS) {
            graphics.drawString(this.font, Component.translatable("screen.spaced_core.observatory.star_map"), x, y, MultiblockTerminal.TEXT, false);
            graphics.drawWordWrap(
                    this.font,
                    Component.translatable("screen.spaced_core.observatory.overview_help"),
                    x,
                    y + 18,
                    132,
                    MultiblockTerminal.TEXT
            );
            graphics.drawString(
                    this.font,
                    Component.translatable("screen.spaced_core.observatory.system_count", this.catalog().systems().size()),
                    x,
                    y + 68,
                    MultiblockTerminal.TEXT,
                    false
            );
            return;
        }
        StarSystemSnapshot system = this.currentSystem();
        if (system == null) {
            return;
        }
        if (this.selectedBody == SelectedBody.STAR) {
            this.renderStarDetails(graphics, system, x, y);
            return;
        }
        PlanetSnapshot planet = this.selectedPlanet(system);
        if (planet == null) {
            return;
        }
        if (this.selectedBody == SelectedBody.MOON) {
            MoonSnapshot moon = this.selectedMoon(planet);
            if (moon != null) {
                this.renderMoonDetails(graphics, system, planet, moon, x, y);
            }
            return;
        }
        ArtificialSatelliteData selectedSatellite = this.selectedSatellite();
        if (!this.renaming) {
            graphics.drawString(
                    this.font,
                    selectedSatellite == null
                            ? this.planetName(system, planet)
                            : Component.literal(this.satelliteDisplayName(selectedSatellite)),
                    x,
                    y,
                    selectedSatellite == null ? 0x63F5A5 : 0xB9F2FF,
                    false
            );
        }
        y += 16;
        if (selectedSatellite != null) {
            this.detailLine(
                    graphics,
                    x,
                    y,
                    "screen.spaced_core.observatory.selected_satellite_data",
                    selectedSatellite.astronomicalRdu()
            );
            y += 14;
        }
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.parent_star", this.systemName(system));
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.planet_type", translatedId("planet_type", planet.planetType()));
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.radius", format(planet.radiusEarths()));
        y += 14;
        this.massLine(graphics, x, y, planet.massKilograms());
        y += 14;
        this.detailLine(
                graphics,
                x,
                y,
                "screen.spaced_core.observatory.distance",
                format(planet.orbitalDistanceAu()),
                format(this.travelSecondsTo(system, planet, null))
        );
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.speed", format(planet.orbitalSpeedKmPerSecond()));
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.gravity", format(planet.gravityMilliG() / 1_000.0D));
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.temperature", planet.temperatureCelsius());
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.oxygen", format(planet.oxygenPermille() / 10.0D));
        long satelliteCount = this.catalog().satellites().stream()
                .filter(satellite -> satellite.systemName().equals(system.name())
                        && satellite.planetName().equals(planet.name()))
                .count();
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.satellite_count", satelliteCount);
        if (this.isCelestialControlTower()) {
            y += 14;
            this.detailLine(
                    graphics,
                    x,
                    y,
                    "screen.spaced_core.space.satellite_data",
                    this.satelliteRduForSelection()
            );
        }
        if (this.hasVisibleOreProfile(system, planet)) {
            y += 16;
            graphics.drawString(
                    this.font,
                    Component.translatable(
                            "screen.spaced_core.observatory.ore_profile",
                            translatedId("ore_profile", planet.oreProfile())
                    ),
                    x,
                    y,
                    0xFFD77A,
                    false
            );
            y += 16;
            graphics.drawString(this.font, Component.translatable(
                    "screen.spaced_core.observatory.minerals",
                    planet.iron(), planet.gold(), planet.titanium(), planet.lithium()
            ), x, y, MultiblockTerminal.TEXT, false);
        }
    }

    private void renderInfrastructureDetails(GuiGraphics graphics, int x, int y) {
        SpaceIndustrySnapshot industry = this.catalog().industry();
        graphics.drawString(this.font, this.title, x, y, MultiblockTerminal.TEXT, false);
        y += 15;
        graphics.drawString(
                this.font,
                Component.translatable(this.menu.structureFormed()
                        ? "screen.spaced_core.space.structure_formed"
                        : "screen.spaced_core.space.structure_not_formed"),
                x,
                y,
                this.menu.structureFormed() ? 0x72FF9D : 0xFF6E6E,
                false
        );
        y += 15;
        StarSystemSnapshot system = this.currentSystem();
        PlanetSnapshot planet = this.selectedPlanet(system);
        if (planet != null && system != null) {
            graphics.drawString(this.font, this.planetName(system, planet), x, y, 0x63F5A5, false);
            y += 14;
            SpaceIndustrySnapshot.MiningSiteSnapshot mining = industry.miningSites().get(planet.name());
            if (mining != null) {
                String remainingPercent = percent(
                        mining.remainingPlanetMassKilograms(), mining.initialPlanetMassKilograms()
                );
                graphics.drawWordWrap(this.font, Component.translatable(
                        "screen.spaced_core.space.mining_status",
                        mining.active() ? "ON" : "OFF",
                        remainingPercent
                ), x, y, 134, 0xFFD77A);
                y += 24;
                graphics.drawWordWrap(this.font, Component.translatable(
                        "screen.spaced_core.space.internal_storage",
                        resourceSummary(mining.storage())
                ), x, y, 134, MultiblockTerminal.TEXT);
                y += 22;
            }
        }
        if (system != null && !system.solar()) {
            SpaceIndustrySnapshot.LogisticsCenterSnapshot logistics = planet == null
                    ? null
                    : industry.logisticsCenters().get(planet.name());
            graphics.drawWordWrap(this.font, Component.translatable(
                    "screen.spaced_core.space.system_storage",
                    logistics == null ? "-" : resourceSummary(logistics.storage())
            ), x, y, 134, MultiblockTerminal.TEXT);
            y += 24;
        }
        graphics.drawWordWrap(this.font, Component.translatable(
                "screen.spaced_core.space.solar_storage",
                industry.solarLogisticsInstalled() ? resourceSummary(industry.solarStorage()) : "-"
        ), x, y, 134, MultiblockTerminal.TEXT);
        y += 24;
        graphics.drawWordWrap(this.font, Component.translatable(
                "screen.spaced_core.space.cargo_status",
                industry.cargoShips() > 0 ? "READY" : "NONE"
        ), x, y, 134, 0x8EC8FF);
        if (industry.transport().active()) {
            y += 24;
            graphics.drawWordWrap(this.font, Component.translatable(
                    "screen.spaced_core.space.transport_progress",
                    resourceDisplayName(industry.transport().resource()),
                    CelestialMass.Unit.TONNE.format(industry.transport().kilograms()),
                    this.transportPhase(industry.transport()),
                    industry.transport().progressTicks(),
                    industry.transport().completionTick()
            ), x, y, 134, 0x72FF9D);
        }
    }

    private Component transportPhase(SpaceIndustrySnapshot.CargoTransportSnapshot transport) {
        String suffix = transport.cancelled()
                ? "cancelled"
                : transport.outbound() ? "outbound" : transport.docked() ? "docked" : "returning";
        return Component.translatable("screen.spaced_core.space.transport_phase." + suffix);
    }

    private void renderStarDetails(GuiGraphics graphics, StarSystemSnapshot system, int x, int y) {
        if (!this.renaming) {
            graphics.drawString(this.font, this.systemName(system), x, y, 0xFFE69A, false);
        }
        y += 16;
        this.detailLine(
                graphics,
                x,
                y,
                "screen.spaced_core.observatory.star_type",
                Component.translatable("star_type.spaced_core." + system.starType().id())
        );
        y += 14;
        this.detailLine(
                graphics,
                x,
                y,
                "screen.spaced_core.observatory.light_year_distance",
                format(system.distanceFromEarthLightYears())
        );
        y += 14;
        this.massLine(graphics, x, y, system.massKilograms());
        y += 17;
        graphics.drawString(
                this.font,
                Component.translatable("screen.spaced_core.observatory.composition"),
                x,
                y,
                0x8EC8FF,
                false
        );
        y += 13;
        for (java.util.Map.Entry<String, Integer> component : system.starComposition().entrySet()) {
            graphics.drawString(
                    this.font,
                    Component.translatable(
                            "screen.spaced_core.observatory.composition_line",
                            Component.translatable("stellar_component.spaced_core." + component.getKey()),
                            component.getValue()
                    ),
                    x,
                    y,
                    MultiblockTerminal.TEXT,
                    false
            );
            y += 12;
        }
    }

    private void renderMoonDetails(
            GuiGraphics graphics,
            StarSystemSnapshot system,
            PlanetSnapshot planet,
            MoonSnapshot moon,
            int x,
            int y
    ) {
        if (!this.renaming) {
            graphics.drawString(this.font, this.moonName(system, moon), x, y, 0xB8D8FF, false);
        }
        y += 16;
        this.detailLine(
                graphics,
                x,
                y,
                "screen.spaced_core.observatory.parent_planet",
                this.moonParentName(system, planet, moon)
        );
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.radius", format(moon.radiusEarths()));
        y += 14;
        this.massLine(graphics, x, y, moon.massKilograms());
        y += 14;
        this.detailLine(
                graphics,
                x,
                y,
                "screen.spaced_core.observatory.distance",
                format(moon.orbitalDistanceAu()),
                format(this.travelSecondsTo(system, planet, moon))
        );
        y += 14;
        this.detailLine(graphics, x, y, "screen.spaced_core.observatory.speed", format(moon.orbitalSpeedKmPerSecond()));
    }

    private double travelSecondsTo(
            StarSystemSnapshot targetSystem,
            PlanetSnapshot targetPlanet,
            @Nullable MoonSnapshot targetMoon
    ) {
        TravelOrigin origin = this.observatoryOrigin();
        if (origin == null) {
            origin = this.earthOrigin();
        }
        boolean sameSystem = origin.systemName().equals(targetSystem.name());
        boolean samePlanet = sameSystem && origin.planetName().equals(targetPlanet.name());
        boolean sameMoon = samePlanet && targetMoon != null
                && origin.moonName() != null
                && origin.moonName().equals(targetMoon.name());
        if (sameMoon || (samePlanet && targetMoon == null && origin.moonName() == null)) {
            return 0.0D;
        }

        double distanceAu;
        if (sameSystem) {
            distanceAu = Math.abs(targetPlanet.orbitalDistanceAu() - origin.orbitalDistanceAu());
        } else {
            StarSystemSnapshot sourceSystem = this.systemNamed(origin.systemName());
            double sourceLightYears = sourceSystem == null ? 0.0D : sourceSystem.distanceFromEarthLightYears();
            double interstellarKilometers = Math.abs(
                    targetSystem.distanceFromEarthLightYears() - sourceLightYears
            ) * KILOMETERS_PER_LIGHT_YEAR;
            distanceAu = interstellarKilometers / AU_KILOMETERS
                    + origin.orbitalDistanceAu()
                    + targetPlanet.orbitalDistanceAu();
        }

        if (targetMoon != null) {
            if (samePlanet && origin.moonName() != null) {
                distanceAu += Math.abs(targetMoon.orbitalDistanceAu() - origin.moonDistanceAu());
            } else {
                distanceAu += targetMoon.orbitalDistanceAu();
            }
        } else if (samePlanet && origin.moonName() != null) {
            distanceAu += origin.moonDistanceAu();
        }
        // Keep distinct bodies at least one Earth–Moon reference distance apart
        // even when their catalog radii share the same orbital distance.
        distanceAu = Math.max(EARTH_MOON_DISTANCE_AU, distanceAu);
        return distanceAu / EARTH_MOON_DISTANCE_AU * EARTH_MOON_TRAVEL_SECONDS;
    }

    @Nullable
    private TravelOrigin observatoryOrigin() {
        if (this.minecraft == null || this.minecraft.level == null) {
            return null;
        }
        ResourceLocation dimension = this.minecraft.level.dimension().location();
        StarSystemSnapshot solar = this.systemNamed("sol");
        if (solar == null) {
            return null;
        }
        PlanetSnapshot earth = solar.planets().stream()
                .filter(planet -> "earth".equals(planet.name()))
                .findFirst()
                .orElse(null);
        if (earth == null) {
            return null;
        }
        if (dimension.equals(Level.OVERWORLD.location())) {
            return new TravelOrigin("sol", earth.name(), earth.orbitalDistanceAu(), null, 0.0D);
        }
        if (dimension.equals(DynamicPlanetDimensionManager.moonDimensionKey().location())) {
            MoonSnapshot moon = earth.moons().stream()
                    .filter(candidate -> "moon".equals(candidate.name()))
                    .findFirst()
                    .orElse(null);
            return moon == null
                    ? new TravelOrigin("sol", earth.name(), earth.orbitalDistanceAu(), "moon", EARTH_MOON_DISTANCE_AU)
                    : new TravelOrigin("sol", earth.name(), earth.orbitalDistanceAu(), moon.name(), moon.orbitalDistanceAu());
        }
        String path = dimension.getPath();
        String prefix = "planet/";
        if (!"orionstech".equals(dimension.getNamespace()) || !path.startsWith(prefix)) {
            return null;
        }
        String safeName = path.substring(prefix.length());
        for (StarSystemSnapshot system : this.catalog().systems()) {
            for (PlanetSnapshot planet : system.planets()) {
                if (safeDimensionName(planet.name()).equals(safeName)) {
                    return new TravelOrigin(
                            system.name(),
                            planet.name(),
                            planet.orbitalDistanceAu(),
                            null,
                            0.0D
                    );
                }
            }
        }
        return null;
    }

    private TravelOrigin earthOrigin() {
        StarSystemSnapshot solar = this.systemNamed("sol");
        PlanetSnapshot earth = solar == null
                ? null
                : solar.planets().stream()
                        .filter(planet -> "earth".equals(planet.name()))
                        .findFirst()
                        .orElse(null);
        return earth == null
                ? new TravelOrigin("sol", "earth", 1.0D, null, 0.0D)
                : new TravelOrigin("sol", earth.name(), earth.orbitalDistanceAu(), null, 0.0D);
    }

    @Nullable
    private StarSystemSnapshot systemNamed(String name) {
        return this.catalog().systems().stream()
                .filter(system -> system.name().equals(name))
                .findFirst()
                .orElse(null);
    }

    private static String safeDimensionName(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
    }

    private record TravelOrigin(
            String systemName,
            String planetName,
            double orbitalDistanceAu,
            @Nullable String moonName,
            double moonDistanceAu
    ) {
    }

    private void detailLine(GuiGraphics graphics, int x, int y, String key, Object... values) {
        graphics.drawString(this.font, Component.translatable(key, values), x, y, MultiblockTerminal.TEXT, false);
    }

    private void massLine(GuiGraphics graphics, int x, int y, java.math.BigInteger massKilograms) {
        graphics.drawString(
                this.font,
                Component.translatable("screen.spaced_core.observatory.mass", this.massUnit.format(massKilograms)),
                x,
                y,
                0xFFD77A,
                false
        );
    }

    private void renderStatus(GuiGraphics graphics) {
        Component text = null;
        int color = 0xFFFFFF;
        if (this.menu.observing()) {
            text = Component.translatable("screen.spaced_core.observatory.observing");
            color = 0x55C8FF;
        } else if (this.menu.analyzing()) {
            text = Component.translatable("screen.spaced_core.observatory.analyzing");
            color = 0x55C8FF;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_ANALYSIS_COMPLETE) {
            text = Component.translatable("screen.spaced_core.observatory.analysis_complete");
            color = 0x72FF9D;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_ANALYSIS_FAILED) {
            text = Component.translatable("screen.spaced_core.observatory.analysis_failed");
            color = 0xFF6E6E;
        } else if (this.menu.mining()) {
            text = Component.translatable("screen.spaced_core.observatory.mining");
            color = 0xFFD75A;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_DISCOVERED) {
            int discoveredIndex = this.menu.lastDiscoveredSystemIndex();
            StarSystemSnapshot discovered = this.catalog().systems().stream()
                    .filter(system -> system.serverIndex() == discoveredIndex)
                    .findFirst()
                    .orElse(null);
            text = Component.translatable(
                    "screen.spaced_core.observatory.discovered",
                    discovered == null
                            ? Component.translatable("screen.spaced_core.observatory.discovered_unknown")
                    : this.systemName(discovered)
            );
            color = 0x72FF9D;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_SOLAR_PLANET_REVEALED) {
            StarSystemSnapshot solar = this.catalog().systems().stream()
                    .filter(StarSystemSnapshot::solar)
                    .findFirst()
                    .orElse(null);
            int revealedIndex = this.lastSolarRevealPlanet >= 0
                    ? this.lastSolarRevealPlanet
                    : this.menu.planetIndex();
            PlanetSnapshot revealed = solar != null
                    && revealedIndex >= 0
                    && revealedIndex < solar.planets().size()
                    && this.isPlanetVisible(solar, revealedIndex)
                    ? solar.planets().get(revealedIndex)
                    : null;
            text = Component.translatable(
                    "screen.spaced_core.observatory.solar_planet_revealed",
                    revealed == null
                            ? Component.translatable("screen.spaced_core.observatory.discovered_unknown")
                            : this.planetName(solar, revealed)
            );
            color = 0x72FF9D;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_ORBIT_ENGRAVED) {
            text = Component.translatable(
                    "screen.spaced_core.observatory.orbit_engraved",
                    this.selectedDisplayName()
            );
            color = 0xC58CFF;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_EXPLORE_FAILED) {
            text = Component.translatable("screen.spaced_core.observatory.explore_failed");
            color = 0xFF6E6E;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_MINED) {
            text = Component.translatable(
                    "screen.spaced_core.observatory.mining_result",
                    this.menu.lastMined(ObservatoryMenu.DATA_LAST_IRON),
                    this.menu.lastMined(ObservatoryMenu.DATA_LAST_GOLD),
                    this.menu.lastMined(ObservatoryMenu.DATA_LAST_TITANIUM),
                    this.menu.lastMined(ObservatoryMenu.DATA_LAST_LITHIUM)
            );
            color = 0x72FF9D;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_BUILD_STARTED) {
            text = Component.translatable("screen.spaced_core.space.status.build_started");
            color = 0x55C8FF;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_BUILD_COMPLETE) {
            text = Component.translatable("screen.spaced_core.space.status.build_complete");
            color = 0x72FF9D;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_BUILD_FAILED) {
            text = Component.translatable("screen.spaced_core.space.status.build_failed");
            color = 0xFF6E6E;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_TRANSPORT_STARTED) {
            text = Component.translatable("screen.spaced_core.space.status.transport_started");
            color = 0x72FF9D;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_ORDER_STARTED) {
            text = Component.translatable("screen.spaced_core.space.status.order_started");
            color = 0x72FF9D;
        } else if (this.menu.status() == ObservatoryBlockEntity.STATUS_TRANSPORT_CANCELLED) {
            text = Component.translatable("screen.spaced_core.space.status.transport_cancelled");
            color = 0xFFD75A;
        }
        if (text != null) {
            graphics.drawCenteredString(
                    this.font, text, this.imageWidth / 2,
                    this.isInfrastructureController() ? 260 : stationRows[0].visible ? 325 : 282,
                    color
            );
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.panelEnabled) return super.mouseClicked(mouseX, mouseY, button);
        if (this.handleOpenDropdownClick(mouseX, mouseY, button)) {
            return true;
        }
        if (!asteroidMode && button == 0 && this.massLineContains(mouseX, mouseY)) {
            this.massUnit = this.massUnit.next();
            return true;
        }
        if (!asteroidMode && button == 0 && this.oreProfileLineContains(mouseX, mouseY)) {
            StarSystemSnapshot system = this.currentSystem();
            PlanetSnapshot planet = this.selectedPlanet(system);
            if (this.minecraft != null && system != null && planet != null) {
                this.minecraft.setScreen(new PlanetOreProfileScreen(
                        this,
                        this.planetName(system, planet),
                        planet.oreVeinProfile()
                ));
            }
            return true;
        }
        if (this.focusSystemIndex == OVERVIEW_FOCUS && button == 0 && this.catalogListContains(mouseX, mouseY)) {
            this.handleCatalogClick(mouseX, mouseY);
            if (this.focusSystemIndex != OVERVIEW_FOCUS) {
                this.armRenameForSelection();
            }
            return true;
        }
        MapViewport inputViewport = this.activeMapViewport();
        if ((button != 0 && button != 1) || !inputViewport.contains(mouseX, mouseY)) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (this.renaming) this.cancelRename();
        this.renameArmed = false;
        this.updateRenameControls();

        // Right click can track a planet even behind a rocket or an asteroid.
        MapHit hit = this.mapTargets.pick(this.focusSystemIndex, inputViewport, mouseX, mouseY,
                target -> button == 0 || !(target instanceof AsteroidHit || target instanceof FlightHit));
        boolean tracking = this.isPlanetLocked(this.currentSystem());
        // At close range a single body can cover the entire map. Allow panning across it.
        if (button == 0 && (hit == null || this.focusSystemIndex != OVERVIEW_FOCUS)) {
            if (this.focusSystemIndex == OVERVIEW_FOCUS) {
                this.beginMapDrag(mouseX, mouseY, this.overviewCenterX, this.overviewCenterY);
            } else {
                this.beginMapDrag(mouseX, mouseY, tracking ? this.trackingOffsetX : this.localCenterXAu,
                        tracking ? this.trackingOffsetY : this.localCenterYAu);
            }
        }
        if (hit != null) this.selectMapTarget(hit, button == 1);
        return true;
    }

    private void selectMapTarget(MapHit hit, boolean toggleLock) {
        StarSystemSnapshot system = this.currentSystem();
        switch (hit) {
            case AsteroidHit asteroid -> {
                if (menu.asteroids().entries().stream().noneMatch(body -> body.id().equals(asteroid.id()))) return;
                asteroidMode = true;
                previousAsteroidCount = menu.asteroids().entries().size();
                selectedAsteroid = asteroid.id();
                selectedFlight = null;
                updateButtons();
                return;
            }
            case FlightHit rocket -> {
                for (Flight flight : menu.flights()) {
                    if (flight.id().equals(rocket.id())) {
                        asteroidMode = true;
                        focusFlight(flight);
                        updateButtons();
                        break;
                    }
                }
                return;
            }
            case SystemHit overview -> this.focusSystem(overview.system());
            case StarHit star -> {
                this.selectedBody = SelectedBody.STAR;
                this.clearSatelliteSelection();
            }
            case SatelliteHit satellite -> {
                var satellites = this.catalog().satellites();
                int index = 0;
                while (index < satellites.size() && !satellites.get(index).uuid().equals(satellite.uuid())) index++;
                if (index == satellites.size()) return;
                this.selectPlanet(system, satellite.planetIndex());
                this.selectedSatelliteUuid = satellite.uuid();
                this.sendButton(ObservatoryMenu.BUTTON_SELECT_SATELLITE_BASE + index);
                this.selectedBody = SelectedBody.PLANET;
                this.selectedMoonIndex = 0;
            }
            case MoonHit moon -> {
                this.selectPlanet(system, moon.planetIndex());
                this.selectedMoonIndex = moon.moonIndex();
                this.sendButton(ObservatoryMenu.BUTTON_SELECT_MOON_BASE + this.selectedMoonIndex);
                this.selectedBody = SelectedBody.MOON;
                if (toggleLock) this.lockPlanet(system, moon.planetIndex());
            }
            case PlanetHit planet -> {
                this.selectPlanet(system, planet.index());
                this.selectedBody = SelectedBody.PLANET;
                this.selectedMoonIndex = 0;
                if (toggleLock) {
                    if (this.isPlanetLocked(system) && this.lockedPlanetIndex == planet.index()) {
                        this.clearPlanetLock();
                    } else {
                        this.lockPlanet(system, planet.index());
                    }
                }
            }
        }
        this.asteroidMode = false;
        this.awaitingDiscovery = false;
        this.updateButtons();
        this.armRenameForSelection();
    }

    private void beginMapDrag(double mouseX, double mouseY, double centerX, double centerY) {
        this.draggingMap = true;
        this.dragStartMouseX = mouseX;
        this.dragStartMouseY = mouseY;
        this.dragStartCenterX = centerX;
        this.dragStartCenterY = centerY;
    }

    private boolean handleOpenDropdownClick(double mouseX, double mouseY, int button) {
        if (button != 0 || !this.anyDropdownOpen()) {
            return false;
        }
        if (this.constructionListOpen) {
            if (this.clickButton(this.constructionSelectorButton, mouseX, mouseY, button)) {
                return true;
            }
            for (Button option : this.constructionOptionButtons) {
                if (this.clickButton(option, mouseX, mouseY, button)) {
                    return true;
                }
            }
        }
        if (this.resourceListOpen) {
            if (this.clickButton(this.resourceButton, mouseX, mouseY, button)) {
                return true;
            }
            for (Button option : this.resourceOptionButtons) {
                if (this.clickButton(option, mouseX, mouseY, button)) {
                    return true;
                }
            }
        }
        if (this.deliveryListOpen) {
            if (this.clickButton(this.deliverySelectorButton, mouseX, mouseY, button)) {
                return true;
            }
            for (Button option : this.deliveryOptionButtons) {
                if (this.clickButton(option, mouseX, mouseY, button)) {
                    return true;
                }
            }
        }
        this.closeDropdowns();
        return true;
    }

    private boolean clickButton(Button clickedButton, double mouseX, double mouseY, int button) {
        return clickedButton != null
                && clickedButton.visible
                && clickedButton.active
                && clickedButton.mouseClicked(mouseX, mouseY, button);
    }

    private boolean anyDropdownOpen() {
        return this.constructionListOpen || this.resourceListOpen || this.deliveryListOpen;
    }

    private void closeDropdowns() {
        this.constructionListOpen = false;
        this.resourceListOpen = false;
        this.deliveryListOpen = false;
        this.updateInfrastructureButtons();
    }

    private boolean massLineContains(double mouseX, double mouseY) {
        if (this.focusSystemIndex == OVERVIEW_FOCUS || this.currentSystem() == null) {
            return false;
        }
        int relativeY = this.selectedBody == SelectedBody.PLANET ? 112 : 98;
        int left = this.leftPos + 370;
        int top = this.topPos + relativeY;
        return mouseX >= left && mouseX < this.leftPos + this.imageWidth - 8
                && mouseY >= top && mouseY < top + 12;
    }

    private boolean oreProfileLineContains(double mouseX, double mouseY) {
        if (this.focusSystemIndex == OVERVIEW_FOCUS
                || this.selectedBody != SelectedBody.PLANET
                || !this.hasVisibleOreProfile(this.currentSystem(), this.selectedPlanet(this.currentSystem()))) {
            return false;
        }
        int left = this.leftPos + 370;
        int top = this.topPos + 198;
        return mouseX >= left && mouseX < this.leftPos + this.imageWidth - 8
                && mouseY >= top && mouseY < top + 12;
    }

    private boolean hasVisibleOreProfile(StarSystemSnapshot system, PlanetSnapshot planet) {
        return system != null
                && planet != null
                && !system.solar()
                && system.fixedCatalogId().isBlank()
                && !planet.planetType().equals("orionstech:gas_giant");
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!this.panelEnabled) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        if (button == 0 && this.draggingCatalogScrollbar) {
            this.updateCatalogScrollFromMouse(mouseY);
            return true;
        }
        if (button == 0 && this.draggingMap) {
            if (this.focusSystemIndex == OVERVIEW_FOCUS) {
                this.overviewCenterX = this.dragStartCenterX - (mouseX - this.dragStartMouseX) / this.overviewZoom;
                this.overviewCenterY = this.dragStartCenterY - (mouseY - this.dragStartMouseY) / this.overviewZoom;
            } else if (this.isPlanetLocked(this.currentSystem())) {
                this.trackingOffsetX = (int) Math.round(this.dragStartCenterX + mouseX - this.dragStartMouseX);
                this.trackingOffsetY = (int) Math.round(this.dragStartCenterY + mouseY - this.dragStartMouseY);
            } else {
                this.localCenterXAu = this.dragStartCenterX - (mouseX - this.dragStartMouseX) / this.localZoom;
                this.localCenterYAu = this.dragStartCenterY - (mouseY - this.dragStartMouseY) / this.localZoom;
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    private void armRenameForSelection() {
        this.renameArmed = this.canRenameSelection();
        this.updateRenameControls();
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.draggingCatalogScrollbar) {
            this.draggingCatalogScrollbar = false;
            return true;
        }
        if (button == 0 && this.draggingMap) {
            this.draggingMap = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!this.panelEnabled) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        if (this.resourceListOpen && this.resourceDropdownContains(mouseX, mouseY)) {
            List<String> resources = this.availableIndustryResources();
            int maxScroll = Math.max(0, resources.size() - RESOURCE_DROPDOWN_ROWS);
            if (scrollY > 0.0D) {
                this.resourceListScroll = Mth.clamp(this.resourceListScroll - 1, 0, maxScroll);
            } else if (scrollY < 0.0D) {
                this.resourceListScroll = Mth.clamp(this.resourceListScroll + 1, 0, maxScroll);
            }
            this.updateInfrastructureButtons();
            return true;
        }
        if (this.focusSystemIndex == OVERVIEW_FOCUS && this.catalogListContains(mouseX, mouseY)) {
            if (scrollY > 0.0D) {
                this.scrollCatalog(-1);
            } else if (scrollY < 0.0D) {
                this.scrollCatalog(1);
            }
            return true;
        }
        if (this.activeMapViewport().contains(mouseX, mouseY)) {
            if (scrollY > 0.0D) {
                this.zoomIn();
            } else if (scrollY < 0.0D) {
                this.zoomOut();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean resourceDropdownContains(double mouseX, double mouseY) {
        int left = this.leftPos + 8;
        int right = left + 180;
        int bottom = this.topPos + 298;
        int top = bottom - RESOURCE_DROPDOWN_ROWS * 18;
        return mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom + 18;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.renaming) {
            if (keyCode == 257 || keyCode == 335) {
                this.submitRename();
                return true;
            }
            if (keyCode == 256) {
                this.cancelRename();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void zoomIn() {
        if (this.focusSystemIndex == OVERVIEW_FOCUS) {
            this.overviewZoom = Math.min(MAX_OVERVIEW_ZOOM, this.overviewZoom * 1.5D);
        } else {
            this.localZoom = Math.min(MAX_LOCAL_ZOOM, this.localZoom * 1.5D);
        }
    }

    private void zoomOut() {
        if (this.focusSystemIndex == OVERVIEW_FOCUS) {
            this.overviewZoom = Math.max(MIN_OVERVIEW_ZOOM, this.overviewZoom / 1.5D);
            return;
        }
        StarSystemSnapshot system = this.currentSystem();
        double minimumZoom = system != null && system.solar() ? MIN_SOLAR_LOCAL_ZOOM : MIN_LOCAL_ZOOM;
        this.localZoom /= 1.5D;
        if (this.localZoom < minimumZoom) {
            if (system != null && system.solar()) {
                this.localZoom = MIN_SOLAR_LOCAL_ZOOM;
                return;
            }
            this.focusSystemIndex = OVERVIEW_FOCUS;
            this.clearPlanetLock();
            if (system != null) {
                this.overviewReturnSystem = system.serverIndex();
                this.overviewCenterX = system.mapXLightYears();
                this.overviewCenterY = system.mapYLightYears();
            }
            this.localCenterXAu = 0.0D;
            this.localCenterYAu = 0.0D;
            this.localZoom = minimumZoom;
        }
    }

    private void selectPlanet(StarSystemSnapshot system, int planetIndex) {
        if (system == null || planetIndex < 0 || planetIndex >= system.planets().size()
                || !this.isPlanetVisible(system, planetIndex)) {
            return;
        }
        this.clearSatelliteSelection();
        if (system.solar()) {
            this.selectedSolarPlanet = planetIndex;
        } else {
            this.locallySelectedSystem = this.focusSystemIndex;
            this.locallySelectedPlanet = planetIndex;
        }
        this.sendButton(ObservatoryMenu.BUTTON_SELECT_PLANET_BASE + planetIndex);
    }

    private int selectedPlanetIndex(StarSystemSnapshot system) {
        if (system == null) {
            return -1;
        }
        if (system.solar()) {
            int selection = Mth.clamp(this.selectedSolarPlanet, 0, Math.max(0, system.planets().size() - 1));
            return this.isPlanetVisible(system, selection) ? selection : SolarSystemCatalog.EARTH_INDEX;
        }
        int selection = this.locallySelectedSystem == system.serverIndex()
                ? this.locallySelectedPlanet
                : this.menu.planetIndex();
        return Mth.clamp(selection, 0, Math.max(0, system.planets().size() - 1));
    }

    private PlanetSnapshot selectedPlanet(StarSystemSnapshot system) {
        if (system == null || system.planets().isEmpty()) {
            return null;
        }
        return system.planets().get(this.selectedPlanetIndex(system));
    }

    private MoonSnapshot selectedMoon(PlanetSnapshot planet) {
        if (planet == null || planet.moons().isEmpty()) {
            return null;
        }
        int index = Mth.clamp(this.selectedMoonIndex, 0, planet.moons().size() - 1);
        return planet.moons().get(index);
    }

    private StarSystemSnapshot currentSystem() {
        if (this.focusSystemIndex == SOLAR_FOCUS) {
            return this.catalog().systems().stream().filter(StarSystemSnapshot::solar).findFirst().orElse(null);
        }
        if (this.focusSystemIndex < 0) {
            return null;
        }
        return this.catalog().systems().stream()
                .filter(system -> system.serverIndex() == this.focusSystemIndex)
                .findFirst()
                .orElse(null);
    }

    private SpaceCatalogSnapshot catalog() {
        return ClientSpaceCatalog.get();
    }

    @Nullable
    private ArtificialSatelliteData selectedSatellite() {
        if (this.selectedSatelliteUuid == null) {
            return null;
        }
        return this.catalog().satellites().stream()
                .filter(satellite -> satellite.uuid().equals(this.selectedSatelliteUuid))
                .findFirst()
                .orElse(null);
    }

    private boolean hasUnrevealedSolarPlanet() {
        StarSystemSnapshot solar = this.catalog().systems().stream()
                .filter(StarSystemSnapshot::solar)
                .findFirst()
                .orElse(null);
        if (solar == null) {
            return false;
        }
        for (int index = 0; index < solar.planets().size(); index++) {
            if (!this.isPlanetVisible(solar, index)) {
                return true;
            }
        }
        return false;
    }

    private boolean isPlanetVisible(@Nullable StarSystemSnapshot system, int planetIndex) {
        return system != null
                && (!system.solar() || this.catalog().isSolarPlanetRevealed(planetIndex));
    }

    private Component systemName(StarSystemSnapshot system) {
        if (system.solar()) {
            return Component.translatable("space.spaced_core.sun");
        }
        if (!system.fixedCatalogId().isBlank()) {
            return Component.translatable("space.spaced_core.fixed." + system.fixedCatalogId());
        }
        if (!system.customName().isBlank()) {
            return Component.literal(system.customName());
        }
        return Component.literal(SpaceNameFormatter.displaySystemName(system.name()));
    }

    private Component planetName(StarSystemSnapshot system, PlanetSnapshot planet) {
        if (system.solar()) {
            return Component.translatable("space.spaced_core." + planet.name());
        }
        if (!system.fixedCatalogId().isBlank()) {
            return Component.literal(planet.name());
        }
        return Component.literal(planet.customName().isBlank()
                ? SpaceNameFormatter.displayPlanetName(planet.name())
                : planet.customName());
    }

    private Component moonName(StarSystemSnapshot system, MoonSnapshot moon) {
        if (system.solar()) {
            return Component.translatable("space.spaced_core." + moon.name());
        }
        if (!system.fixedCatalogId().isBlank()) {
            return Component.literal(moon.name());
        }
        return Component.literal(moon.customName().isBlank() ? moon.name() : moon.customName());
    }

    private Component moonParentName(StarSystemSnapshot system, PlanetSnapshot planet, MoonSnapshot moon) {
        if (moon.parentPlanet().equals(planet.name())) {
            return this.planetName(system, planet);
        }
        return planet.moons().stream()
                .filter(candidate -> candidate.name().equals(moon.parentPlanet()))
                .findFirst()
                .map(candidate -> this.moonName(system, candidate))
                .orElse(this.planetName(system, planet));
    }

    private MapViewport mapViewport() {
        return new MapViewport(this.leftPos + 8, this.topPos + 46, this.leftPos + 358, this.topPos + 242);
    }

    private MapViewport overviewMapViewport() {
        MapViewport full = this.mapViewport();
        int listWidth = this.catalogCollapsed ? CATALOG_COLLAPSED_WIDTH : CATALOG_LIST_WIDTH;
        return new MapViewport(full.left() + listWidth + 2, full.top(), full.right(), full.bottom());
    }

    private MapViewport activeMapViewport() {
        return this.focusSystemIndex == OVERVIEW_FOCUS ? this.overviewMapViewport() : this.mapViewport();
    }

    @Nullable
    private PlanetSnapshot planetByName(StarSystemSnapshot system, String planetName) {
        if (system == null || planetName == null || planetName.isBlank()) {
            return null;
        }
        for (PlanetSnapshot planet : system.planets()) {
            if (planet.name().equals(planetName)) {
                return planet;
            }
        }
        return null;
    }

    private static BodyPosition interstellarStagingPoint(
            double centerX,
            double centerY,
            BodyPosition target,
            MapViewport viewport
    ) {
        double dx = target.px() - centerX;
        double dy = target.py() - centerY;
        double length = Math.max(1.0D, Math.hypot(dx, dy));
        // The staging point must remain outside the planet at every zoom level.
        // A fixed screen-space distance can fall inside a highly magnified orbit,
        // which makes an arriving rocket point and travel in the opposite direction.
        double distance = Math.max(
                Math.max(viewport.width(), viewport.height()) * 0.62D,
                length + 32.0D
        );
        return new BodyPosition(
                centerX + (dx / length * distance),
                centerY + (dy / length * distance)
        );
    }

    private static BodyPosition interpolate(BodyPosition start, BodyPosition end, double amount) {
        return start.towards(end, amount);
    }

    private static double direction(BodyPosition start, BodyPosition end) {
        return start.heading(end);
    }

    /** Fast launch followed by progressively stronger braking near the destination. */
    private static double easeOutCubic(double amount) {
        double t = Mth.clamp(amount, 0.0D, 1.0D);
        double inverse = 1.0D - t;
        return 1.0D - inverse * inverse * inverse;
    }

    private static double easeInCubic(double amount) {
        double t = Mth.clamp(amount, 0.0D, 1.0D);
        return t * t * t;
    }

    private static double easeInOutCubic(double amount) {
        double t = Mth.clamp(amount, 0.0D, 1.0D);
        return t < 0.5D
                ? 4.0D * t * t * t
                : 1.0D - Math.pow(-2.0D * t + 2.0D, 3.0D) / 2.0D;
    }

    private static double distanceSquared(double x1, double y1, double x2, double y2) {
        double x = x1 - x2;
        double y = y1 - y2;
        return x * x + y * y;
    }

    private static String format(double value) {
        if (Math.abs(value) >= 100.0D) {
            return String.format(Locale.ROOT, "%.0f", value);
        }
        if (Math.abs(value) >= 10.0D) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.3f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double unit(long value) {
        return (value >>> 11) * 0x1.0p-53;
    }

    /** Draws the same three-layer slot border used by the rocket inventory. */
    private static void drawSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF0B0D11);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF505761);
        graphics.fill(x + 2, y + 2, x + 16, y + 16, 0xFF1B1F26);
    }

    private static Component translatedId(String category, String id) {
        int separator = id == null ? -1 : id.indexOf(':');
        String namespace = separator >= 0 ? id.substring(0, separator) : "orionstech";
        String path = separator >= 0 ? id.substring(separator + 1) : id;
        if (path == null || path.isBlank()) {
            return Component.literal("unknown");
        }
        return Component.translatable(category + "." + namespace + "." + path);
    }

    private boolean isInfrastructureController() {
        return this.isSpaceCenter() || this.isGroundLogistics();
    }

    private boolean isCelestialControlTower() {
        return this.menu.controllerKind() == ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER.ordinal();
    }

    private long satelliteRduForSelection() {
        StarSystemSnapshot system = this.currentSystem();
        PlanetSnapshot planet = this.selectedPlanet(system);
        if (system == null || planet == null) {
            return 0L;
        }
        return this.catalog().satellites().stream()
                .filter(satellite -> satellite.systemName().equals(system.name())
                        && satellite.planetName().equals(planet.name()))
                .mapToLong(ArtificialSatelliteData::astronomicalRdu)
                .reduce(0L, (left, right) -> Long.MAX_VALUE - left < right ? Long.MAX_VALUE : left + right);
    }

    private boolean isSpaceCenter() {
        return this.menu.controllerKind() == ObservatoryBlock.Kind.SPACE_CENTER.ordinal();
    }

    private boolean isGroundLogistics() {
        return this.menu.controllerKind() == ObservatoryBlock.Kind.GROUND_LOGISTICS.ordinal();
    }

    private List<String> availableIndustryResources() {
        Map<String, BigInteger> contents;
        if (this.isGroundLogistics()) {
            contents = this.catalog().industry().solarStorage();
        } else {
            StarSystemSnapshot system = this.currentSystem();
            PlanetSnapshot planet = this.selectedPlanet(system);
            SpaceIndustrySnapshot.LogisticsCenterSnapshot logistics = planet == null
                    ? null
                    : this.catalog().industry().logisticsCenters().get(planet.name());
            contents = logistics == null ? Map.of() : logistics.storage();
        }
        return contents.entrySet().stream()
                .filter(entry -> entry.getValue().signum() > 0)
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
    }

    private BigInteger selectedIndustryAmount() {
        int mode = Math.floorMod(this.menu.selectedAmountMode(), 3);
        if (this.isGroundLogistics()) {
            return switch (mode) {
                case 0 -> BigInteger.valueOf(64L);
                case 1 -> BigInteger.valueOf(1_000L);
                default -> BigInteger.valueOf(1_000_000L);
            };
        }
        return switch (mode) {
            case 0 -> BigInteger.valueOf(1_000_000L);
            case 1 -> BigInteger.valueOf(1_000_000_000L);
            default -> SpaceIndustryData.CARGO_SHIP_CAPACITY_KILOGRAMS;
        };
    }

    private static String resourceSummary(Map<String, BigInteger> contents) {
        if (contents == null || contents.isEmpty()) {
            return "-";
        }
        return contents.entrySet().stream()
                .filter(entry -> entry.getValue().signum() > 0)
                .sorted(Map.Entry.<String, BigInteger>comparingByValue().reversed())
                .limit(3)
                .map(entry -> resourceDisplayName(entry.getKey()) + " "
                        + CelestialMass.Unit.TONNE.format(entry.getValue()))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String resourceDisplayName(String resource) {
        String key = "material.spaced_core." + resource;
        return I18n.exists(key) ? I18n.get(key) : resource;
    }

    private static String percent(BigInteger remaining, BigInteger initial) {
        if (initial == null || initial.signum() <= 0) {
            return "0";
        }
        return new BigDecimal(CelestialMass.sanitize(remaining))
                .multiply(BigDecimal.valueOf(100L))
                .divide(new BigDecimal(initial), 2, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!this.panelEnabled) {
            this.renderTooltip(graphics, mouseX, mouseY);
            return;
        }
        this.renderDropdownOverlays(graphics, mouseX, mouseY, partialTick);
        var body = asteroidMode && !managingAsteroids ? currentAsteroid() : null;
        if (body != null && body.scanned()) {
            int columns = body.drops().size() > 10 ? 4 : 2;
            for (int i = 0; i < body.drops().size(); i++) {
                if (isHovering(371 + i % columns * (columns == 2 ? 69 : 34), 137 + i / columns * 18,
                        columns == 2 ? 64 : 16, 16, mouseX, mouseY)) {
                    var drop = body.drops().get(i);
                    graphics.renderTooltip(font, drop.item().getName(drop.item().getDefaultInstance()).copy()
                            .append(" ×" + drop.count() + "  " + BigDecimal.valueOf(drop.chance()).stripTrailingZeros().toPlainString() + "%"), mouseX, mouseY);
                }
            }
        }
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    private void renderDropdownOverlays(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!this.anyDropdownOpen()) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);
        if (this.constructionListOpen) {
            this.renderButtonsOnTop(graphics, mouseX, mouseY, partialTick, this.constructionOptionButtons);
        }
        if (this.resourceListOpen) {
            this.renderButtonsOnTop(graphics, mouseX, mouseY, partialTick, this.resourceOptionButtons);
        }
        if (this.deliveryListOpen) {
            this.renderButtonsOnTop(graphics, mouseX, mouseY, partialTick, this.deliveryOptionButtons);
        }
        graphics.pose().popPose();
    }

    private void renderButtonsOnTop(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            List<Button> buttons
    ) {
        for (Button button : buttons) {
            if (button.visible) {
                button.render(graphics, mouseX, mouseY, partialTick);
            }
        }
    }

    private sealed interface MapHit {}
    private record SystemHit(StarSystemSnapshot system) implements MapHit {}
    private record StarHit() implements MapHit {}
    private record PlanetHit(int index) implements MapHit {}
    private record MoonHit(int planetIndex, int moonIndex) implements MapHit {}
    private record SatelliteHit(UUID uuid, int planetIndex) implements MapHit {}
    private record AsteroidHit(UUID id) implements MapHit {}
    private record FlightHit(UUID id) implements MapHit {}

    private enum SelectedBody {
        STAR,
        PLANET,
        MOON
    }
}
