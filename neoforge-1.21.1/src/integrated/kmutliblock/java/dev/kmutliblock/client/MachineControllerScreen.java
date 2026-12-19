package dev.kmutliblock.client;

import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.oriontech.neoforge.registry.ModCnc;
import dev.kmutliblock.menu.MachineControllerMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

/** Displays controller formation and recipe progress. */
public final class MachineControllerScreen extends AbstractContainerScreen<MachineControllerMenu> {
    private static final int TEXT_COLOR = MultiblockTerminal.TEXT;
    private Button normal, magnified;

    public MachineControllerScreen(MachineControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 300;
        this.imageHeight = 154;
    }

    @Override
    protected void init() {
        super.init();
        if (!menu.isCnc()) return;
        for (var view : ModCnc.View.values()) {
            choice(view.ordinal(), 73, view.key(), view.ordinal(), () -> menu.cncView() == view);
        }
        normal = choice(1, 119, "normal", MachineControllerMenu.CNC_NORMAL, () -> !menu.cncMagnified());
        magnified = choice(2, 119, "magnified", MachineControllerMenu.CNC_MAGNIFIED, menu::cncMagnified);
        updateScaleButtons();
    }

    private Button choice(int column, int row, String key, int id, java.util.function.BooleanSupplier selected) {
        return addRenderableWidget(new Button(leftPos + 16 + column * 91, topPos + row, 86, 22,
                Component.translatable("gui.orionstech.cnc." + key),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id),
                message -> message.get()) {
            @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                boolean activeChoice = selected.getAsBoolean();
                int x = getX(), y = getY();
                int accent = activeChoice ? 0xFF80DEFF : TEXT_COLOR;
                g.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFF344653
                        : activeChoice ? 0xFF183443 : 0xFF202428);
                if (activeChoice) g.fill(x, y + height - 2, x + width, y + height, 0xFF55BCE8);
                g.drawString(font, getMessage(), x + (width - font.width(getMessage())) / 2,
                        y + (height - font.lineHeight) / 2, accent, false);
            }
        });
    }

    private void updateScaleButtons() {
        if (normal != null) normal.visible = magnified.visible = menu.cncView() == ModCnc.View.LOCAL_GROUP;
    }

    @Override protected void containerTick() {
        super.containerTick();
        updateScaleButtons();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MultiblockTerminal.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        if (menu.isS7Entities() || menu.isCnc()) return;
        MultiblockTerminal.progress(graphics, leftPos + 16, topPos + imageHeight - 28, imageWidth - 32,
                menu.progress(), menu.duration());
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(graphics, font, title);
        if (menu.isCnc()) {
            graphics.drawString(font, menu.cncStatus(), 16, 36, TEXT_COLOR, false);
            graphics.drawString(font, Component.translatable("gui.orionstech.cnc.view"), 16, 57, TEXT_COLOR, false);
            Component info = Component.translatable("gui.orionstech.cnc." + menu.cncView().key() + ".info");
            graphics.drawWordWrap(font, info, 16, 102, imageWidth - 32, TEXT_COLOR);
            if (menu.cncView() == ModCnc.View.LOCAL_GROUP) {
                graphics.drawString(font, Component.translatable("gui.orionstech.cnc.scale"), 16, 126, TEXT_COLOR, false);
            }
            return;
        }
        boolean formed = this.menu.isFormed();
        graphics.drawString(this.font,
                Component.translatable(formed ? "screen.kmutliblock.machine_controller.formed"
                        : "screen.kmutliblock.machine_controller.unformed"),
                16, 36, TEXT_COLOR, false);

        if (menu.isS7Entities()) {
            graphics.drawString(font, Component.translatable("gui.orionstech.s7_entities.source"), 16, 52, TEXT_COLOR, false);
            return;
        }
        String recipe = this.menu.recipeId();
        Component recipeName = recipe.isEmpty()
                ? Component.translatable("screen.kmutliblock.machine_controller.idle")
                : Component.literal(recipe);
        graphics.drawString(this.font,
                Component.translatable("screen.kmutliblock.machine_controller.recipe", recipeName),
                16, 52, TEXT_COLOR, false);

        String remaining = !recipe.isEmpty() && this.menu.duration() > 0
                ? MultiblockTerminal.seconds(menu.remainingTicks()) : "—";
        graphics.drawString(this.font,
                Component.translatable("screen.kmutliblock.machine_controller.remaining", remaining),
                16, 68, TEXT_COLOR, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        String status = this.menu.statusMessage();
        if (!menu.isCnc() && !status.isEmpty()) {
            List<FormattedCharSequence> lines = this.font.split(Component.literal(status), this.imageWidth - 32);
            int y = this.topPos + 85;
            for (FormattedCharSequence line : lines.stream().limit(3).toList()) {
                graphics.drawString(this.font, line, this.leftPos + 16, y, TEXT_COLOR, false);
                y += 11;
            }
        }
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
