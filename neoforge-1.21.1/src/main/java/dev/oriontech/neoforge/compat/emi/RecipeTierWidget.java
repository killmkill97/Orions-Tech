package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 소비량은 각 레시피가 제공한다. 증기를 전기로 임의 환산하지 않는다. */
public final class RecipeTierWidget extends Widget {
    public enum Tier { ST, LV, MV, HV, EV, IV, LuV }

    private final Bounds bounds;
    private final Map<Tier, Component> consumption;
    private final List<Tier> supported;
    private int selected;

    public RecipeTierWidget(int x, int y, Map<Tier, Component> consumption) {
        bounds = new Bounds(x, y, 30, 16);
        this.consumption = Map.copyOf(consumption);
        supported = java.util.Arrays.stream(Tier.values()).filter(consumption::containsKey).toList();
        if(supported.isEmpty())throw new IllegalArgumentException("Recipe tier widget requires a supported tier");
    }

    @Override
    public Bounds getBounds() { return bounds; }

    public Tier selectedTier() { return supported.get(selected); }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        Tier tier = selectedTier();
        graphics.drawCenteredString(Minecraft.getInstance().font, tier.name(),
                bounds.x() + bounds.width() / 2, bounds.y() + 4,
                dev.oriontech.neoforge.client.TierColors.color(tier.name()));
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        List<ClientTooltipComponent> result = new ArrayList<>();
        result.add(ClientTooltipComponent.create(Component.literal(selectedTier().name()).withColor(dev.oriontech.neoforge.client.TierColors.color(selectedTier().name()) & 0xFFFFFF).getVisualOrderText()));
        Component rate = consumption.get(selectedTier());
        result.add(ClientTooltipComponent.create(rate.getVisualOrderText()));
        result.add(ClientTooltipComponent.create(Component.translatable("emi.orionstech.tier.controls").getVisualOrderText()));
        return result;
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (!bounds.contains(mouseX, mouseY) || (button != 0 && button != 1)) return false;
        selected = Math.max(0, Math.min(supported.size() - 1, selected + (button == 0 ? 1 : -1)));
        return true;
    }
}
