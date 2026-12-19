package dev.spacedcore.client;

import dev.spacedcore.rocket.RocketFacilityMenu;
import dev.spacedcore.rocket.AsteroidMission;
import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.spacedcore.rocket.RocketFacilityBlockEntity;
import dev.spacedcore.rocket.RocketFlight;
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
    private Button toggleMode;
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
        toggleMode = addRenderableWidget(Button.builder(Component.empty(), button -> {
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1);
        }).bounds(leftPos + 12, topPos + 155, imageWidth - 24, 20).build());
    }
    @Override
    protected void containerTick() {
        super.containerTick();
        assemble.visible = !menu.loader();
        var stage = menu.miningStage();
        assemble.active = stage != null ? stage != AsteroidMission.Stage.RETURN && stage != AsteroidMission.Stage.LANDING
                : menu.dispatchPaused() || menu.status() == RocketStructure.Status.READY;
        assemble.setMessage(Component.translatable(stage != null ? "gui.orionstech.mining.recall"
                : menu.dispatchPaused() ? "gui.orionstech.mining.resume" : "gui.spaced_core.rocket.assemble"));
        stationName.visible = !menu.loader();
        stationName.setEditable(!menu.loader());
        saveStationName.visible = !menu.loader();
        saveStationName.active = !menu.loader();
        toggleMode.visible = menu.loader();
        toggleMode.active = menu.loader();
        toggleMode.setMessage(Component.translatable(menu.loading()
                ? "gui.spaced_core.rocket.loader_mode.load"
                : "gui.spaced_core.rocket.loader_mode.unload"));
    }
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        if (!menu.loader()) {
            MultiblockTerminal.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
            return;
        }
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF25282D);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFF15171B);
        graphics.fill(leftPos + 8, topPos + 29, leftPos + imageWidth - 8, topPos + 30, 0xFF545A64);
    }
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (menu.loader()) graphics.drawString(font, title, 12, 12, 0xFFFFFF, false);
        else MultiblockTerminal.title(graphics, font, title);
        if (menu.loader()) {
            String fluidKey = menu.fluidLoader() ? "gui.spaced_core.rocket.fluid" : "gui.spaced_core.rocket.fuel";
            graphics.drawString(font, Component.translatable(fluidKey, menu.fuel(), RocketFlight.LOADER_CAPACITY), 12, 42, 0xA5E2C3, false);
            graphics.fill(12, 64, imageWidth - 12, 74, 0xFF40454B);
            graphics.fill(12, 64, 12 + (imageWidth - 24) * menu.fuel() / RocketFlight.LOADER_CAPACITY, 74, 0xFF6CBE8C);
        } else {
            graphics.drawString(font, Component.translatable("gui.spaced_core.rocket.station_name"), 16, 38, MultiblockTerminal.TEXT, false);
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
            line(graphics, 132, "tanks", menu.value(7));
            line(graphics, 150, "seats", menu.value(8));
            if (menu.satelliteInstallationSecondsRemaining() > 0) {
                graphics.drawString(font, Component.translatable(
                        "gui.spaced_core.rocket.satellite_installation_remaining",
                        menu.satelliteInstallationSecondsRemaining()
                ), 16, 162, MultiblockTerminal.TEXT, false);
            }
        }
        Component status = menu.dispatchPaused() ? Component.translatable("gui.orionstech.mining.paused")
                : Component.translatable("gui.spaced_core.rocket.status." + menu.status().name().toLowerCase(Locale.ROOT));
        graphics.drawWordWrap(font, status, 12, menu.loader() ? 92 : 174, imageWidth - 24,
                menu.status() == RocketStructure.Status.READY || menu.status() == RocketStructure.Status.ASSEMBLED ? 0x8DE0AE : 0xF0AF88);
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
        if (minecraft == null || minecraft.gameMode == null || menu.loader() || stationName == null) return;
        SpaceNetwork.sendRocketStationName(new RocketStationNamePayload(menu.containerId, stationName.getValue()));
        stationName.setFocused(false);
        setFocused(null);
    }
}
