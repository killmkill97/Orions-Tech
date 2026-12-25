package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.oriontech.neoforge.menu.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 실제 저장 슬롯만 가로챈다. EMI·크리에이티브·해치 필터는 대상이 아니다. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class FluidClearClient {
    public record Hit(int slot,FluidStack fluid){}
    private static Screen owner;
    private static int slot=-1,sequence;
    private static long expires;
    private static boolean armed,drawingWarning;
    private static FluidStack snapshot=FluidStack.EMPTY;
    public static Hit target(Screen screen,double x,double y){
        if(!(screen instanceof AbstractContainerScreen<?> container))return null;
        x-=container.getGuiLeft();y-=container.getGuiTop();var menu=container.getMenu();
        if(menu instanceof SingleMachineMenu m){for(int i=0;i<m.kind().fluidSlots();i++){var point=m.layout().fluid(i);if(inside(x,y,point.x(),point.y()))return new Hit(i,m.fluid(i));}}
        else if(menu instanceof dev.oriontech.neoforge.boiler.BoilerMenu m){if(inside(x,y,60,43))return new Hit(0,new FluidStack(net.minecraft.world.level.material.Fluids.WATER,m.water()));if(inside(x,y,100,43))return new Hit(1,new FluidStack(dev.oriontech.neoforge.registry.ModFluids.STEAM.get(),m.steam()));}
        else if(menu instanceof dev.oriontech.neoforge.generator.GeneratorMenu m){if(inside(x,y,16,28))return new Hit(0,m.fluid());}
        else if(menu instanceof dev.oriontech.neoforge.tank.FluidTankMenu m){if(!m.creative()&&inside(x,y,80,28))return new Hit(0,m.fluid());}
        else if(menu instanceof dev.oriontech.neoforge.pump.PumpMenu m){if(inside(x,y,80,28))return new Hit(0,m.fluid());}
        else if(menu instanceof dev.kmutliblock.menu.FluidHatchMenu m){if(inside(x,y,80,28))return new Hit(0,m.fluidStack());}
        return null;
    }
    public static boolean inside(double x,double y,int left,int top){return x>=left&&x<left+16&&y>=top&&y<top+16;}
    private static void reset(){owner=null;slot=-1;armed=false;snapshot=FluidStack.EMPTY;}
    private static void cancel(){
        if(owner instanceof AbstractContainerScreen<?> screen)PacketDistributor.sendToServer(new FluidClearPayload(screen.getMenu().containerId,slot,FluidClearPayload.CANCEL,++sequence));
        reset();
    }
    public static void hover(Screen screen,double x,double y){
        if(owner==null)return;var hit=target(screen,x,y);
        if(screen!=owner||hit==null||hit.slot()!=slot||hit.fluid().isEmpty()||!FluidStack.isSameFluidSameComponents(snapshot,hit.fluid())||System.nanoTime()>=expires)cancel();
    }
    private static boolean sneakKey(){
        var mc=Minecraft.getInstance();var key=mc.options.keyShift.getKey();
        if(key.getValue()<0)return false;
        if(key.getType()==InputConstants.Type.KEYSYM)return InputConstants.isKeyDown(mc.getWindow().getWindow(),key.getValue());
        if(key.getType()==InputConstants.Type.MOUSE)return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getWindow(),key.getValue())==org.lwjgl.glfw.GLFW.GLFW_PRESS;
        return mc.options.keyShift.isDown();
    }
    @SubscribeEvent public static void click(ScreenEvent.MouseButtonPressed.Pre event){
        if(SlotFilterClient.readOnly() || SlotFilterClient.editing(event.getScreen())){cancel();return;}
        hover(event.getScreen(),event.getMouseX(),event.getMouseY());var hit=target(event.getScreen(),event.getMouseX(),event.getMouseY());
        if(event.getButton()==1&&hit!=null&&event.getScreen() instanceof AbstractContainerScreen<?> container&&dev.oriontech.neoforge.tank.FluidTankItemTransfer.isTankItem(container.getMenu().getCarried())){
            cancel();event.setCanceled(true);
            PacketDistributor.sendToServer(new FluidClearPayload(container.getMenu().containerId,hit.slot(),sneakKey()?FluidClearPayload.EXTRACT_TANK:FluidClearPayload.TRANSFER_TANK,++sequence));
            return;
        }
        if(event.getButton()!=1||!sneakKey()||hit==null){cancel();return;}
        event.setCanceled(true);if(hit.fluid().isEmpty()){cancel();return;}
        boolean confirming=armed&&owner==event.getScreen()&&slot==hit.slot();
        if(!confirming)cancel();owner=event.getScreen();slot=hit.slot();snapshot=hit.fluid().copyWithAmount(1);expires=System.nanoTime()+FluidClearConfirmation.WINDOW;armed=!confirming;
        var menu=((AbstractContainerScreen<?>)owner).getMenu();
        PacketDistributor.sendToServer(new FluidClearPayload(menu.containerId,slot,confirming?FluidClearPayload.CONFIRM:FluidClearPayload.ARM,++sequence));
    }
    public static void ack(FluidClearPayload.Ack packet){
        if(packet.sequence()!=sequence||!(owner instanceof AbstractContainerScreen<?> container)||container.getMenu().containerId!=packet.menu()||slot!=packet.slot())return;
        if(!packet.armed()){reset();return;}
        armed=true;snapshot=packet.fluid().copyWithAmount(1);expires=System.nanoTime()+FluidClearConfirmation.WINDOW;
        var mc=Minecraft.getInstance();hover(mc.screen,mc.mouseHandler.xpos()*mc.getWindow().getGuiScaledWidth()/mc.getWindow().getScreenWidth(),mc.mouseHandler.ypos()*mc.getWindow().getGuiScaledHeight()/mc.getWindow().getScreenHeight());
    }
    @SubscribeEvent public static void closing(ScreenEvent.Closing event){if(owner==event.getScreen())cancel();}
    @SubscribeEvent public static void rendering(ScreenEvent.Render.Pre event){hover(event.getScreen(),event.getMouseX(),event.getMouseY());}
    @SubscribeEvent public static void normalTooltip(RenderTooltipEvent.Pre event){if(armed&&!drawingWarning)event.setCanceled(true);}
    @SubscribeEvent public static void warning(ScreenEvent.Render.Post event){
        if(!armed||owner!=event.getScreen())return;
        drawingWarning=true;try{event.getGuiGraphics().renderTooltip(Minecraft.getInstance().font,Component.translatable("gui.orionstech.fluid_clear.confirm"),event.getMouseX(),event.getMouseY());}finally{drawingWarning=false;}
    }
    private FluidClearClient(){}
}
