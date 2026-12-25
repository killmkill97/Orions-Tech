package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.filter.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** Virtual fluid slots share the item lock's mode but never invoke a real container click. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class FluidSlotFilterClient {
    private static Component text(String key){return Component.translatable("gui.orionstech.slot_filter."+key);}
    private static CompoundTag entry(int id){return SlotFilterClient.filterData().getCompound(Integer.toString(id));}
    private static FluidSlotRule rule(int id){return FluidSlotRule.load(entry(id),Minecraft.getInstance().level.registryAccess());}
    private static FluidStack current(int id){return FluidStack.parseOptional(Minecraft.getInstance().level.registryAccess(),entry(id).getCompound("current"));}
    private static Integer hit(AbstractContainerScreen<?> screen,double x,double y){
        for(String key:SlotFilterClient.filterData().getAllKeys())try{int id=Integer.parseInt(key);if(id>=0)continue;var t=entry(id);int sx=screen.getGuiLeft()+t.getInt("x"),sy=screen.getGuiTop()+t.getInt("y");if(x>=sx&&x<sx+16&&y>=sy&&y<sy+16)return id;}catch(NumberFormatException ignored){}return null;
    }
    private static void send(AbstractContainerScreen<?> screen,int id,FluidSlotRule rule){
        if (SlotFilterClient.editing(screen)) PacketDistributor.sendToServer(new FilterPackets.Edit(screen.getMenu().containerId,id,rule.save(Minecraft.getInstance().level.registryAccess())));
    }
    public static boolean drop(AbstractContainerScreen<?> screen,FluidStack fluid,int x,int y){if(!SlotFilterClient.editing(screen)||fluid.isEmpty())return false;var id=hit(screen,x,y);if(id==null)return false;send(screen,id,new FluidSlotRule(2,fluid,true,false,""));return true;}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void click(ScreenEvent.MouseButtonPressed.Pre event){
        if(!SlotFilterClient.editing(event.getScreen())||event.getButton()>1)return;
        var screen=(AbstractContainerScreen<?>)event.getScreen();var id=hit(screen,event.getMouseX(),event.getMouseY());if(id==null)return;
        SlotFilterClient.consume(event);
        if(Screen.hasShiftDown()){send(screen,id,FluidSlotRule.NONE);return;}
        var old=rule(id);var held=FluidUtil.getFluidContained(screen.getMenu().getCarried()).orElse(FluidStack.EMPTY);var stored=current(id);
        var exemplar=!held.isEmpty()?held:!stored.isEmpty()?stored:old.exemplar();
        if(Screen.hasControlDown()){
            if(!exemplar.isEmpty())Minecraft.getInstance().pushGuiLayer(new FilterComparisonScreen("match_fluid",
                    old.mode()!=2 || old.fluid(), old.components(), old.keys(), (fluid, components, keys) ->
                    send(screen, id, new FluidSlotRule(2, exemplar, fluid, components, keys))));
            return;
        }
        if(old.mode()!=0)return;
        // An empty slot without a carried fluid becomes BLOCKED, never an invisible unrestricted slot.
        send(screen,id,exemplar.isEmpty()?new FluidSlotRule(1,FluidStack.EMPTY,true,false,""):new FluidSlotRule(2,exemplar,true,false,""));
    }
    /** The screen renders a single tooltip with both the actual tank data and the filter. */
    public static List<Component> tooltip(AbstractContainerScreen<?> screen,int slot,List<Component> lines){
        if(!SlotFilterClient.supported(screen)||!SlotFilterClient.filterData().contains(Integer.toString(~slot)))return lines;
        var filter=rule(~slot);
        if(filter.mode()==0&&!SlotFilterClient.editing(screen))return lines;
        var combined=new ArrayList<>(lines);
        if(filter.mode()==2)combined.add(text("fluid").copy().append(": ").append(filter.exemplar().getHoverName()));
        else combined.add(text(filter.mode()==1?"blocked":"none"));
        if (!SlotFilterClient.readOnly()) combined.add(text("fluid_help"));
        return combined;
    }
    static void draw(AbstractContainerScreen<?> screen, GuiGraphics g) {
        for (String key : SlotFilterClient.filterData().getAllKeys()) {
            int id = Integer.parseInt(key);
            if (id >= 0) continue;
            var rule = rule(id);
            var tag = entry(id);
            int x = tag.getInt("x"), y = tag.getInt("y");
            if (rule.mode() == 2 && current(id).isEmpty())
                FluidTankScreen.drawFluid(g, rule.exemplar(), x, y, 16, 16, 1, 0.48F);
            SlotFilterClient.outline(g, x, y, rule.mode(), SlotFilterClient.editing(screen));
        }
    }

    private FluidSlotFilterClient(){}
}
