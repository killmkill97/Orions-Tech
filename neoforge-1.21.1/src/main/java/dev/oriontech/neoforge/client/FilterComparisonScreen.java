package dev.oriontech.neoforge.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A separate GUI layer keeps the machine menu open while editing either kind of filter. */
final class FilterComparisonScreen extends Screen {
    interface Save {
        void apply(boolean matchType, boolean components, String keys);
    }

    private final String typeKey;
    private final Save save;
    private boolean matchType;
    private boolean components;
    private String initial;
    private EditBox keys;
    private Button confirm;

    FilterComparisonScreen(String typeKey, boolean matchType, boolean components, String keys, Save save) {
        super(text("comparison"));
        this.typeKey = typeKey;
        this.matchType = matchType;
        this.components = components;
        this.initial = keys;
        this.save = save;
    }

    private static Component text(String key) {
        return Component.translatable("gui.orionstech.slot_filter." + key);
    }

    private Component label(String key, boolean value) {
        return text(key).copy().append(": ").append(text(value ? "on" : "off"));
    }

    @Override protected void init() {
        int x = width / 2 - 110, y = height / 2 - 80;
        addRenderableWidget(Button.builder(label(typeKey, matchType), b -> {
            matchType = !matchType;
            b.setMessage(label(typeKey, matchType));
            confirm.active = matchType || components;
        }).bounds(x + 8, y + 25, 204, 20).build());
        addRenderableWidget(Button.builder(label("match_components", components), b -> {
            components = !components;
            b.setMessage(label("match_components", components));
            confirm.active = matchType || components;
        }).bounds(x + 8, y + 49, 204, 20).build());
        if (keys != null) initial = keys.getValue();
        keys = new EditBox(font, x + 8, y + 88, 204, 20, text("keys"));
        keys.setMaxLength(2048);
        keys.setValue(initial);
        addRenderableWidget(keys);
        confirm = addRenderableWidget(Button.builder(text("save"), b -> {
            save.apply(matchType, components, keys.getValue());
            onClose();
        }).bounds(x + 8, y + 130, 98, 20).build());
        confirm.active = matchType || components;
        addRenderableWidget(Button.builder(text("cancel"), b -> onClose()).bounds(x + 114, y + 130, 98, 20).build());
    }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int x = width / 2 - 110, y = height / 2 - 80;
        g.fill(0, 0, width, height, 0x99000000);
        ModGuiStyle.panel(g, x, y, 220, 160);
        g.drawString(font, title, x + 8, y + 9, 0xFF202020, false);
        g.drawString(font, text("keys"), x + 8, y + 76, 0xFF202020, false);
        g.drawString(font, text("keys_hint"), x + 8, y + 114, 0xFF303030, false);
    }

    @Override public void onClose() { minecraft.popGuiLayer(); }
    @Override public boolean isPauseScreen() { return false; }
}
