package dev.spacedcore.client;

import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.spacedcore.snet.MissionMenu;
import net.minecraft.client.gui.components.EditBox;
import net.neoforged.neoforge.network.PacketDistributor;
import static dev.spacedcore.snet.MissionMenu.label;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class MissionScreen extends AbstractContainerScreen<MissionMenu> {
    private final Button[] tabs = new Button[4], filters = new Button[MissionMenu.ROWS];
    private Button previous, next, enabled, cleanup, policy;
    private MissionMenu.View rendered;
    private Button force;
    private EditBox limit, priority;
    private boolean syncing;

    private EditBox field(int x, boolean rank) {
        var field = addRenderableWidget(new EditBox(font, leftPos + x, topPos + 169, 40, 14, label(rank ? "priority" : "limit")));
        field.setFilter(v -> rank ? v.matches("-?[0-9]{0,3}")
                : v.isEmpty() || v.matches("[0-9]{1,4}") && Integer.parseInt(v) <= 1024);
        field.setResponder(v -> {
            if (!syncing && !v.isEmpty() && !v.equals("-"))
                PacketDistributor.sendToServer(new MissionMenu.Setting(menu.containerId, rank, Integer.parseInt(v)));
        });
        return field;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key != 256 && getFocused() instanceof EditBox box && box.isFocused())
            return box.keyPressed(key, scan, mods) || minecraft.options.keyInventory.matches(key, scan) || super.keyPressed(key, scan, mods);
        return super.keyPressed(key, scan, mods);
    }

    public MissionScreen(MissionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 318;
        imageHeight = 222;
    }

    private Button button(int id, int x, int y, int width, Component label) {
        return addRenderableWidget(Button.builder(label, b -> send(id))
                .bounds(leftPos + x, topPos + y, width, 16).build());
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < tabs.length; i++) tabs[i] = button(i, 12 + 74 * i, 46, 72, label("tab" + i));
        previous = button(4, 12, 151, 28, Component.literal("<"));
        next = button(5, 278, 151, 28, Component.literal(">"));
        enabled = button(6, 10, 196, 80, Component.empty());
        cleanup = button(7, 94, 196, 98, Component.empty());
        policy = button(8, 196, 196, 112, Component.empty());
        for (int i = 0; i < filters.length; i++) filters[i] = button(10 + i, 210, 66 + i * 17, 96, label("toggle"));
        limit = field(71, false);
        priority = field(167, true);
        force = button(16, 213, 168, 93, Component.empty());
        update(menu.view());
    }

    private void update(MissionMenu.View view) {
        rendered = view;
        for (int i = 0; i < filters.length; i++) filters[i].visible = view != null && view.tab() == 3 && i < view.rows().size();
        if (view == null) return;
        for (int i = 0; i < tabs.length; i++) tabs[i].active = i != view.tab();
        syncing = true;
        if (!limit.isFocused()) limit.setValue(Integer.toString(view.limit()));
        if (!priority.isFocused()) priority.setValue(Integer.toString(view.priority()));
        syncing = false;
        force.setMessage(label("force", label(view.force() ? "on" : "off")));
        previous.active = view.page() > 0;
        next.active = view.page() + 1 < view.pages();
        enabled.setMessage(label("auto", label(view.enabled() ? "on" : "off")));
        cleanup.setMessage(label("cleanup", label(view.cleanup() ? "on" : "off")));
        policy.setMessage(label("policy" + view.policy()));
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        if (menu.view() != rendered) update(menu.view());
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight, 188);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        MultiblockTerminal.title(g, font, title);
        if (rendered == null) return;
        g.drawString(font, rendered.summary(), 14, 32, 0x86EBDE, false);
        if (rendered.rows().isEmpty()) g.drawString(font, label("none"), 16, 73, 0x90999B, false);
        int width = rendered.tab() == 3 ? 190 : 286;
        for (int i = 0; i < rendered.rows().size(); i++) {
            var line = rendered.rows().get(i);
            int y = 70 + 17 * i;
            g.drawString(font, font.plainSubstrByWidth(line.getString(), width), 16, y, MultiblockTerminal.TEXT, false);
        }
        g.drawString(font, label("limit"), 12, 172, MultiblockTerminal.TEXT, false);
        g.drawString(font, label("priority"), 116, 172, MultiblockTerminal.TEXT, false);
        String page = (rendered.page() + 1) + " / " + rendered.pages();
        g.drawString(font, page, (imageWidth - font.width(page)) / 2, 155, MultiblockTerminal.TEXT, false);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (rendered != null && dy != 0 && (dy > 0 ? previous.active : next.active)) {
            send(dy > 0 ? 4 : 5);
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }
}
