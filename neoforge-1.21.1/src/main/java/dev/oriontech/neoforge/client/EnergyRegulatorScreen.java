package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.grid.EnergyRegulatorMenu;
import dev.oriontech.neoforge.machine.PowerTier;
import java.math.BigDecimal;
import dev.oriontech.neoforge.grid.EnergyRegulatorMenu.Field;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import static dev.oriontech.neoforge.grid.EnergyRegulatorMenu.Field.*;
import static dev.oriontech.neoforge.pipe.SignalPortBlock.PROFILES;

public final class EnergyRegulatorScreen extends AbstractContainerScreen<EnergyRegulatorMenu> {
    private static final PowerTier[] TIERS = PowerTier.values();
    private int index;
    private EditBox min, max, amps, target;
    private Button enabled, fallback, maintain, tier;
    private boolean syncing;

    public EnergyRegulatorScreen(EnergyRegulatorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 304;
        imageHeight = 198;
    }
    private Component text(String key, Object... args) {
        return Component.translatable("gui.orionstech.arm." + key, args);
    }
    private Button toggle(int x, int y, int width, Field field) {
        return addRenderableWidget(Button.builder(Component.empty(), b ->
                menu.edit(index, field, 1 - menu.value(index, field)))
                .bounds(leftPos+x, topPos+y, width, 18).build());
    }
    private EditBox number(int x, int y, int width, long limit, Field field, Component name) {
        var box = addRenderableWidget(new EditBox(font, leftPos+x, topPos+y, width, 16, name));
        box.setMaxLength(field == CURRENT ? 11 : Long.toString(limit).length());
        box.setFilter(s -> {
            if (s.isEmpty()) return true;
            if (field == CURRENT) {
                if (!s.matches("[0-9]{1,7}([.][0-9]{0,3})?")) return false;
                return new BigDecimal(s).movePointRight(3).compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0;
            }
            if (!s.chars().allMatch(c -> c >= '0' && c <= '9')) return false;
            try { return Long.parseLong(s) <= limit; }
            catch (NumberFormatException ignored) { return false; }
        });
        box.setResponder(s -> {
            if (syncing || s.isEmpty()) return;
            if (field == RANGE) {
                if (min.getValue().isEmpty() || max.getValue().isEmpty()) return;
                int low = Integer.parseInt(min.getValue()), high = Integer.parseInt(max.getValue());
                if (low <= high) menu.edit(index, RANGE, low | high << 4);
            } else if (field == CURRENT) menu.edit(index, field, new BigDecimal(s).movePointRight(3).longValueExact());
            else menu.edit(index, field, Long.parseLong(s));
        });
        return box;
    }
    @Override protected void init() {
        super.init();
        for (int i = 0; i < PROFILES; i++) {
            int selected = i;
            addRenderableWidget(Button.builder(Component.literal(Integer.toString(i)), b -> {
                index = selected;
                refresh(true);
            }).bounds(leftPos+16+22*i, topPos+34, 20, 18).build());
        }
        enabled = toggle(218, 34, 70, ENABLE);
        min = number(85, 65, 25, 15, RANGE, text("signal_min"));
        max = number(125, 65, 25, 15, RANGE, text("signal_max"));
        fallback = toggle(159, 64, 129, FALLBACK);
        tier = addRenderableWidget(Button.builder(Component.empty(), b ->
                menu.edit(index, TIER, (menu.value(index, TIER) + 1) % TIERS.length))
                .bounds(leftPos+16, topPos+91, 125, 18).build());
        amps = number(207, 92, 80, Integer.MAX_VALUE, CURRENT, text("amps"));
        maintain = toggle(16, 118, 125, MAINTAIN);
        target = number(148, 119, 139, Long.MAX_VALUE, TARGET, text("target"));
        refresh(true);
    }
    private void sync(EditBox box, long number, boolean force) {
        if ((force || !box.isFocused()) && !box.getValue().equals(Long.toString(number))) box.setValue(Long.toString(number));
    }
    private void refresh(boolean force) {
        syncing = true;
        int range = (int)menu.value(index, RANGE);
        if (force || !min.isFocused() && !max.isFocused()) {
            sync(min, range & 15, true);
            sync(max, range >> 4, true);
        }
        var selected = TIERS[(int)menu.value(index, TIER)];
        tier.setMessage(Component.literal(selected.label() + "  " + selected.voltage() + " V"));
        if (force || !amps.isFocused()) {
            String value = BigDecimal.valueOf(menu.value(index, CURRENT), 3).stripTrailingZeros().toPlainString();
            if (!amps.getValue().equals(value)) amps.setValue(value);
        }
        sync(target, menu.value(index, TARGET), force);
        enabled.setMessage(text(menu.value(index, ENABLE) == 1 ? "enabled" : "disabled"));
        fallback.setMessage(text(menu.fallback() ? "fallback_open" : "fallback_closed"));
        boolean on = menu.value(index, MAINTAIN) == 1;
        maintain.setMessage(text(on ? "target" : "limit_only"));
        maintain.active = menu.direct() || on;
        target.setEditable(on && menu.direct());
        syncing = false;
    }
    @Override protected void containerTick() { super.containerTick(); refresh(false); }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (getFocused() instanceof EditBox box && key != 256) {
            if (key == 257 || key == 335) setFocused(null);
            else box.keyPressed(key, scan, mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
    @Override protected void renderBg(GuiGraphics g, float tick, int mx, int my) {
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight);
        int x = leftPos + 16 + 22 * index;
        g.fill(x, topPos+53, x+20, topPos+55, 0xFF55BCE8);
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        MultiblockTerminal.title(g, font, title);
        int ink = MultiblockTerminal.TEXT;
        boolean validRange = !min.getValue().isEmpty() && !max.getValue().isEmpty()
                && Integer.parseInt(min.getValue()) <= Integer.parseInt(max.getValue());
        g.drawString(font, text("signal_range"), 16, 69, validRange ? ink : 0xFFFF6969, false);
        g.drawString(font, "-", 115, 69, ink, false);
        g.drawString(font, text("amps"), 150, 96, ink, false);
        g.drawString(font, text("signal_status", menu.signal(), menu.active() < 0 ? "-" : "#" + menu.active()), 16, 147, 0xFF80DBBE, false);
        String value = "#" + index + "  " + menu.watts(index) + " W";
        g.drawString(font, value, 288 - font.width(value), 147, ink, false);
        if (!menu.direct()) g.drawWordWrap(font, text("direct"), 16, 164, imageWidth - 32, ink);
    }
}
