package dev.spacedcore.rocket;

import dev.spacedcore.block.RocketLoaderBlock;
import dev.spacedcore.registry.NFContent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

public final class RocketFacilityMenu extends AbstractContainerMenu {
    private static final int DATA_COUNT = 21;
    private java.util.UUID displayedFlight;
    private final RocketFacilityBlockEntity facility;
    private final ContainerData data;

    public RocketFacilityMenu(int id, Inventory inventory) { this(id, inventory, null); }
    public RocketFacilityMenu(int id, Inventory inventory, RocketFacilityBlockEntity facility) {
        super(NFContent.ROCKET_FACILITY_MENU.get(), id);
        this.facility = facility;
        data = facility == null ? new SimpleContainerData(DATA_COUNT) : new ContainerData() {
            @Override public int get(int index) {
                RocketStructure.Scan scan = facility.scan();
                return switch (index) {
                    case 0 -> facility.loader() ? 1 : 0;
                    case 1 -> facility.status().ordinal();
                    case 2 -> facility.storedFuel() & 0xFFFF;
                    case 3 -> facility.storedFuel() >>> 16;
                    case 4 -> scan == null ? 0 : scan.parts().size();
                    case 5 -> scan == null ? 0 : scan.engines();
                    case 6 -> scan == null ? 0 : scan.computers();
                    case 7 -> scan == null ? 0 : scan.tanks();
                    case 8 -> scan == null ? 0 : scan.seats();
                    case 9 -> scan == null || scan.pad() == null ? 0 : scan.pad().maxX() - scan.pad().minX() + 1;
                    case 10 -> scan == null || scan.pad() == null ? 0 : scan.pad().maxZ() - scan.pad().minZ() + 1;
                    case 11 -> scan == null ? 0 : scan.height();
                    case 12 -> facility.loading() ? 1 : 0;
                    case 13 -> facility.fluidLoader() ? 1 : 0;
                    case 14 -> {
                        var flight = facility.activeFlight();
                        yield flight == null ? 0 : flight.satelliteInstallationSecondsRemaining();
                    }
                    case 15 -> {
                        var flight = facility.activeFlight();
                        var stage = flight == null ? null : flight.miningStage();
                        yield stage == null ? 0 : stage.ordinal() + 1;
                    }
                    case 16 -> {
                        var flight = facility.activeFlight();
                        yield flight == null ? 0 : flight.miningStageSeconds();
                    }
                    case 17, 18 -> {
                        var flight = facility.activeFlight();
                        yield flight == null ? 0 : (flight.miningTargetCode() >>> ((index - 17) * 16)) & 0xFFFF;
                    }
                    case 20 -> facility.pausedRocket() != null ? 1 : 0;
                    case 19 -> {
                        var flight = facility.activeFlight();
                        yield flight == null ? 0 : flight.miningDrills();
                    }
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_COUNT; }
        };
        addDataSlots(data);
    }
    public int value(int index) { return data.get(index); }
    public boolean loader() { return value(0) == 1; }
    public String stationName() { return facility == null ? "" : facility.stationName(); }
    public boolean setStationName(String name) {
        return facility != null && !facility.loader() && facility.setStationName(name);
    }
    public boolean loading() { return value(12) == 1; }
    public boolean fluidLoader() { return value(13) == 1; }
    public int satelliteInstallationSecondsRemaining() { return Math.max(0, value(14)); }
    public AsteroidMission.Stage miningStage() {
        int index = value(15) - 1;
        return index < 0 || index >= AsteroidMission.Stage.values().length ? null : AsteroidMission.Stage.values()[index];
    }
    public int miningStageSeconds() { return value(16); }
    public String miningTargetCode() {
        return String.format(java.util.Locale.ROOT, "%08X", (value(17) & 0xFFFF) | (value(18) << 16));
    }
    public boolean dispatchPaused() { return value(20) == 1; }
    public int miningDrills() { return value(19); }
    public int fuel() { return (value(2) & 0xFFFF) | (value(3) & 0xFFFF) << 16; }
    public RocketStructure.Status status() { return RocketStructure.Status.values()[Math.clamp(value(1), 0, RocketStructure.Status.values().length - 1)]; }
    @Override
    public void broadcastChanges() {
        if (facility != null) {
            facility.refreshMenu();
            var rocket = facility.activeFlight();
            var flight = rocket == null ? null : rocket.miningFlight();
            displayedFlight = flight == null ? null : flight.id();
        }
        super.broadcastChanges();
    }
    @Override
    public boolean stillValid(Player player) {
        return facility == null || !facility.isRemoved() && player.distanceToSqr(facility.getBlockPos().getCenter()) <= 64;
    }
    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (facility == null || !stillValid(player)) return false;
        if (id == 2 && !facility.loader() && displayedFlight != null) {
            var rocket = facility.activeFlight();
            if (rocket == null || !rocket.recallMining(displayedFlight)) return false;
            broadcastChanges();
            return true;
        }
        if (id == 3 && !facility.loader()) {
            var rocket = facility.pausedRocket();
            if (rocket == null) return false;
            rocket.resumeDispatch();
            broadcastChanges();
            return true;
        }
        if (id == 0 && !facility.loader()) {
            facility.assemble();
            broadcastChanges();
            return true;
        }
        if (id == 1 && facility.loader()) {
            return facility.toggleLoadingMode();
        }
        return false;
    }
}
