package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.clipboard.ClipboardNotes;
import dev.oriontech.neoforge.clipboard.ClipboardNotes.Line;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class ClipboardScreen extends Screen {
    private static final int ROW = 19;
    private static final int INK = 0xFF303C49;
    private final ClipboardNotes packet;
    private final List<Line> lines;
    private final List<EditBox> fields = new ArrayList<>();
    private int left, top, panelWidth, visible, first, active;

    private ClipboardScreen(ClipboardNotes packet) {
        super(Component.translatable("item.orionstech.clipboard"));
        this.packet = packet;
        lines = new ArrayList<>(packet.lines());
        active = lines.size() - 1;
    }

    public static void open(ClipboardNotes packet) {
        Minecraft.getInstance().setScreen(new ClipboardScreen(packet));
    }

    private int rowTop(int index) { return top + 33 + (index - first) * ROW; }
    private int bottom() { return top + 33 + visible * ROW + 33; }

    @Override protected void init() {
        panelWidth = Math.min(308, width - 16);
        visible = Math.clamp((height - 82) / ROW, 2, 14);
        left = (width - panelWidth) / 2;
        top = (height - 66 - visible * ROW) / 2;
        first = Math.clamp(first, Math.max(0, active - visible + 1), active);
        fields.clear();
        for (int i = 0; i < lines.size(); i++) {
            int index = i;
            var field = addRenderableWidget(new EditBox(font, left + 32, 0, panelWidth - 47, 12, title));
            field.setBordered(false);
            field.setTextShadow(false);
            field.setMaxLength(ClipboardNotes.MAX_LENGTH);
            field.setValue(lines.get(i).text());
            field.setResponder(text -> lines.set(index, new Line(text, lines.get(index).checked())));
            fields.add(field);
            style(index);
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(left + panelWidth - 66, bottom() - 25, 58, 18).build());
        scrollTo(first);
        setFocused(fields.get(active));
    }

    private void style(int index) {
        var field = fields.get(index);
        boolean checked = lines.get(index).checked();
        field.setTextColor(checked ? 0xFF64766E : INK);
        field.setFormatter((text, offset) -> (checked ? Component.literal(text).withStyle(ChatFormatting.STRIKETHROUGH)
                : Component.literal(text)).getVisualOrderText());
    }

    private void scrollTo(int start) {
        first = Math.clamp(start, 0, Math.max(0, lines.size() - visible));
        for (int i = 0; i < fields.size(); i++) {
            var field = fields.get(i);
            field.visible = i >= first && i < first + visible;
            field.setY(rowTop(i) + 6);
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scrollTo(first - (int) Math.signum(vertical));
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && x >= left + 6 && x < left + panelWidth - 6 && y >= rowTop(first) && y < rowTop(first + visible)) {
            int index = first + (int) (y - rowTop(first)) / ROW;
            if (index >= lines.size()) index = lines.size() - 1;
            if (x < left + 28 && index < lines.size() - 1 && y < rowTop(index) + ROW) {
                var line = lines.get(index);
                lines.set(index, new Line(line.text(), !line.checked()));
                style(index);
                return true;
            }
            active = index;
            var field = fields.get(index);
            setFocused(field);
            field.mouseClicked(Math.clamp(x, field.getX(), field.getX() + field.getWidth() - 1), field.getY() + 4, button);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        int index = fields.indexOf(getFocused());
        if (index < 0) return super.keyPressed(key, scan, modifiers);
        active = index;
        var field = fields.get(active);
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (lines.size() == ClipboardNotes.MAX_LINES) return true;
            String text = field.getValue();
            int cursor = field.getCursorPosition();
            lines.set(active, new Line(text.substring(0, cursor), lines.get(active).checked()));
            lines.add(++active, new Line(text.substring(cursor), false));
            rebuildWidgets();
            fields.get(active).moveCursorToStart(false);
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE && field.getCursorPosition() == 0 && active > 0 && field.getHighlighted().isEmpty()) {
            var previous = lines.get(active - 1);
            String joined = previous.text() + field.getValue();
            if (joined.length() <= ClipboardNotes.MAX_LENGTH) {
                lines.remove(active--);
                lines.set(active, new Line(joined, active < lines.size() - 1 && previous.checked()));
                rebuildWidgets();
                fields.get(active).moveCursorTo(previous.text().length(), false);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP) {
            active = Math.clamp(active + (key == GLFW.GLFW_KEY_DOWN ? 1 : -1), 0, lines.size() - 1);
            scrollTo(Math.clamp(first, Math.max(0, active - visible + 1), active));
            setFocused(fields.get(active));
            fields.get(active).moveCursorTo(field.getCursorPosition(), false);
            return true;
        }
        if (active < first || active >= first + visible) scrollTo(active);
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        super.renderBackground(g, mx, my, partial);
        int right = left + panelWidth;
        ModGuiStyle.panel(g, left, top, panelWidth, bottom() - top);
        g.drawString(font, title, left + 10, top + 11, INK, false);
        String count = lines.stream().filter(Line::checked).count() + " / " + (lines.size() - 1);
        g.drawString(font, count, right - 10 - font.width(count), top + 11, INK, false);
        int end = rowTop(first + visible);
        g.fill(left + 6, top + 28, right - 6, end + 3, 0xFF777671);
        g.fill(left + 7, top + 29, right - 7, end + 2, 0xFFFFF9E8);
        g.fill(left + 26, top + 29, left + 27, end + 2, 0xFFE8B5A5);
        for (int i = first; i < first + visible; i++) {
            int y = rowTop(i);
            g.fill(left + 8, y + ROW - 1, right - 8, y + ROW, 0xFFD2DAD9);
            if (i >= lines.size()) continue;
            if (fields.get(i).isFocused()) g.fill(left + 28, y, right - 10, y + ROW - 1, 0x2262A7CC);
            if (i == lines.size() - 1) continue;
            int x = left + 12;
            boolean checked = lines.get(i).checked();
            g.fill(x, y + 4, x + 10, y + 14, checked ? 0xFF327B64 : 0xFF69777D);
            if (checked) {
                for (int n = 0; n < 3; n++) g.fill(x + 1 + n, y + 8 + n, x + 2 + n, y + 10 + n, -1);
                for (int n = 0; n < 5; n++) g.fill(x + 4 + n, y + 10 - n, x + 5 + n, y + 12 - n, -1);
            } else g.fill(x + 1, y + 5, x + 9, y + 13, 0xFFFFF9E8);
        }
        if (lines.size() > visible) {
            int track = visible * ROW;
            int start = rowTop(first) + track * first / lines.size();
            g.fill(right - 11, start, right - 8, start + track * visible / lines.size(), 0xFF798893);
        }
        g.drawString(font, Component.translatable(lines.size() == ClipboardNotes.MAX_LINES ?
                "screen.orionstech.clipboard.full" : "screen.orionstech.clipboard.hint"), left + 10, bottom() - 20, INK, false);
    }

    @Override public void removed() {
        if (minecraft.getConnection() != null)
            PacketDistributor.sendToServer(new ClipboardNotes(packet.hand(), packet.session(), List.copyOf(lines)));
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }
}
