package dev.spacedcore.rocket;

import dev.spacedcore.registry.NFContent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

public final class RocketFacilityMenu extends AbstractContainerMenu {
    private static final int DATA_COUNT = 24;
    private java.util.UUID displayedFlight;
    private int trafficPage;
    private long trafficAt = Long.MIN_VALUE;
    private dev.spacedcore.network.RocketTrafficPayload traffic;
    public dev.spacedcore.network.RocketTrafficPayload traffic() { return traffic; }
    public void receiveTraffic(dev.spacedcore.network.RocketTrafficPayload value) { traffic = value; }
    private void sendTraffic(Player player) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer server) || facility == null || facility.loader()) return;
        var scan = facility.scan();
        var rows = scan == null || scan.pad() == null ? java.util.List.<FreightTraffic.Row>of()
                : FreightTraffic.at(server.getServer(), net.minecraft.core.GlobalPos.of(facility.getLevel().dimension(), scan.pad().center()));
        int pages = Math.max(1, (rows.size() + dev.spacedcore.network.RocketTrafficPayload.PAGE_SIZE - 1) / dev.spacedcore.network.RocketTrafficPayload.PAGE_SIZE);
        trafficPage = Math.clamp(trafficPage, 0, pages - 1);
        int from = trafficPage * dev.spacedcore.network.RocketTrafficPayload.PAGE_SIZE;
        var next = new dev.spacedcore.network.RocketTrafficPayload(containerId, trafficPage, pages, rows.size(),
                java.util.List.copyOf(rows.subList(from, Math.min(rows.size(), from + dev.spacedcore.network.RocketTrafficPayload.PAGE_SIZE))));
        if (!next.equals(traffic)) { traffic = next; net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(server, next); }
    }
    private final Player viewer;
    private final RocketFacilityBlockEntity facility;
    private final ContainerData data;

    public RocketFacilityMenu(int id, Inventory inventory) { this(id, inventory, null); }
    public RocketFacilityMenu(int id, Inventory inventory, RocketFacilityBlockEntity facility) {
        super(NFContent.ROCKET_FACILITY_MENU.get(), id);
        this.facility = facility;
        this.viewer = inventory.player;
        data = facility == null ? new SimpleContainerData(DATA_COUNT) : new ContainerData() {
            @Override public int get(int index) {
                RocketStructure.Scan scan = facility.scan();
                return switch (index) {
                    case 1 -> facility.status().ordinal();
                    case 4 -> scan == null ? 0 : scan.parts().size();
                    case 5 -> scan == null ? 0 : scan.engines();
                    case 6 -> scan == null ? 0 : scan.computers();
                    case 7 -> scan == null ? 0 : scan.tanks();
                    case 8 -> scan == null ? 0 : scan.seats();
                    case 9 -> scan == null || scan.pad() == null ? 0 : scan.pad().maxX() - scan.pad().minX() + 1;
                    case 10 -> scan == null || scan.pad() == null ? 0 : scan.pad().maxZ() - scan.pad().minZ() + 1;
                    case 11 -> scan == null ? 0 : scan.height();
                    case 12 -> scan == null ? 0 : scan.oxidizerTanks();
                    case 14 -> {
                        var flight = facility.activeFlight();
                        yield flight == null ? 0 : flight.satelliteInstallationSecondsRemaining();
                    }
                    case 15 -> {
                        var flight = facility.activeFlight();
                        var stage = flight == null ? null : flight.miningStage();
                        yield stage == null ? 0 : stage.ordinal() + 1;
                    }
                    case 16, 21, 22, 23 -> {
                        var flight = facility.activeFlight();
                        int shift = index == 16 ? 0 : (index - 20) * 16;
                        yield flight == null ? 0 : (int) (flight.miningStageSeconds() >>> shift) & 0xFFFF;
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
    public String stationName() { return facility == null ? "" : facility.stationName(); }
    public boolean setStationName(String name) {
        return facility != null && !facility.loader() && facility.setStationName(name);
    }
    public int satelliteInstallationSecondsRemaining() { return Math.max(0, value(14)); }
    public AsteroidMission.Stage miningStage() {
        int index = value(15) - 1;
        return index < 0 || index >= AsteroidMission.Stage.values().length ? null : AsteroidMission.Stage.values()[index];
    }
    public long miningStageSeconds() {
        return (value(16) & 0xFFFFL) | ((value(21) & 0xFFFFL) << 16)
                | ((value(22) & 0xFFFFL) << 32) | ((value(23) & 0xFFFFL) << 48);
    }
    public String miningTargetCode() {
        return String.format(java.util.Locale.ROOT, "%08X", (value(17) & 0xFFFF) | (value(18) << 16));
    }
    public boolean dispatchPaused() { return value(20) == 1; }
    public int miningDrills() { return value(19); }
    public RocketStructure.Status status() { return RocketStructure.Status.values()[Math.clamp(value(1), 0, RocketStructure.Status.values().length - 1)]; }
    @Override
    public void broadcastChanges() {
        if (facility != null) {
            facility.refreshMenu();
            long now = facility.getLevel().getGameTime();
            if (trafficAt == Long.MIN_VALUE || now - trafficAt >= 20) { trafficAt = now; sendTraffic(viewer); }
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
        if (facility == null || player.isSpectator() || !stillValid(player)) return false;
        if ((id == 4 || id == 5) && !facility.loader()) {
            trafficPage += id == 4 ? -1 : 1;
            sendTraffic(player);
            return true;
        }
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
        return false;
    }
}
