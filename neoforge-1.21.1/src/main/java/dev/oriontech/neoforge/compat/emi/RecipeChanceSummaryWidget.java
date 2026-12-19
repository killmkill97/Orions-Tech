package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import java.util.*;

/** Shows the chance outputs at the voltage selected in the recipe energy widget. */
public final class RecipeChanceSummaryWidget extends Widget {
    private final Bounds bounds;
    private final List<ProcessingRecipe.ChanceOutput> outputs;
    private final RecipeEnergyWidget energy;
    public RecipeChanceSummaryWidget(int y,List<ProcessingRecipe.ChanceOutput> outputs,RecipeEnergyWidget energy){
        bounds=new Bounds(0,y,176,12);this.outputs=List.copyOf(outputs);this.energy=energy;
    }
    @Override public Bounds getBounds(){return bounds;}
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float delta){
        var tier=energy.selectedTier();
        var chances=outputs.stream().map(output->format(output.chanceAt(tier))).toList();
        graphics.drawString(Minecraft.getInstance().font,Component.translatable("emi.orionstech.machine.chance_summary",tier.label(),String.join(" / ",chances)),8,bounds.y(),0xFF404040,false);
    }
    private static String format(double chance){
        double percent=chance*100;return String.format(Locale.ROOT,Math.abs(percent-Math.rint(percent))<0.000001?"%.0f%%":"%.1f%%",percent);
    }
}
