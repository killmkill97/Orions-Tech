package dev.oriontech.neoforge.creative;

import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.oriontech.neoforge.heat.HeatScreen;
import dev.oriontech.neoforge.heat.ThermalBody;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RegulatorScreen extends AbstractContainerScreen<RegulatorMenu> {
    private EditBox input;
    private Button toggle;
    private boolean reverse, syncing;
    private int amount;
    private long lastAmount, lastMode;

    public RegulatorScreen(RegulatorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 278;
        imageHeight = menu.heat ? 157 : 126;
        amount = (int)(lastAmount = menu.value(0));
        reverse = (lastMode = menu.value(1)) != 0;
    }

    private Component label(String key, Object... args) {
        return Component.translatable("regulator.orionstech." + key, args);
    }
    private Component mode() {
        return label(menu.heat ? reverse ? "absorb" : "supply" : reverse ? "discard" : "maintain");
    }
    @Override protected void init() {
        super.init();
        input = addRenderableWidget(new EditBox(font, leftPos + 16, topPos + 53, 119, 18, title));
        input.setMaxLength(10);
        input.setFilter(text -> text.isEmpty() || text.chars().allMatch(c -> c >= '0' && c <= '9')
                && Long.parseLong(text) <= Integer.MAX_VALUE);
        input.setValue(Integer.toString(amount));
        input.setResponder(text -> {
            if (syncing || text.isEmpty()) return;
            int next = Integer.parseInt(text);
            if (next != amount) {
                amount = next;
                menu.edit(amount, reverse);
            }
        });
        toggle = addRenderableWidget(Button.builder(mode(), button -> {
            reverse = !reverse;
            refresh();
            menu.edit(amount, reverse);
        }).bounds(leftPos + 146, topPos + 52, 116, 20).build());
        refresh();
    }
    private void refresh() {
        toggle.setMessage(mode());
        toggle.active = !minecraft.player.isSpectator();
        boolean editable = toggle.active && (menu.heat || !reverse);
        input.setEditable(editable);
        input.setTextColor(editable ? 0xFFEEEEEE : 0xFF888888);
    }
    @Override protected void containerTick() {
        super.containerTick();
        if (!input.isFocused() && (lastAmount != menu.value(0) || input.getValue().isEmpty())) {
            amount = (int)(lastAmount = menu.value(0));
            syncing = true;
            input.setValue(Integer.toString(amount));
            syncing = false;
        }
        if (lastMode != menu.value(1)) {
            reverse = (lastMode = menu.value(1)) != 0;
            refresh();
        }
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (input.isFocused() && key != 256) {
            if (key == 257 || key == 335) setFocused(null);
            else input.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight);
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        MultiblockTerminal.title(g, font, title);
        int text = MultiblockTerminal.TEXT;
        g.drawString(font, label(menu.heat ? "rate" : reverse ? "zero" : "target"), 16, 35, text, false);
        int state = (int)menu.value(2);
        var status = menu.heat ? Component.translatable("heat.orionstech.state." + state)
                : label(state == 0 ? "linked" : "unlinked");
        g.drawString(font, status, 16, 80, state == 0 ? 0xFF80DBBE : 0xFFFFAD72, false);
        long flow = menu.value(3);
        String value = menu.heat ? HeatScreen.fmt(flow / (double)ThermalBody.UNIT) + " HU/t" : flow + " pu/t";
        g.drawString(font, label("flow", (flow > 0 ? "+" : "") + value), 16, 96, text, false);
        if (menu.heat && state == 0) {
            g.drawString(font, Component.translatable("heat.orionstech.stored",
                    HeatScreen.fmt(menu.value(4) / (double)ThermalBody.UNIT)), 16, 112, text, false);
            g.drawString(font, Component.translatable("heat.orionstech.temperature",
                    HeatScreen.fmt(Double.longBitsToDouble(menu.value(5)))), 16, 128, text, false);
        }
    }
}
