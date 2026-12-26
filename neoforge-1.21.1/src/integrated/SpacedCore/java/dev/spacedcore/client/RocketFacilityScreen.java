package dev.spacedcore.client;

import dev.spacedcore.rocket.RocketFacilityMenu;
import dev.spacedcore.rocket.AsteroidMission;
import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.spacedcore.rocket.RocketFacilityBlockEntity;
import dev.spacedcore.rocket.RocketStructure;
import dev.spacedcore.network.RocketStationNamePayload;
import dev.spacedcore.network.SpaceNetwork;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RocketFacilityScreen extends AbstractContainerScreen<RocketFacilityMenu> {
    private Button assemble;
    private Button trafficToggle, previousTraffic, nextTraffic;
    private boolean showTraffic;
    private int previousTrafficCount;
    private static net.minecraft.network.chat.MutableComponent trafficText(String key, Object... args) {
        return Component.translatable("gui.orionstech.rocket.traffic." + key, args);
    }
    private EditBox stationName;
    private Button saveStationName;

    public RocketFacilityScreen(RocketFacilityMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 280;
        imageHeight = 238;
    }
    @Override
    protected void init() {
        super.init();
        assemble = addRenderableWidget(Button.builder(Component.translatable("gui.spaced_core.rocket.assemble"), button -> {
            int action = menu.miningStage() != null ? 2 : menu.dispatchPaused() ? 3 : 0;
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
        }).bounds(leftPos + 12, topPos + imageHeight - 32, imageWidth - 24, 20).build());
        stationName = addRenderableWidget(new EditBox(
                font,
                leftPos + 90,
                topPos + 32,
                150,
                20,
                Component.translatable("gui.spaced_core.rocket.station_name_hint")
        ));
        stationName.setMaxLength(RocketFacilityBlockEntity.MAX_STATION_NAME_LENGTH);
        stationName.setValue(menu.stationName());
        saveStationName = addRenderableWidget(Button.builder(
                Component.literal("\u2713"),
                button -> submitStationName()
        ).bounds(leftPos + 244, topPos + 32, 24, 20).build());
        trafficToggle = addRenderableWidget(Button.builder(trafficText("list"), b -> { showTraffic = !showTraffic; updateControls(); })
                .bounds(leftPos + 190, topPos + 57, 78, 14).build());
        previousTraffic = addRenderableWidget(Button.builder(Component.literal("<"), b -> trafficPage(4))
                .bounds(leftPos + 12, topPos + 184, 24, 16).build());
        nextTraffic = addRenderableWidget(Button.builder(Component.literal(">"), b -> trafficPage(5))
                .bounds(leftPos + 244, topPos + 184, 24, 16).build());
        updateControls();
    }
    private void trafficPage(int id) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }
    @Override
    protected void containerTick() {
        super.containerTick();
        updateControls();
    }

    private void updateControls() {
        boolean editable = minecraft.player != null && !minecraft.player.isSpectator();
        var traffic = menu.traffic();
        int count = traffic == null ? 0 : traffic.total();
        if (previousTrafficCount == 0 && count > 0) showTraffic = true;
        if (count == 0) showTraffic = false;
        previousTrafficCount = count;
        trafficToggle.visible = count > 0;
        trafficToggle.setMessage(trafficText(showTraffic ? "details" : "list"));
        previousTraffic.visible = nextTraffic.visible = showTraffic;
        previousTraffic.active = showTraffic && traffic != null && traffic.page() > 0;
        nextTraffic.active = showTraffic && traffic != null && traffic.page() + 1 < traffic.pages();
        var stage = menu.miningStage();
        assemble.active = editable && (stage != null ? stage != AsteroidMission.Stage.RETURN && stage != AsteroidMission.Stage.LANDING
                : menu.dispatchPaused() || menu.status() == RocketStructure.Status.READY);
        assemble.setMessage(Component.translatable(stage != null ? "gui.orionstech.mining.recall"
                : menu.dispatchPaused() ? "gui.orionstech.mining.resume" : "gui.spaced_core.rocket.assemble"));
        stationName.setEditable(editable);
        saveStationName.active = editable;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MultiblockTerminal.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
    }
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(graphics, font, title);
        graphics.drawString(font, Component.translatable("gui.spaced_core.rocket.station_name"), 16, 38, MultiblockTerminal.TEXT, false);
        if (showTraffic && menu.traffic() != null) {
            drawTraffic(graphics);
            return;
        }
        var stage = menu.miningStage();
        if (stage != null) {
            graphics.drawString(font, Component.translatable("gui.orionstech.mining.mission")
                    .append("  #" + menu.miningTargetCode()), 16, 63, 0x83DAFF, false);
            graphics.drawString(font, Component.translatable("gui.orionstech.mining.drills", menu.miningDrills()),
                    16, 84, MultiblockTerminal.TEXT, false);
            graphics.drawString(font, Component.translatable("gui.orionstech.mining." + stage.name().toLowerCase(Locale.ROOT),
                    menu.miningStageSeconds()), 16, 104, MultiblockTerminal.TEXT, false);
            graphics.drawWordWrap(font, Component.translatable("gui.orionstech.mining.reserved"), 16, 174,
                    imageWidth - 32, 0x8DE0AE);
            return;
        }
        line(graphics, 60, "area", menu.value(9), menu.value(10), menu.value(11));
        line(graphics, 78, "blocks", menu.value(4));
        line(graphics, 96, "engines", menu.value(5));
        line(graphics, 114, "computers", menu.value(6));
        line(graphics, 132, "propellant_tanks", menu.value(7), menu.value(12));
        line(graphics, 150, "seats", menu.value(8));
        if (menu.satelliteInstallationSecondsRemaining() > 0) {
            graphics.drawString(font, Component.translatable(
                    "gui.spaced_core.rocket.satellite_installation_remaining",
                    menu.satelliteInstallationSecondsRemaining()
            ), 16, 162, MultiblockTerminal.TEXT, false);
        }
        Component status = menu.dispatchPaused() ? Component.translatable("gui.orionstech.mining.paused")
                : Component.translatable("gui.spaced_core.rocket.status." + menu.status().name().toLowerCase(Locale.ROOT));
        graphics.drawWordWrap(font, status, 12, 174, imageWidth - 24,
                menu.status() == RocketStructure.Status.READY || menu.status() == RocketStructure.Status.ASSEMBLED ? 0x8DE0AE : 0xF0AF88);
    }
    private void drawTraffic(GuiGraphics g) {
        var traffic = menu.traffic();
        g.drawString(font, trafficText("heading", traffic.total()), 16, 63, 0x83DAFF, false);
        for (int i = 0; i < traffic.rows().size(); i++) {
            var row = traffic.rows().get(i);
            int y = 83 + 25 * i;
            g.drawString(font, trafficText(row.incoming() ? "incoming" : "outgoing",
                    row.rocket().toString().substring(0, 8)), 16, y, row.incoming() ? 0x8DE0AE : 0x83DAFF, false);
            var status = trafficText("phase." + row.phase().name().toLowerCase(Locale.ROOT));
            Component line = row.seconds() < 0 ? status : trafficText("eta", dev.spacedcore.rocket.FreightTraffic.time(row.seconds())).append("  ").append(status);
            g.drawString(font, font.plainSubstrByWidth(line.getString(), imageWidth - 32), 16, y + 11, MultiblockTerminal.TEXT, false);
        }
        if (traffic.pages() > 1) {
            String page = (traffic.page() + 1) + " / " + traffic.pages();
            g.drawString(font, page, (imageWidth - font.width(page)) / 2, 188, MultiblockTerminal.TEXT, false);
        }
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (showTraffic && x >= leftPos + 8 && x < leftPos + imageWidth - 8
                && y >= topPos + 72 && y < topPos + 202 && dy != 0) {
            if (dy > 0 ? previousTraffic.active : nextTraffic.active) trafficPage(dy > 0 ? 4 : 5);
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }
    private void line(GuiGraphics graphics, int y, String key, Object... values) {
        graphics.drawString(font, Component.translatable("gui.spaced_core.rocket." + key, values), 16, y, MultiblockTerminal.TEXT, false);
    }
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && stationName != null && stationName.isFocused()) {
            submitStationName();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    public void receiveStationName(int containerId, String name) {
        if (menu.containerId != containerId || stationName == null) return;
        if (!stationName.isFocused()) stationName.setValue(name);
    }

    private void submitStationName() {
        if (minecraft == null || minecraft.gameMode == null || minecraft.player == null || minecraft.player.isSpectator() || stationName == null) return;
        SpaceNetwork.sendRocketStationName(new RocketStationNamePayload(menu.containerId, stationName.getValue()));
        stationName.setFocused(false);
        setFocused(null);
    }
}
