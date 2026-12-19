package dev.spacedcore.client;

import dev.spacedcore.space.CelestialMass;
import dev.spacedcore.space.PlanetOreProfile;
import dev.spacedcore.space.PlanetOreVein;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Scrollable observatory sub-screen showing a planet's persistent grouped ore reserves. */
public final class PlanetOreProfileScreen extends Screen {
    private static final int ROW_HEIGHT = 52;

    private final Screen parent;
    private final Component planetName;
    private final PlanetOreProfile profile;
    private int scroll;
    private boolean draggingScrollbar;

    public PlanetOreProfileScreen(Screen parent, Component planetName, PlanetOreProfile profile) {
        super(Component.translatable("screen.spaced_core.ore_profile.title", planetName));
        this.parent = parent;
        this.planetName = planetName;
        this.profile = profile;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xF5080B12);
        int panelLeft = Math.max(12, this.width / 2 - 190);
        int panelRight = Math.min(this.width - 12, this.width / 2 + 190);
        int listTop = 54;
        int listBottom = this.height - 28;
        graphics.fill(panelLeft - 6, 12, panelRight + 6, this.height - 12, 0xFF111722);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFE69A);
        graphics.drawCenteredString(
                this.font,
                Component.translatable(
                        "screen.spaced_core.ore_profile.total_reserve",
                        CelestialMass.Unit.TONNE.format(this.profile.totalReserveKilograms()),
                        this.profile.veins().size()
                ),
                this.width / 2,
                36,
                0x9CB2C9
        );

        graphics.enableScissor(panelLeft, listTop, panelRight - 12, listBottom);
        int firstY = listTop - this.scroll;
        for (int index = 0; index < this.profile.veins().size(); index++) {
            PlanetOreVein vein = this.profile.veins().get(index);
            int y = firstY + index * ROW_HEIGHT;
            if (y + ROW_HEIGHT < listTop || y >= listBottom) {
                continue;
            }
            int rarityColor = switch (vein.rarity()) {
                case COMMON -> 0xD8D8D8;
                case UNCOMMON -> 0x79D98B;
                case RARE -> 0x78AFFF;
                case VERY_RARE -> 0xD486FF;
            };
            graphics.fill(panelLeft + 2, y + 1, panelRight - 14, y + ROW_HEIGHT - 3, 0xC0182230);
            graphics.drawString(
                    this.font,
                    Component.translatable("ore_vein.spaced_core." + vein.id()),
                    panelLeft + 8,
                    y + 5,
                    rarityColor,
                    false
            );
            String percentage = String.format(Locale.ROOT, "%.2f", vein.shareBasisPoints() / 100.0D)
                    .replaceAll("0+$", "").replaceAll("\\.$", "");
            graphics.drawString(
                    this.font,
                    Component.translatable(
                            "screen.spaced_core.ore_profile.distribution",
                            Component.translatable("ore_rarity.spaced_core." + vein.rarity().id()),
                            percentage
                    ),
                    panelLeft + 8,
                    y + 17,
                    0xAAB8C8,
                    false
            );
            graphics.drawString(
                    this.font,
                    Component.translatable(
                            "screen.spaced_core.ore_profile.mass_and_items",
                            CelestialMass.Unit.TONNE.format(vein.massKilograms()),
                            CelestialMass.formatCount(vein.massKilograms())
                    ),
                    panelLeft + 8,
                    y + 29,
                    0xFFD77A,
                    false
            );
            graphics.drawString(this.font, materialList(vein), panelLeft + 8, y + 41, 0x8EC8FF, false);
        }
        graphics.disableScissor();
        this.renderScrollbar(graphics, panelRight, listTop, listBottom);
        graphics.drawCenteredString(
                this.font,
                Component.translatable("screen.spaced_core.ore_profile.close_hint"),
                this.width / 2,
                this.height - 21,
                0x718096
        );
        // This screen is fully opaque and has no widgets. Calling Screen#render here
        // applies vanilla's configurable menu-background blur over the finished panel.
    }

    private static Component materialList(PlanetOreVein vein) {
        MutableComponent result = Component.translatable("screen.spaced_core.ore_profile.materials");
        for (int index = 0; index < vein.materials().size(); index++) {
            if (index > 0) {
                result.append(Component.literal(" / "));
            }
            result.append(Component.translatable("ore_material.spaced_core." + vein.materials().get(index)));
        }
        return result;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maximum = this.maximumScroll();
        this.scroll = Math.max(0, Math.min(maximum, this.scroll + (scrollY < 0.0D ? 28 : -28)));
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.scrollbarContains(mouseX, mouseY)) {
            this.draggingScrollbar = true;
            this.updateScrollFromMouse(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && this.draggingScrollbar) {
            this.updateScrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.draggingScrollbar) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void renderScrollbar(GuiGraphics graphics, int panelRight, int listTop, int listBottom) {
        int trackLeft = panelRight - 9;
        int trackTop = listTop + 2;
        int trackBottom = listBottom - 2;
        graphics.fill(trackLeft, trackTop, trackLeft + 5, trackBottom, 0xFF080C13);
        int trackHeight = trackBottom - trackTop;
        int contentHeight = Math.max(1, this.profile.veins().size() * ROW_HEIGHT);
        int visibleHeight = Math.max(1, listBottom - listTop);
        int thumbHeight = this.maximumScroll() == 0
                ? trackHeight
                : Math.max(18, trackHeight * visibleHeight / contentHeight);
        int thumbTop = this.maximumScroll() == 0
                ? trackTop
                : trackTop + (trackHeight - thumbHeight) * this.scroll / this.maximumScroll();
        graphics.fill(trackLeft, thumbTop, trackLeft + 5, thumbTop + thumbHeight, 0xFF7891AD);
    }

    private boolean scrollbarContains(double mouseX, double mouseY) {
        int panelRight = Math.min(this.width - 12, this.width / 2 + 190);
        return mouseX >= panelRight - 13 && mouseX < panelRight
                && mouseY >= 54 && mouseY < this.height - 28;
    }

    private void updateScrollFromMouse(double mouseY) {
        int trackTop = 56;
        int trackBottom = this.height - 30;
        double fraction = Math.max(0.0D, Math.min(1.0D,
                (mouseY - trackTop) / Math.max(1.0D, trackBottom - trackTop)
        ));
        this.scroll = (int) Math.round(this.maximumScroll() * fraction);
    }

    private int maximumScroll() {
        int visibleHeight = Math.max(1, this.height - 82);
        return Math.max(0, this.profile.veins().size() * ROW_HEIGHT - visibleHeight);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
