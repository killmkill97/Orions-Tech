package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.battery.BatteryPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class BatteryScreen extends Screen {
    private static final int HEIGHT = 162;
    private final BatteryPayload packet;
    private final int[] bindings;
    private final Button[] buttons = new Button[2];
    private int left, top, panelWidth;
    private int capturing = -1;
    private EditBox name;

    BatteryScreen(BatteryPayload packet) {
        super(Component.translatable("screen.orionstech.battery.title"));
        this.packet = packet;
        bindings = new int[]{BatteryClient.key(packet.id()), BatteryClient.key(BatteryPayload.Toggle.ALL)};
    }

    @Override protected void init() {
        panelWidth = Math.min(310, width - 12);
        left = (width - panelWidth) / 2;
        top = (height - HEIGHT) / 2;
        int x = left + 114;
        int w = panelWidth - 126;
        String current = name == null ? packet.name() : name.getValue();
        name = addRenderableWidget(new EditBox(font, x + 1, top + 30, w - 2, 18,
                Component.translatable("screen.orionstech.battery.name")));
        name.setMaxLength(BatteryPayload.MAX_NAME);
        name.setValue(current);
        for (int i = 0; i < buttons.length; i++) {
            int index = i;
            buttons[i] = addRenderableWidget(Button.builder(Component.empty(), button -> {
                capturing = index;
                refresh();
            }).bounds(x, top + 55 + 24 * i, w, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> {
            BatteryClient.save(packet, name.getValue(), bindings[0], bindings[1]);
            onClose();
        }).bounds(width / 2 - 45, top + 132, 90, 20).build());
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < buttons.length; i++) {
            buttons[i].setMessage(i == capturing ? Component.translatable("screen.orionstech.suspensor.press_key")
                    : Component.translatable("screen.orionstech.suspensor.bind", DeviceKeyBindings.keyName(bindings[i])));
        }
    }

    private boolean bind(int key) {
        if (!DeviceKeyBindings.valid(key)) return true;
        if (bindings[1 - capturing] == key) bindings[1 - capturing] = -1;
        bindings[capturing] = key;
        capturing = -1;
        refresh();
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (capturing >= 0) return bind(key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE
                || key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key);
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return capturing >= 0 ? bind(-100 - button) : super.mouseClicked(x, y, button);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.renderBackground(graphics, mouseX, mouseY, partial);
        ModGuiStyle.panel(graphics, left, top, panelWidth, HEIGHT);
        graphics.drawCenteredString(font, title, width / 2, top + 11, 0xFFFFFFFF);
        label(graphics, "name", 35);
        label(graphics, "individual", 61);
        label(graphics, "all", 85);
        label(graphics, "hint", 106);
        graphics.drawString(font, Component.translatable("screen.orionstech.suspensor.clear_hint"),
                left + 12, top + 118, 0xFF404040, false);
    }

    private void label(GuiGraphics graphics, String key, int y) {
        graphics.drawString(font, Component.translatable("screen.orionstech.battery." + key),
                left + 12, top + y, 0xFF404040, false);
    }

    @Override public boolean isPauseScreen() { return false; }
}
