package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Shared black terminal and overclock tab for the engraver and vacuum cooler. */
public final class RecipeMultiblockScreen extends VoltageMachineScreen<RecipeMultiblockMenu> {
    private static final int TEXT = MultiblockTerminal.TEXT;

    public RecipeMultiblockScreen(RecipeMultiblockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 300;
        imageHeight = 160;
    }

    @Override protected int tier() { return Math.clamp(menu.value(3), 0, PowerTier.values().length - 1); }
    @Override protected int maximum() { return Math.clamp(menu.value(4), 0, PowerTier.values().length - 1); }
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MultiblockTerminal.panel(graphics, leftPos, topPos, imageWidth, imageHeight);

        MultiblockTerminal.progress(graphics, leftPos + 16, topPos + 132, imageWidth - 32, menu.value(1), menu.value(2));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(graphics, font, title);
        int y = 36;
        graphics.drawString(font, Component.translatable("screen.orionstech.ebf.formation")
                .append(Component.translatable(menu.value(0) > 0
                        ? "screen.orionstech.ebf.formed" : "screen.orionstech.ebf.unformed")), 16, y, TEXT, false);
        y += 16;
        graphics.drawString(font, Component.translatable("screen.orionstech.ebf.status." + Math.clamp(menu.value(5), 0, 7)),
                16, y, TEXT, false);
        y += 16;
        graphics.drawString(font, menu.chemicalReactor()
                ? Component.translatable("screen.orionstech.lcr.coil_grade", menu.value(9))
                : Component.translatable(menu.vacuumCooler()
                ? "screen.orionstech.recipe_multiblock.vacuum" : "screen.orionstech.recipe_multiblock.laser"),
                16, y, TEXT, false);
        y += 16;

        int baseDuration = Math.max(0, menu.value(2));
        int speed = Math.max(1, menu.value(6));
        if (baseDuration > 0) {
            int duration = (baseDuration + speed - 1) / speed;
            int progress = Math.clamp(menu.value(1), 0, baseDuration) / speed;
            long remainingTicks = Math.max(0L, (long) baseDuration - menu.value(1));
            remainingTicks = (remainingTicks + speed - 1) / speed;
            String elapsed = MultiblockTerminal.seconds(progress);
            String total = MultiblockTerminal.seconds(duration);
            String remaining = MultiblockTerminal.seconds(remainingTicks);
            graphics.drawString(font, Component.translatable("screen.orionstech.ebf.progress", elapsed, total), 16, y, TEXT, false);
            y += 16;
            graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.remaining", remaining),
                    16, y, TEXT, false);
        } else {
            graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.remaining", "--"),
                    16, y, TEXT, false);
        }

        long power = (menu.value(7) & 0xFFFFL) | ((menu.value(8) & 0xFFFFL) << 16);
        String profile = PowerTier.values()[tier()].label() + "  /  " + power + " FE/t";
        graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.power", profile),
                16, 116, TEXT, false);
    }

}
