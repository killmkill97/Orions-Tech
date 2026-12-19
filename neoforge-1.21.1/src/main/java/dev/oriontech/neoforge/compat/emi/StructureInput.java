package dev.oriontech.neoforge.compat.emi;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** EMI 1.1의 Widget에는 드래그와 휠 콜백이 없어 현재 화면에서 그린 영역만 추적한다. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class StructureInput {
    interface View {
        void drag(int button,double dx,double dy);
        void scroll(double step,double x,double y);
        void click(int button,double x,double y);
    }
    private record Area(View view, int x, int y, int width, int height) {
        boolean contains(double mx,double my) {return mx>=x && my>=y && mx<x+width && my<y+height;}
    }
    private static final List<Area> visible=new ArrayList<>();
    private static Screen screen;
    private static Area captured;
    private static double startX, startY;
    private static boolean dragging;
    private static int button;
    private StructureInput(){}

    @SubscribeEvent public static void begin(ScreenEvent.Render.Pre event){
        visible.clear();
        if(screen!=event.getScreen()) clear();
    }

    @SubscribeEvent public static void close(ScreenEvent.Closing event){
        if(screen==event.getScreen()) clear();
    }

    private static void clear(){
        visible.clear();
        screen=null;
        captured=null;
    }

    static void show(Screen owner,View view,int x,int y,int width,int height){
        screen=owner;
        visible.add(new Area(view,x,y,width,height));
    }

    private static Area at(Screen owner,double x,double y){
        if(owner==screen) for(var area:visible) if(area.contains(x,y)) return area;
        return null;
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void press(ScreenEvent.MouseButtonPressed.Pre event){
        var area=at(event.getScreen(),event.getMouseX(),event.getMouseY());
        if(area==null || event.getButton()>1) return;
        captured=area;
        startX=event.getMouseX();
        startY=event.getMouseY();
        dragging=false;
        button=event.getButton();
        event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void drag(ScreenEvent.MouseDragged.Pre event){
        if(captured==null || event.getScreen()!=screen || button!=event.getMouseButton()) return;
        double dx=event.getMouseX()-startX,dy=event.getMouseY()-startY;
        if(dragging) captured.view.drag(button,event.getDragX(),event.getDragY());
        else if(dx*dx+dy*dy>=4){
            dragging=true;
            captured.view.drag(button,dx,dy);
        }
        event.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void release(ScreenEvent.MouseButtonReleased.Pre event){
        if(captured!=null && event.getScreen()==screen && button==event.getButton()){
            var area=captured;
            captured=null;
            event.setCanceled(true);
            if(!dragging && area.contains(event.getMouseX(),event.getMouseY()))
                area.view.click(button,event.getMouseX()-area.x,event.getMouseY()-area.y);
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void scroll(ScreenEvent.MouseScrolled.Pre event){
        var area=at(event.getScreen(),event.getMouseX(),event.getMouseY());
        if(area==null || event.getScrollDeltaY()==0) return;
        area.view.scroll(event.getScrollDeltaY(),event.getMouseX()-area.x,event.getMouseY()-area.y);
        event.setCanceled(true);
    }
}
