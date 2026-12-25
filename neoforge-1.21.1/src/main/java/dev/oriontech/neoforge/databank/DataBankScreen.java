package dev.oriontech.neoforge.databank;

import dev.oriontech.neoforge.client.MultiblockTerminal;
import java.util.Locale;
import java.util.TreeMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import static dev.oriontech.neoforge.databank.DataBankMenu.*;

public final class DataBankScreen extends AbstractContainerScreen<DataBankMenu> {
    private Button select, maintain, prev, next;
    private final Button[] choices = new Button[ROWS];
    private EditBox target;
    private boolean expanded, syncing;
    private CompoundTag last;

    public DataBankScreen(DataBankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 252;
        imageHeight = 204;
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("screen.orionstech.data_bank." + key, args);
    }
    private void send(int action, long value) {
        PacketDistributor.sendToServer(new Change(menu.containerId, action, value, menu.view.getInt("Revision")));
    }
    private Button button(int x, int y, int width, String text, Runnable run) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> run.run())
                .bounds(leftPos + x, topPos + y, width, 18).build());
    }
    @Override protected void init() {
        super.init();
        last = null;
        select = button(16, 54, 220, "", () -> { expanded = !expanded; refresh(); });
        maintain = button(16, 83, 220, "", () -> send(MAINTAIN, menu.view.getBoolean("Maintain") ? 0 : 1));
        target = addRenderableWidget(new EditBox(font, leftPos + 123, topPos + 110, 112, 18, tr("target")));
        target.setMaxLength(19);
        target.setFilter(s -> s.isEmpty() || s.matches("[0-9]{1,19}")
                && (s.length() < 19 || s.compareTo(Long.toString(Long.MAX_VALUE)) <= 0));
        target.setResponder(s -> {
            if (!syncing && !s.isEmpty()) send(TARGET, Long.parseLong(s));
        });
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            choices[i] = button(16, 74 + 18 * i, 220, "", () -> {
                send(SELECT, menu.view.getInt("Page") * ROWS + row);
                expanded = false;
                refresh();
            });
        }
        prev = button(16, 175, 24, "<", () -> send(PAGE, menu.view.getInt("Page") - 1));
        next = button(212, 175, 24, ">", () -> send(PAGE, menu.view.getInt("Page") + 1));
        refresh();
    }

    private String name(CompoundTag tag) {
        var stack = DataBank.read(tag);
        if (stack == null) return tr("choose").getString();
        var source = stack.source();
        String suffix = source.containsKey("planet") ? source.getOrDefault("system", "") + " / " + source.get("planet")
                : String.join(" / ", new TreeMap<>(source).values());
        return stack.type().unit() + "  " + suffix;
    }
    private void refresh() {
        var v = last = menu.view;
        boolean output = v.getBoolean("Output");
        boolean editable = minecraft.player != null && !minecraft.player.isSpectator() && minecraft.player.mayBuild();
        select.visible = output;
        select.active = editable && v.getInt("Size") != 0;
        if (!select.active) expanded = false;
        select.setMessage(Component.literal(font.plainSubstrByWidth(name(v.getCompound("Selected")), 192) + (expanded ? "  ▲" : "  ▼")));
        maintain.visible = output && !expanded;
        maintain.active = editable;
        maintain.setMessage(tr(v.getBoolean("Maintain") ? "enabled" : "disabled"));
        target.setVisible(maintain.visible && v.getBoolean("Maintain"));
        target.setEditable(editable);
        if (!target.isVisible()) target.setFocused(false);
        if (!target.isFocused()) {
            syncing = true;
            target.setValue(String.valueOf(v.getLong("Target")));
            syncing = false;
        }
        var rows = v.getList("Rows", Tag.TAG_COMPOUND);
        for (int i = 0; i < ROWS; i++) {
            var b = choices[i];
            b.visible = output && expanded && i < rows.size();
            if (b.visible) {
                var row = rows.getCompound(i);
                b.setMessage(Component.literal(font.plainSubstrByWidth(name(row), 159) + "  " + row.getLong("Amount")));
            }
        }
        prev.visible = next.visible = (v.getBoolean("Port") || v.getBoolean("Formed"))
                && (!output || expanded) && v.getInt("Size") > ROWS;
        prev.active = v.getInt("Page") > 0;
        next.active = (v.getInt("Page") + 1) * ROWS < v.getInt("Size");
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        if (last != menu.view || !target.isFocused() && target.isVisible() && target.getValue().isEmpty()) refresh();
        super.render(g, x, y, partial);
    }
    @Override protected void renderBg(GuiGraphics g, float partial, int x, int y) {
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight);
    }
    @Override protected void renderLabels(GuiGraphics g, int x, int y) {
        MultiblockTerminal.title(g, font, title);
        var v = menu.view;
        if (v.isEmpty()) return;
        int text = MultiblockTerminal.TEXT;
        boolean port = v.getBoolean("Port");
        if (!port) {
            MultiblockTerminal.formation(g, font, v.getBoolean("Formed"));
            if (!v.getBoolean("Formed")) return;
        }
        String status = v.getString("Status");
        g.drawString(font, tr(status), 16, port ? 36 : 50, status.equals("online") ? 0xff8adaba : 0xffffa886, false);
        if (!port) {
            String stats = String.format(Locale.ROOT, "%d FE/t    %.2f HU/t    %.1f°C",
                    v.getInt("Power"), v.getDouble("Rate"), v.getDouble("Temperature"));
            g.drawString(font, stats, 16, 64, text, false);
        }
        if (target.isVisible()) g.drawString(font, tr("target"), 16, 115, text, false);
        if (!v.getBoolean("Output")) {
            var rows = v.getList("Rows", Tag.TAG_COMPOUND);
            if (rows.isEmpty()) g.drawString(font, tr("empty"), 16, 95, text, false);
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.getCompound(i);
                String count = row.getLong("Amount") + " RDU";
                g.drawString(font, font.plainSubstrByWidth(name(row), 155), 16, 82 + i * 18, text, false);
                g.drawString(font, count, 235 - font.width(count), 82 + i * 18, 0xff71c8ee, false);
            }
            if (!rows.isEmpty() && !prev.visible) {
                var first = rows.getCompound(0);
                var stack = DataBank.read(first);
                if (stack != null) g.drawString(font, stack.type().unit() + "  " + first.getInt("Used")
                        + " / " + DataBank.LIMIT, 16, 177, text, false);
            }
        }
        if (prev.visible) g.drawCenteredString(font, (v.getInt("Page") + 1) + " / " + ((v.getInt("Size") + ROWS - 1) / ROWS), 126, 180, text);
    }
}
