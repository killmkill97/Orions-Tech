package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.isolator.CausalIsolator;
import dev.oriontech.neoforge.isolator.CausalIsolator.Menu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public final class CausalIsolatorScreen extends AbstractContainerScreen<Menu> {
    private record Row(int id, String name, String key) {}
    private static final int TOP = 49, ROW = 23, VISIBLE = 6, LIST = ROW * VISIBLE;
    private final List<Row> all = new ArrayList<>();
    private List<Row> rows = List.of();
    private EditBox search;
    private Button mode;
    private int first;
    private boolean dragging, selectedOnly;

    public CausalIsolatorScreen(Menu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 252;
        imageHeight = 226;
        var registry = BuiltInRegistries.ENTITY_TYPE;
        for (var type : registry) {
            if (CausalIsolator.selectable(type))
                all.add(new Row(registry.getId(type), type.getDescription().getString(), registry.getKey(type).toString()));
        }
        all.sort(Comparator.comparing(Row::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Row::key));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.orionstech.causal_isolator." + key, args);
    }

    @Override protected void init() {
        super.init();
        String previous = search == null ? "" : search.getValue();
        search = addRenderableWidget(new EditBox(font, leftPos + 9, topPos + 26, 158, 17, text("search")));
        search.setHint(text("search").copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        search.setMaxLength(128);
        search.setValue(previous);
        search.setResponder(value -> filter(true));
        filter(false);
        addRenderableWidget(Button.builder(viewText(), b -> {
            selectedOnly = !selectedOnly;
            b.setMessage(viewText());
            filter(true);
        }).bounds(leftPos + 172, topPos + 25, 72, 19).build());
        mode = addRenderableWidget(Button.builder(modeText(), b -> {
            edit(Menu.MODE);
            b.setMessage(modeText());
        }).bounds(leftPos + 8, topPos + 199, 100, 19)
                .tooltip(Tooltip.create(text("mode_hint"))).build());
    }

    void clearFilters() {
        edit(Menu.CLEAR_FILTERS);
        mode.setMessage(modeText());
        filter(true);
    }

    private Component viewText() { return text(selectedOnly ? "selected" : "all"); }
    private Component modeText() { return text(menu.blacklist() ? "black" : "white"); }

    private void filter(boolean reset) {
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        var matches = all.stream().filter(row -> !selectedOnly || menu.selected(row.id))
                .filter(row -> row.name.toLowerCase(Locale.ROOT).contains(query) || row.key.contains(query));
        if (query.contains(":")) matches = matches.sorted(Comparator.comparing(row -> !row.key.equals(query)));
        rows = matches.toList();
        first = reset ? 0 : Math.min(first, max());
    }

    private void edit(int button) {
        if (menu.clickMenuButton(minecraft.player, button)) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private int max() { return Math.max(0, rows.size() - VISIBLE); }
    private int thumb() { return Math.max(14, LIST * VISIBLE / Math.max(VISIBLE, rows.size())); }
    private void drag(double y) {
        if (max() > 0) first = Math.clamp(Math.round((y - topPos - TOP - thumb() / 2.0) * max() / (LIST - thumb())), 0, max());
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && y >= topPos + TOP && y < topPos + TOP + LIST && x >= leftPos + 8 && x < leftPos + 244) {
            search.setFocused(false);
            if (x >= leftPos + 234) {
                dragging = true;
                drag(y);
            } else {
                int index = first + (int)(y - topPos - TOP) / ROW;
                if (index < rows.size()) {
                    edit(Menu.FIRST_TYPE + rows.get(index).id);
                    if (selectedOnly) filter(false);
                }
            }
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (x < leftPos || x >= leftPos + imageWidth || y < topPos || y >= topPos + imageHeight)
            return super.mouseScrolled(x, y, dx, dy);
        first = Math.clamp(first - (int)Math.signum(dy), 0, max());
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (dragging) { drag(y); return true; }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        dragging = false;
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (search.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        ModGuiStyle.panel(g, leftPos, topPos, imageWidth, imageHeight);
        g.fill(leftPos + 7, topPos + TOP - 1, leftPos + 245, topPos + TOP + LIST + 1, 0xFF191B1D);
        int y = topPos + TOP + (LIST - thumb()) * first / Math.max(1, max());
        g.fill(leftPos + 235, y, leftPos + 244, y + thumb(), 0xFFADADAD);
        g.fill(leftPos + 235, y, leftPos + 236, y + thumb(), 0xFFFFFFFF);
        for (int i = 0; i < VISIBLE && first + i < rows.size(); i++) {
            var row = rows.get(first + i);
            int top = topPos + TOP + i * ROW;
            boolean on = menu.selected(row.id);
            boolean hover = mx >= leftPos + 8 && mx < leftPos + 234 && my >= top && my < top + ROW;
            int accent = menu.blacklist() ? 0xFF72DFB7 : 0xFFFF987A;
            g.fill(leftPos + 8, top, leftPos + 233, top + ROW - 1, hover ? 0xFF41474E : 0xFF282C31);
            g.fill(leftPos + 14, top + 6, leftPos + 24, top + 16, on ? accent : 0xFF858A90);
            g.fill(leftPos + 15, top + 7, leftPos + 23, top + 15, 0xFF191B1D);
            if (on) g.fill(leftPos + 17, top + 9, leftPos + 21, top + 13, accent);
            g.drawString(font, font.plainSubstrByWidth(row.name, 199), leftPos + 30, top + 2, on ? accent : 0xFFF5F5F5, false);
            g.drawString(font, font.plainSubstrByWidth(row.key, 199), leftPos + 30, top + 12, 0xFFAAB5C1, false);
        }
        if (rows.isEmpty()) g.drawCenteredString(font, text("empty"), leftPos + 123, topPos + 112, 0xFFBBBBBB);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        g.drawString(font, title, 8, 9, 0xFF303030, false);
        String count = text("count", menu.count()).getString();
        g.drawString(font, count, imageWidth - 8 - font.width(count), 9, 0xFF303030, false);
        boolean removeAll = menu.blacklist() && menu.count() == 0;
        var hint = text(removeAll ? "remove_all" : menu.blacklist() ? "protect" : "remove");
        g.drawString(font, hint, 176 - font.width(hint) / 2, 205, removeAll ? 0xFF9E1818 : 0xFF303030, false);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        int index = first + (y - topPos - TOP) / ROW;
        if (x >= leftPos + 8 && x < leftPos + 234 && y >= topPos + TOP && y < topPos + TOP + LIST && index < rows.size()) {
            var row = rows.get(index);
            if (font.width(row.key) > 199 || font.width(row.name) > 199)
                g.renderComponentTooltip(font, List.of(Component.literal(row.name), Component.literal(row.key)), x, y);
        }
    }
}
