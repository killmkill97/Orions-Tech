package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.battery.BatteryBufferMenu;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class BatteryBufferScreen extends AbstractContainerScreen<BatteryBufferMenu> {
    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.ROOT);

    public BatteryBufferScreen(BatteryBufferMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageHeight = 210;
        inventoryLabelY = 116;
    }

    @Override protected void init() {
        super.init();
        topPos = Math.min(topPos, Math.max(0, height - imageHeight - 23));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.orionstech.battery_buffer." + key, args);
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(g, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(g, leftPos + slot.x, topPos + slot.y);
        int x = leftPos + 9, y = topPos + 62;
        g.fill(x - 1, y - 1, x + 159, y + 9, ModGuiStyle.SLOT_BORDER);
        g.fill(x, y, x + 158, y + 8, 0xFF28353D);
        long max = menu.capacity(), amount = menu.stored();
        int fill = amount > max ? 158 : max == 0 ? 0 : (int)(158.0 * amount / max);
        g.fill(x, y, x + fill, y + 8, amount > max ? 0xFFE17452 : 0xFF58BCE5);
    }

    private void centered(GuiGraphics g, String label, int y, int color) {
        int width = font.width(label);
        float scale = Math.min(1f, 160f / Math.max(1, width));
        g.pose().pushPose();
        g.pose().translate((imageWidth - width * scale) / 2, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        long max = menu.capacity(), amount = menu.stored();
        centered(g, numbers.format(amount) + " / " + numbers.format(max) + " FE", 75, 0xFF303030);
        centered(g, text("limits", menu.amps()).getString(), 88, 0xFF303030);
        if (amount > max) centered(g, text("over").getString(), 101, 0xFF9C2417);
        else if (max == 0) centered(g, text("empty").getString(), 101, 0xFF555555);
        else if (menu.paused()) centered(g, text("paused").getString(), 101, 0xFF885312);
        else centered(g, numbers.format(menu.voltage()) + " V", 101, 0xFF165773);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        if (isHovering(8, 60, 160, 24, mx, my)) {
            g.renderComponentTooltip(font, List.of(text("portable", numbers.format(menu.stored() - menu.reserve())),
                    text("reserve", numbers.format(menu.reserve())), text("capacity", numbers.format(menu.capacity()))), mx, my);
        } else if (isHovering(8, 85, 160, 25, mx, my)) {
            g.renderComponentTooltip(font, List.of(text("rates", numbers.format(menu.voltage() * menu.amps())),
                    text("faces"), text("wrench")), mx, my);
        } else renderTooltip(g, mx, my);
    }
}
