package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.widget.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import java.util.*;

/** 선택 전압의 실제 정수 틱 수와 틱당 소비량을 함께 표시한다. */
public final class RecipeEnergyWidget extends Widget {
    public record Usage(long fePerTick,int ticks) {
        public Usage { if(fePerTick<0||ticks<1)throw new IllegalArgumentException("Invalid recipe energy usage"); }
        public long totalFe(){return Math.multiplyExact(fePerTick,(long)ticks);}
    }
    private final Bounds bounds;
    private final Map<RecipeTierWidget.Tier,Usage> usages;
    private final RecipeTierWidget selector;
    public RecipeEnergyWidget(int y,Map<RecipeTierWidget.Tier,Usage> usages) {
        bounds=new Bounds(0,y,176,42);this.usages=Map.copyOf(usages);
        var tooltips=new EnumMap<RecipeTierWidget.Tier,Component>(RecipeTierWidget.Tier.class);
        usages.forEach((tier,usage)->tooltips.put(tier,Component.translatable("emi.orionstech.machine.power",usage.fePerTick())));
        selector=new RecipeTierWidget(136,y+24,tooltips);
    }
    public Usage selectedUsage(){return usages.get(selector.selectedTier());}
    public dev.oriontech.neoforge.machine.PowerTier selectedTier(){return dev.oriontech.neoforge.machine.PowerTier.valueOf(selector.selectedTier().name().toUpperCase(Locale.ROOT));}
    @Override public Bounds getBounds(){return bounds;}
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta) {
        var usage=selectedUsage();var font=Minecraft.getInstance().font;
        g.drawString(font,Component.translatable("emi.orionstech.machine.power",usage.fePerTick()),8,bounds.y(),0xFF404040,false);
        g.drawString(font,Component.translatable("emi.orionstech.machine.total_energy",usage.totalFe()),8,bounds.y()+12,0xFF404040,false);
        g.drawString(font,Component.translatable("emi.orionstech.machine.duration",usage.ticks()),8,bounds.y()+24,0xFF404040,false);
        selector.render(g,mouseX,mouseY,delta);
    }
    @Override public boolean mouseClicked(int x,int y,int button){return selector.mouseClicked(x,y,button);}
    @Override public List<ClientTooltipComponent> getTooltip(int x,int y){return selector.getBounds().contains(x,y)?selector.getTooltip(x,y):List.of();}
}
