package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.me.module.MachineModule;
import dev.oriontech.neoforge.me.module.ModuleMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class ModuleScreen extends AbstractContainerScreen<ModuleMenu> {
    private final boolean hasAe2=ModList.get().isLoaded("ae2");

    public ModuleScreen(ModuleMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageHeight=192;inventoryLabelY=99;
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
        for(var slot:menu.slots)ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);
    }
    @Override protected void renderSlotContents(GuiGraphics g,ItemStack stack,Slot slot,@Nullable String count){
        if(hasAe2 && slot.index<MachineModule.SLOTS && !stack.isEmpty())stack=PatternIcons.output(stack);
        super.renderSlotContents(g,stack,slot,count);
    }
    // AE2 supplies a cached primary output icon for both items and fluids.
    private static final class PatternIcons {
        static ItemStack output(ItemStack stack){
            if(stack.getItem() instanceof appeng.crafting.pattern.EncodedPatternItem<?> pattern){
                var output=pattern.getOutput(stack);
                if(!output.isEmpty())return output;
            }
            return stack;
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        super.renderLabels(g,x,y);
        int flags=menu.flags();
        String state=(flags&8)!=0?"returning":(flags&4)!=0?"queued":(flags&2)!=0?"working":(flags&1)!=0?"ready":"offline";
        var label=Component.translatable("gui.orionstech.module."+state);
        g.drawString(font,label,imageWidth-8-font.width(label),inventoryLabelY,0x404040,false);
    }
    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack){
        var lines=super.getTooltipFromContainerItem(stack);
        if(hoveredSlot==null || hoveredSlot.index>=MachineModule.SLOTS)return lines;
        int issue=menu.issue(hoveredSlot.index);
        if(issue==0)return lines;
        var details=new ArrayList<>(lines);
        details.add(Component.translatable("gui.orionstech.module."+(issue==1?"unmatched":"conflict")).withStyle(net.minecraft.ChatFormatting.YELLOW));
        return details;
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
    }
}
