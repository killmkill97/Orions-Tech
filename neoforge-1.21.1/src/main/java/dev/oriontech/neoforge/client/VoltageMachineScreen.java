package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.machine.MachineGuiConfig;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Shared voltage selector. Tier IDs remain absolute, including machines that start above LV. */
public abstract class VoltageMachineScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    private static final int TIER_TAB_SIZE = 24;
    private static final int TIER_PANEL_WIDTH = 116;
    private static final int TIER_ROW_HEIGHT = 20;
    private static final int TEXT = 0xFF404040;
    private static final int HOVER = 0x40FFFFFF;
    private boolean tierSelectorOpen;
    private static final PowerTier[] TIERS = PowerTier.values();
    private long transitionStart;
    private float transitionFrom;

    protected VoltageMachineScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    protected abstract int maximum();
    protected abstract int tier();
    protected int minimum() { return 0; }
    protected int headerReservedWidth() { return 8; }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        renderTierSelector(graphics, mouseX, mouseY);
        graphics.pose().popPose();
        if (!SlotFilterClient.readOnly() && overTierSelector(mouseX, mouseY) && !tierSelectorOpen && expansion() == 0) {
            graphics.renderTooltip(font, Component.translatable("screen.orionstech.machine.tier_help"), mouseX, mouseY);
        }
    }

    private float expansion() {
        float target = tierSelectorOpen ? 1 : 0;
        int duration = MachineGuiConfig.VOLTAGE_ANIMATION_MS.get();
        if (duration == 0 || target == transitionFrom) return target;
        float t = Math.clamp((Util.getMillis() - transitionStart) / (float) duration, 0f, 1f);
        float remaining = 1 - t;
        return target + (transitionFrom - target) * remaining * remaining * remaining;
    }

    private void setTierSelectorOpen(boolean open) {
        if (open == tierSelectorOpen) return;
        transitionFrom = expansion();
        transitionStart = Util.getMillis();
        tierSelectorOpen = open;
    }

    // On narrow screens the terminal's header has more room than the left margin.
    private boolean inHeader() { return leftPos < 72; }
    private int panelRight() { return inHeader() ? leftPos + imageWidth - headerReservedWidth() : leftPos - 4; }
    private int panelTop() {
        if (inHeader()) return Math.max(2, topPos + 2);
        return SlotFilterClient.buttonY(this) + 28;
    }
    private int fullWidth() { return Math.clamp(panelRight() - 4, TIER_TAB_SIZE, TIER_PANEL_WIDTH); }
    private int fullHeight() { return TIER_TAB_SIZE + Math.max(0, maximum() - minimum() + 1) * TIER_ROW_HEIGHT + 4; }

    // Reserve the entire destination before the first frame, and release it only after closing.
    public ScreenRectangle voltageBounds() {
        boolean extended = tierSelectorOpen || expansion() > 0;
        int w = extended ? fullWidth() : TIER_TAB_SIZE;
        return new ScreenRectangle(panelRight() - w, panelTop(), w, extended ? fullHeight() : TIER_TAB_SIZE);
    }

    protected final boolean overTierSelector(double x, double y) {
        var bounds = voltageBounds();
        return x >= bounds.left() && x < bounds.right() && y >= bounds.top() && y < bounds.bottom();
    }

    private void renderTierSelector(GuiGraphics g, int mouseX, int mouseY) {
        float amount = expansion();
        int right = panelRight(), y = panelTop();
        int w = TIER_TAB_SIZE + Math.round((fullWidth() - TIER_TAB_SIZE) * amount);
        int h = TIER_TAB_SIZE + Math.round((fullHeight() - TIER_TAB_SIZE) * amount);
        int x = right - w;
        int left = right - fullWidth();
        ModGuiStyle.panel(g, x, y, w, h);
        int inset = ModGuiStyle.BORDER_WIDTH;
        g.enableScissor(x + inset, y + inset, right - inset, y + h - inset);
        try {
            int current = tier();
            String selected = current < minimum() ? "--" : TIERS[Math.min(current, TIERS.length - 1)].label();
            int accent = current < minimum() ? 0xFFAAAAAA : TierColors.color(selected);
            boolean hovered = mouseX >= x && mouseX < right && mouseY >= y && mouseY < y + TIER_TAB_SIZE;
            if (hovered) g.fill(x + inset, y + inset, right - inset, y + TIER_TAB_SIZE - inset, HOVER);
            g.drawCenteredString(font, selected, right - 12, y + 8, accent);
            g.fill(right - 20, y + 19, right - 4, y + 20, accent);
            if (amount == 0) return;
            var title = Component.translatable("screen.orionstech.machine.tier");
            float scale = Math.min(1f, (fullWidth() - 32f) / Math.max(1, font.width(title)));
            g.pose().pushPose();
            g.pose().translate(left + 6, y + 12 - 4 * scale, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, title, 0, 0, TEXT, false);
            g.pose().popPose();
            for (int i = minimum(); i <= maximum(); i++) {
                PowerTier tier = TIERS[i];
                int row = y + TIER_TAB_SIZE + (i - minimum()) * TIER_ROW_HEIGHT;
                if (row >= y + h) break;
                boolean active = i == current;
                boolean over = mouseX >= left + 4 && mouseX < right - 4 && mouseY >= row && mouseY < row + TIER_ROW_HEIGHT;
                int color = TierColors.color(tier.label());
                if (active) {
                    g.fill(left + 4, row, right - 4, row + TIER_ROW_HEIGHT - 1, ModGuiStyle.SLOT_BACKGROUND);
                    g.fill(left + 4, row, left + 6, row + TIER_ROW_HEIGHT - 1, color);
                }
                if (over) g.fill(left + 4, row, right - 4, row + TIER_ROW_HEIGHT - 1, HOVER);
                int start = left + (fullWidth() < 76 ? 7 : 9);
                g.drawString(font, tier.label(), start, row + 6, color, true);
                String volts = tier.voltage() + " V";
                if (font.width(volts) + font.width(tier.label()) + 20 > fullWidth()) volts = tier.voltage() + "V";
                g.drawString(font, volts, right - (fullWidth() < 76 ? 6 : 8) - font.width(volts), row + 6, TEXT, false);
            }
        } finally {
            g.disableScissor();
        }
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (overTierSelector(mouseX, mouseY)) {
            if (SlotFilterClient.readOnly()) return true;
            int visibleWidth = TIER_TAB_SIZE + Math.round((fullWidth() - TIER_TAB_SIZE) * expansion());
            if (button != 0 || mouseX < panelRight() - visibleWidth) return true;
            if (mouseY < panelTop() + TIER_TAB_SIZE) {
                setTierSelectorOpen(!tierSelectorOpen);
            } else if (tierSelectorOpen) {
                int tier = minimum() + (int) ((mouseY - panelTop() - TIER_TAB_SIZE) / TIER_ROW_HEIGHT);
                int visibleHeight = Math.round((fullHeight() - TIER_TAB_SIZE) * expansion());
                if (tier <= maximum() && visibleHeight >= (tier - minimum() + 1) * TIER_ROW_HEIGHT
                        && mouseX >= panelRight() - fullWidth() + 4 && mouseX < panelRight() - 4) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, tier);
                    setTierSelectorOpen(false);
                }
            }
            return true;
        }
        setTierSelectorOpen(false);
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        return !overTierSelector(mouseX, mouseY) && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, button);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && tierSelectorOpen) {
            setTierSelectorOpen(false);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
