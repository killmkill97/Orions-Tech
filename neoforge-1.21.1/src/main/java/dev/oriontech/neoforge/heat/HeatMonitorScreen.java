package dev.oriontech.neoforge.heat;

import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.heat.HeatPlan.Sink;
import dev.oriontech.neoforge.heat.HeatPlan.Source;
import dev.oriontech.neoforge.machine.PowerTier;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

public final class HeatMonitorScreen extends AbstractContainerScreen<HeatMonitor.Menu> {
    private static final int WIDTH = 516, TOP = 30, DIVIDER = 220;
    private static final int BG = 0xff111820, CARD = 0xff202c38, TEXT = 0xffebf1f3, FAINT = 0xffa6b6c6;
    private static final int BLUE = 0xff69cdff, GREEN = 0xff81e8ba, RED = 0xffff6868, GOLD = 0xffffbb67;
    private static final int[] COLORS = {GOLD, 0xffed91e3, 0xffae9cff, 0xffb8e475, 0xfff58979};
    private static final int SAMPLES = 160;
    private final DecimalFormat numbers = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private final List<Hit> hits = new ArrayList<>();
    private final Pane settings = new Pane(7, DIVIDER - 3), results = new Pane(DIVIDER, WIDTH - 7);
    private final BitSet sourceFold = new BitSet(), sinkFold = new BitSet();
    private HeatSimulation sim;
    private boolean running;
    private int speed = 1, bottom, mx, my, samples, next;
    private double[][] history;
    private float scale;
    private EditBox editing;
    private boolean invalid;
    private Pane dragging;
    private int grab;
    private Picker picker;
    private int pickerScroll;
    private record Hit(int x, int y, int w, int h, Runnable action) {}
    private record Picker(int x, int y, List<String> values, IntConsumer choose) {}

    public HeatMonitorScreen(HeatMonitor.Menu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        reset();
    }

    @Override protected void init() {
        scale = Math.min(1f, Math.min((width - 6f) / WIDTH, (height - 6f) / 328));
        imageWidth = (int)Math.ceil(WIDTH * scale);
        bottom = Math.min(425, (int)((height - 6) / scale)) - 34;
        imageHeight = (int)Math.ceil((bottom + 34) * scale);
        super.init();
        blurField();
        picker = null;
        hits.clear();
    }

    private void reset() {
        running = false;
        sim = new HeatSimulation(menu.plan, menu.catalog.get(menu.plan.fluid()));
        history = new double[sim.sources.size() + 1][SAMPLES];
        next = samples = 0;
        sample();
    }

    private void sample() {
        history[0][next] = sim.network.temperature();
        for (int i = 1; i < history.length; i++) history[i][next] = sim.temperature(i-1);
        samples = Math.min(SAMPLES, samples + 1);
        next = (next + 1) % SAMPLES;
    }

    @Override protected void containerTick() {
        for (int i = 0; running && i < speed; i++) {
            sim.step();
            if (sim.stop != HeatSimulation.Stop.NONE) running = false;
            if (!running || sim.ticks % 5 == 0) sample();
        }
    }

    @Override public void removed() {
        running = false;
        super.removed();
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("monitor.orionstech." + key, args).getString();
    }
    private String fmt(double v) { return Double.isFinite(v) ? numbers.format(v) : "—"; }
    private static String number(double v) { return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString(); }
    private static String fluidName(String id) {
        var fluid = BuiltInRegistries.FLUID.get(ResourceLocation.parse(id));
        return fluid.getFluidType().getDescription().getString();
    }

    private void change(HeatPlan plan) {
        if (minecraft.player.isSpectator()) return;
        invalid = !plan.valid();
        if (!invalid && !plan.equals(menu.plan)) {
            menu.update(plan);
            reset();
        }
    }
    private void source(int i, Source value) {
        var list = new ArrayList<>(menu.plan.sources());
        if (value == null) list.remove(i);
        else if (i == list.size()) list.add(value);
        else list.set(i, value);
        change(new HeatPlan(menu.plan.fluid(), menu.plan.pipes(), list, menu.plan.sinks()));
    }
    private void sink(int i, Sink value) {
        var list = new ArrayList<>(menu.plan.sinks());
        if (value == null) list.remove(i);
        else if (i == list.size()) list.add(value);
        else list.set(i, value);
        change(new HeatPlan(menu.plan.fluid(), menu.plan.pipes(), menu.plan.sources(), list));
    }

    private void blurField() {
        if (editing != null) editing.setFocused(false);
        editing = null;
        invalid = false;
    }
    private void edit(int x, int y, double value, boolean integer, DoubleConsumer change) {
        if (minecraft.player.isSpectator()) return;
        editing = new EditBox(font, x+4, y+3, 79, 12, Component.empty());
        editing.setBordered(false);
        editing.setTextShadow(false);
        editing.setMaxLength(16);
        editing.setFilter(text -> text.matches(integer ? "[0-9]*" : "[0-9]*([.][0-9]{0,6})?"));
        editing.setValue(number(value));
        editing.setResponder(text -> {
            running = false;
            invalid = true;
            if (!text.isEmpty() && !text.equals(".")) change.accept(Double.parseDouble(text));
            editing.setTextColor(invalid ? RED : TEXT);
        });
        editing.setFocused(true);
        editing.moveCursorToEnd(false);
        editing.setHighlightPos(0);
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x+w && my >= y && my < y+h;
    }
    private void text(GuiGraphics g, String label, int x, int y, int max, int color) {
        float s = Math.min(1f, max / (float)Math.max(1, font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x, y + (1-s)*4, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }
    private void right(GuiGraphics g, String label, int x, int y, int max, int color) {
        text(g,label,x-Math.min(max,font.width(label)),y,max,color);
    }
    private void button(GuiGraphics g, int x, int y, int w, String label, int tint, Runnable action) {
        boolean hover = picker == null && action != null && over(x,y,w,16);
        g.fill(x,y,x+w,y+16,hover ? 0xff45586b : 0xff2e3c4c);
        text(g,label,x+Math.max(2,(w-font.width(label))/2),y+4,w-4,action == null ? 0xff768392 : tint);
        if (action != null) hits.add(new Hit(x,y,w,16,action));
    }
    private final class Pane {
        final int x, end;
        int scroll, limit, thumb, bar;
        Pane(int x, int end) { this.x=x; this.end=end; }
        void start(GuiGraphics g) {
            g.fill(x,TOP,end,bottom,BG);
            // Minecraft 1.21.1 takes screen coordinates here, independent of the pose stack.
            g.enableScissor(leftPos + (int)(x*scale), topPos + (int)(TOP*scale),
                    leftPos + (int)Math.ceil(end*scale), topPos + (int)Math.ceil(bottom*scale));
        }
        void finish(GuiGraphics g, int last) {
            g.disableScissor();
            limit = Math.max(0, last + scroll + 4 - bottom);
            scroll = Math.min(scroll,limit);
            if (limit == 0) return;
            int track = bottom-TOP;
            thumb = Math.max(15,track*track/(track+limit));
            bar = TOP + scroll*(track-thumb)/limit;
            g.fill(end-5,TOP,end,bottom,0xff283440);
            g.fill(end-5,bar,end,bar+thumb,dragging==this?BLUE:FAINT);
        }
        void move(int delta) { scroll = Math.clamp(scroll + delta, 0, limit); }
        void drag(int y) { scroll = Math.clamp((y-TOP-grab)*limit/(bottom-TOP-thumb),0,limit); }
    }
    private void field(GuiGraphics g, int y, String key, double value, boolean integer, DoubleConsumer setter) {
        if (y+16 <= TOP || y >= bottom) return;
        int x = 119;
        text(g,tr(key),16,y+4,100,FAINT);
        boolean active = editing != null && editing.getY() == y+3;
        g.fill(x,y,x+87,y+15,active ? invalid ? RED : BLUE : 0xff41515e);
        g.fill(x+1,y+1,x+86,y+14,0xff0d141b);
        if (active) editing.render(g,mx,my,0);
        else text(g,number(value),x+4,y+4,79,TEXT);
        hits.add(new Hit(x,y,87,15,()->edit(x,y,value,integer,setter)));
    }
    private void pick(int y, List<String> values, IntConsumer choose) {
        pickerScroll = 0;
        picker = new Picker(66, Math.clamp(y+16,TOP,bottom-Math.min(values.size(),9)*16-2), values, choose);
    }
    private void dropdown(GuiGraphics g) {
        int x = picker.x, y = picker.y, rows = Math.min(9,picker.values.size());
        g.fill(x-2,y-2,x+142,y+rows*16+2,BLUE);
        for (int i=0; i<rows; i++) {
            int top = y+i*16;
            g.fill(x,top,x+140,top+16,over(x,top,140,16)?0xff435668:CARD);
            text(g,picker.values.get(i+pickerScroll),x+5,top+4,128,TEXT);
        }
        if (picker.values.size() > rows) {
            int bar = y + (rows*16-10)*pickerScroll/(picker.values.size()-rows);
            g.fill(x+137,bar,x+140,bar+10,BLUE);
        }
    }

    private int section(GuiGraphics g, int y, String key, int count, int color, Runnable add) {
        if (y+18 > TOP && y < bottom) {
            g.fill(11,y,207,y+18,CARD);
            g.fill(11,y,13,y+18,color);
            text(g,tr(key)+"  "+count,18,y+5,155,color);
            button(g,181,y+1,25,"+",color,count < HeatPlan.MAX_GROUPS ? add : null);
        }
        return y+21;
    }

    private int sourceCard(GuiGraphics g, int y, int i) {
        var s = menu.plan.sources().get(i);
        boolean folded = sourceFold.get(i);
        int end = y + (folded ? 19 : 123);
        if (end <= TOP || y >= bottom) return end;
        if (y+16 > TOP) {
            button(g,12,y,39,(folded ? "> " : "v ") + (i+1),COLORS[i%COLORS.length],()->sourceFold.flip(i));
            boolean tmc = s.normal()==MachineHeat.NORMAL && s.capacity()==10000 && s.failure()==MachineHeat.TRIP;
            button(g,54,y,126,(tmc ? "TMC" : tr("custom"))+"  v",TEXT,()->pick(y,List.of("TMC",tr("custom")),
                    choice -> source(i,choice==0 ? Source.tmc() : new Source(0,1,100,1000,1,200))));
            button(g,183,y,23,"×",RED,()->{sourceFold.clear(); source(i,null);});
        }
        if (folded) return end;
        field(g,y+18,"generation",s.generation(),false,v->source(i,new Source(v,s.count(),s.normal(),s.capacity(),s.hatches(),s.failure())));
        field(g,y+35,"count",s.count(),true,v->source(i,new Source(s.generation(),(int)v,s.normal(),s.capacity(),s.hatches(),s.failure())));
        field(g,y+52,"normal",s.normal(),false,v->source(i,new Source(s.generation(),s.count(),v,s.capacity(),s.hatches(),s.failure())));
        field(g,y+69,"capacity",s.capacity(),false,v->source(i,new Source(s.generation(),s.count(),s.normal(),v,s.hatches(),s.failure())));
        field(g,y+86,"hatches",s.hatches(),true,v->source(i,new Source(s.generation(),s.count(),s.normal(),s.capacity(),(int)v,s.failure())));
        field(g,y+103,"failure",s.failure(),false,v->source(i,new Source(s.generation(),s.count(),s.normal(),s.capacity(),s.hatches(),v)));
        return end;
    }

    private int sinkCard(GuiGraphics g, int y, int i) {
        var s = menu.plan.sinks().get(i);
        boolean folded = sinkFold.get(i);
        int end = y + (folded ? 19 : 89);
        if (end <= TOP || y >= bottom) return end;
        if (y+16 > TOP) {
            button(g,12,y,39,(folded ? "> " : "v ") + (i+1),GREEN,()->sinkFold.flip(i));
            String name = tr("custom");
            for (var tier : PowerTier.values()) if (s.equals(Sink.fan(tier,s.count()))) name = tr("fan",tier.label());
            button(g,54,y,126,name+"  v",TEXT,()->{
                var choices = new ArrayList<String>();
                for (var tier : PowerTier.values()) choices.add(tr("fan",tier.label()));
                choices.add(tr("custom"));
                pick(y,choices,choice->sink(i,choice == choices.size()-1 ? new Sink(0,1,1,26)
                        : Sink.fan(PowerTier.values()[choice],s.count())));
            });
            button(g,183,y,23,"×",RED,()->{sinkFold.clear(); sink(i,null);});
        }
        if (folded) return end;
        field(g,y+18,"maximum",s.maximum(),false,v->sink(i,new Sink(v,s.count(),s.coefficient(),s.minimum())));
        field(g,y+35,"count",s.count(),true,v->sink(i,new Sink(s.maximum(),(int)v,s.coefficient(),s.minimum())));
        field(g,y+52,"coefficient",s.coefficient(),false,v->sink(i,new Sink(s.maximum(),s.count(),v,s.minimum())));
        field(g,y+69,"minimum",s.minimum(),false,v->sink(i,new Sink(s.maximum(),s.count(),s.coefficient(),v)));
        return end;
    }

    private void inputs(GuiGraphics g) {
        settings.start(g);
        int y = TOP + 4 - settings.scroll;
        int n = menu.plan.sources().size();
        y = section(g,y,"sources",n,GOLD,()->source(n,Source.tmc()));
        for (int i=0;i<n;i++) y=sourceCard(g,y,i);
        int net = y;
        if (y+87 > TOP && y < bottom) {
            g.fill(11,y,207,y+18,CARD);
            g.fill(11,y,13,y+18,BLUE);
            text(g,tr("network"),18,y+5,88,BLUE);
            if (y+17 > TOP) button(g,106,y+1,100,fluidName(menu.plan.fluid())+"  v",TEXT,()->pick(net,
                    menu.fluids.stream().map(HeatMonitorScreen::fluidName).toList(),
                    i->change(new HeatPlan(menu.fluids.get(i),menu.plan.pipes(),menu.plan.sources(),menu.plan.sinks()))));
            field(g,y+20,"pipes",menu.plan.pipes(),true,v->change(new HeatPlan(menu.plan.fluid(),(int)v,menu.plan.sources(),menu.plan.sinks())));
            var f=sim.fluid;
            text(g,tr("props",fmt(f.specificHeat()),fmt(f.conductivity())),16,y+40,190,FAINT);
            text(g,tr("limits",fmt(f.minimum()),fmt(f.maximum())),16,y+54,190,sim.outside()?RED:FAINT);
            text(g,tr("pipe_failure",fmt(f.failure())),16,y+68,190,FAINT);
        }
        y+=83;
        int m=menu.plan.sinks().size();
        y=section(g,y,"sinks",m,GREEN,()->sink(m,Sink.fan(PowerTier.LV,1)));
        for (int i=0;i<m;i++) y=sinkCard(g,y,i);
        settings.finish(g,y);
    }

    private void heatRow(GuiGraphics g, int y, String key, long amount, double total, int color) {
        text(g,tr(key),231,y,73,color);
        right(g,fmt(amount/(double)ThermalBody.UNIT),389,y,82,TEXT);
        right(g,fmt(total),497,y,101,FAINT);
    }
    private void graph(GuiGraphics g, int y) {
        int x=233, w=260, h=55;
        if (y+h<TOP || y>=bottom) return;
        double high = 100;
        for (double[] line : history)
            for (int i=0;i<samples;i++) high = Math.max(high,line[i]);
        high = Math.ceil(high/10)*10;
        g.fill(x-3,y-3,x+w+4,y+h+4,0xff090f15);
        for (int i=0;i<=4;i++) {
            g.fill(x,y+i*h/4,x+w,y+i*h/4+1,0xff293339);
            g.fill(x+i*w/4,y,x+i*w/4+1,y+h,0xff212930);
        }
        for (int j=history.length-1;j>=0;j--) {
            int color = j==0 ? BLUE : COLORS[(j-1)%COLORS.length];
            int px=0, py=0;
            for (int i=0;i<samples;i++) {
                double temp=history[j][(next-samples+i+SAMPLES)%SAMPLES];
                int sx=x+(SAMPLES-samples+i)*w/(SAMPLES-1);
                int sy=y+h-(int)Math.round((temp-ThermalBody.AMBIENT)*h/(high-ThermalBody.AMBIENT));
                if (i>0) {
                    g.fill(px,py,sx,py+1,color);
                    g.fill(sx,Math.min(py,sy),sx+1,Math.max(py,sy)+1,color);
                }
                px=sx; py=sy;
            }
            g.fill(px-1,py-1,px+2,py+2,color);
        }
        text(g,fmt(high)+"°",x+2,y+2,53,FAINT);
        text(g,"26°",x+2,y+h-10,32,FAINT);
    }

    private void output(GuiGraphics g) {
        results.start(g);
        int y=TOP+8-results.scroll;
        int netColor=sim.outside() || sim.stop==HeatSimulation.Stop.PIPE ? RED : BLUE;
        text(g,tr("network"),231,y,144,netColor);
        right(g,fmt(sim.network.temperature())+" °C",497,y,116,netColor);
        text(g,tr("stored",fmt(sim.network.heat()/(double)ThermalBody.UNIT)),231,y+16,133,TEXT);
        right(g,fmt(sim.network.capacity)+" HU/°C",497,y+16,130,FAINT);
        g.fill(230,y+30,498,y+31,0xff384554);
        text(g,tr("heat"),231,y+36,74,FAINT);
        right(g,"HU/t",389,y+36,80,FAINT);
        right(g,tr("total"),497,y+36,104,FAINT);
        heatRow(g,y+50,"generated",sim.generated,sim.totalGenerated,GOLD);
        heatRow(g,y+64,"transfer",sim.transferred,sim.totalTransferred,BLUE);
        heatRow(g,y+78,"removed",sim.removed,sim.totalRemoved,GREEN);
        text(g,tr("graph"),231,y+96,179,FAINT);
        right(g,"40 s",497,y+96,69,FAINT);
        graph(g,y+112);
        y+=178;
        text(g,tr("sources"),231,y,118,FAINT);
        right(g,tr("estimate"),497,y,135,FAINT);
        y+=14;
        for (int i=0;i<sim.sources.size();i++,y+=16) {
            if (y+12 <= TOP || y >= bottom) continue;
            var s=menu.plan.sources().get(i);
            boolean hot=sim.temperature(i)>s.normal();
            text(g,"#"+(i+1)+"  × "+s.count(),231,y,82,hot?RED:COLORS[i%COLORS.length]);
            right(g,fmt(sim.temperature(i))+" °C",409,y,90,hot?RED:TEXT);
            right(g,fmt(sim.speed(i)*100)+"%",497,y,78,hot?RED:TEXT);
        }
        y+=3;
        text(g,tr("sinks"),231,y,130,FAINT);
        right(g,tr("actual"),497,y,132,FAINT);
        y+=14;
        for (int i=0;i<sim.cooling.length;i++,y+=16) {
            if (y+12 <= TOP || y >= bottom) continue;
            text(g,"#"+(i+1)+"  × "+menu.plan.sinks().get(i).count(),231,y,110,GREEN);
            right(g,fmt(sim.cooling[i]/(double)ThermalBody.UNIT)+" HU/t",497,y,148,TEXT);
        }
        results.finish(g,y);
    }

    private void controls(GuiGraphics g) {
        text(g,title.getString(),12,12,150,0xff18212b);
        long seconds=sim.ticks/20;
        String time=String.format(Locale.ROOT,"%02d:%02d:%02d.%02d",seconds/3600,seconds/60%60,seconds%60,sim.ticks%20*5);
        text(g,time,173,12,101,0xff172431);
        right(g,sim.ticks+" t",364,12,88,0xff31495a);
        int x=374;
        for (int rate : new int[]{1,10,100}) {
            button(g,x,7,43,rate+"×",rate==speed?BLUE:TEXT,()->speed=rate);
            if (rate==speed) g.fill(x,22,x+43,24,0xff28b9ff);
            x+=46;
        }
        int y=bottom+8;
        boolean stopped=sim.stop!=HeatSimulation.Stop.NONE;
        button(g,8,y,65,tr("start"),GREEN,running||stopped||invalid?null:()->running=true);
        button(g,76,y,65,tr("pause"),TEXT,running?()->running=false:null);
        button(g,144,y,68,tr("reset"),TEXT,this::reset);
        String status=switch(sim.stop) {
            case MACHINE -> tr("machine_stop", sim.failedGroup+1, fmt(sim.temperature(sim.failedGroup)));
            case PIPE -> tr("pipe_stop",fmt(sim.network.temperature()));
            case OVERFLOW -> tr("overflow");
            case NONE -> invalid?tr("invalid"):sim.outside()?tr("outside"):tr(running?"running":sim.ticks>0?"paused":"ready");
        };
        right(g,status,504,y+4,280,stopped||invalid||sim.outside()?0xffa21515:0xff103e48);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        hits.clear();
        mx=(int)Math.floor((mouseX-leftPos)/scale);
        my=(int)Math.floor((mouseY-topPos)/scale);
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.pose().scale(scale,scale,1);
        ModGuiStyle.panel(g,0,0,WIDTH,bottom+34);
        inputs(g);
        output(g);
        // Partial rows never receive clicks through the header or footer.
        for (int i=0; i<hits.size(); i++) {
            Hit hit = hits.get(i);
            int start = Math.max(TOP, hit.y);
            if (start != hit.y || hit.y + hit.h > bottom)
                hits.set(i, new Hit(hit.x, start, hit.w, Math.min(bottom,hit.y+hit.h)-start, hit.action));
        }
        controls(g);
        if (picker!=null) dropdown(g);
        g.pose().popPose();
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {}

    @Override public boolean mouseClicked(double x, double y, int button) {
        int px=(int)Math.floor((x-leftPos)/scale), py=(int)Math.floor((y-topPos)/scale);
        if (picker!=null) {
            Picker open=picker;
            picker=null;
            int index=(py-open.y)/16+pickerScroll;
            if (button==0 && px>=open.x && px<open.x+140 && py>=open.y && py<open.y+144 && index<open.values.size())
                open.choose.accept(index);
            return true;
        }
        if (editing!=null && py>=TOP && py<bottom && editing.isMouseOver(px,py)) return editing.mouseClicked(px,py,button);
        blurField();
        if (button!=0) return true;
        if (py>=TOP && py<bottom) {
            Pane pane=px<DIVIDER?settings:results;
            if (pane.limit>0 && px>=pane.end-6 && px<pane.end) {
                dragging=pane;
                grab=py>=pane.bar && py<pane.bar+pane.thumb?py-pane.bar:pane.thumb/2;
                pane.drag(py);
                return true;
            }
        }
        for (var hit:hits) {
            if (px>=hit.x && px<hit.x+hit.w && py>=hit.y && py<hit.y+hit.h) {
                hit.action.run();
                return true;
            }
        }
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        dragging=null;
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (dragging!=null) dragging.drag((int)((y-topPos)/scale));
        else if (editing!=null) editing.mouseDragged((x-leftPos)/scale,(y-topPos)/scale,button,dx/scale,dy/scale);
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        int step=-(int)Math.signum(vertical);
        if (picker!=null) pickerScroll=Math.clamp(pickerScroll+step,0,Math.max(0,picker.values.size()-9));
        else {
            blurField();
            ((x-leftPos)/scale<DIVIDER?settings:results).move(step*30);
        }
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (key==GLFW.GLFW_KEY_ESCAPE && picker!=null) { picker=null; return true; }
        if (editing!=null && key!=GLFW.GLFW_KEY_ESCAPE) {
            if (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) blurField();
            else editing.keyPressed(key,scan,modifiers);
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean charTyped(char c,int modifiers) {
        return editing!=null && editing.charTyped(c,modifiers);
    }
}
