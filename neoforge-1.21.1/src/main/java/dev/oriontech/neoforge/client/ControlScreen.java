package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.redstone.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import dev.oriontech.neoforge.redstone.StockRules.Rule;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class ControlScreen extends AbstractContainerScreen<ControlMenu> {
    private Control.Condition condition,power;
    private Control.Reason reason;
    private final List<Control.Condition> metrics;
    private boolean input,latch;
    private String upper,lower;
    private EditBox high,low;
    private Button mode,hold;
    private Control.Settings lastSent;
    private boolean invalid;
    private Choice<Control.Condition> what,metric;
    private Choice<Control.Reason> why;
    private Choice<?> open;
    private Button combine,type,range,direction,stockModeButton;
    private boolean stockLatch;
    private int editing=-1;
    private Rule draft;
    private EditBox start,stop;
    private boolean updating;
    public ControlScreen(ControlMenu menu,Inventory inv,Component title){
        super(menu,inv,title);
        imageWidth=240;imageHeight=192;
        var s=menu.initial;
        lastSent=s;
        condition=s.condition();reason=s.reason();input=s.input();latch=s.latch();
        metrics=Arrays.stream(Control.Condition.values()).filter(Control.Condition::power).filter(menu::supports).toList();
        power=metrics.contains(condition)?condition:menu.kind==ControlMenu.Host.GENERATOR
                ?Control.Condition.GENERATION:metrics.isEmpty()?null:metrics.getFirst();
        upper=Long.toString(s.high());lower=Long.toString(s.low());
    }
    private static Component label(String id){return Component.translatable("gui.orionstech.control."+id);}
    private Button button(int y,Runnable action){
        return addRenderableWidget(Button.builder(Component.empty(),b->{action.run();refresh();})
                .bounds(leftPos+10,topPos+y,220,18).build());
    }
    private EditBox number(int y,String name,String text,Consumer<String> update){
        var box=addRenderableWidget(new EditBox(font,leftPos+99,topPos+y,129,16,label(name)));
        box.setMaxLength(19);
        box.setFilter(v->v.isEmpty() || v.matches("[0-9]{1,19}") && (v.length()<19 || v.compareTo("9223372036854775807")<=0));
        box.setValue(text);box.setResponder(v->{update.accept(v);if(editing<0)refresh();});
        return box;
    }
    @Override protected void init(){
        super.init();
        open=null;
        if(editing>=0){buildRule();return;}
        combine=button(69,()->{
            menu.stock.all(!menu.stock.all());
            PacketDistributor.sendToServer(new ControlMenu.Edit(menu.containerId,-1,null,menu.stock.all()));
        });
        mode=button(23,()->{
            // A partial number must not prevent switching modes or overwrite the saved thresholds.
            if(invalid){
                condition=lastSent.condition();latch=lastSent.latch();
                upper=Long.toString(lastSent.high());lower=Long.toString(lastSent.low());
                high.setValue(upper);low.setValue(lower);
            }
            input=!input;
        });
        // All power measurements share one top-level entry. Save only the chosen measurement.
        var categories=Arrays.stream(Control.Condition.values()).filter(menu::supports)
                .filter(c->!c.power() || c==metrics.getFirst()).toList();
        what=new Choice<>(46,categories,c->c.power()?label("power"):
                c==Control.Condition.PRESSURE && menu.pressure==ControlSensors.Pressure.PEAK_OUTPUT?label("peak_pressure"):
                c==Control.Condition.PRESSURE && menu.pressure==ControlSensors.Pressure.INPUT?label("input_pressure"):c.label(),
                c->chooseCondition(c.power()?power:c));
        why=new Choice<>(69,Arrays.stream(Control.Reason.values()).filter(menu.kind::supports).toList(),
                Control.Reason::label,r->reason=r);
        metric=new Choice<>(69,metrics,Control.Condition::label,c->chooseCondition(power=c));
        hold=button(69,()->latch=!latch);
        high=number(119,"high",upper,v->upper=v);
        low=number(142,"low",lower,v->lower=v);
        refresh();
    }
    private void chooseCondition(Control.Condition next){
        condition=next;
        if(next.generation() && lastSent.condition()!=next && upper.equals("1") && lower.equals("0")){
            high.setValue(Long.toString(next==Control.Condition.BASE_GENERATION
                    ?dev.oriontech.neoforge.turbine.LargeCombustionTurbine.BASE_LIMIT:menu.defaultWatts));
        }
    }
    private Control.Settings settings(){
        return new Control.Settings(input,condition,reason,
                high.visible && !upper.isEmpty()?Long.parseLong(upper):lastSent.high(),
                !condition.generation() && latch,low.visible && !lower.isEmpty()?Long.parseLong(lower):lastSent.low());
    }
    private void refresh(){
        combine.visible=stockMode();
        if(combine.visible)combine.setMessage(label(menu.stock.all()?"all":"any"));
        mode.visible=!menu.kind.storage();
        mode.setMessage(label(input?"receive":"send"));
        what.show(!input && !menu.kind.storage(),condition.power()?metrics.getFirst():condition);
        why.show(!input && condition==Control.Condition.STOPPED,reason);
        metric.show(!input && condition.power(),condition);
        boolean generation=condition.generation();
        high.visible=!input && condition.numeric();
        hold.visible=high.visible && !generation;
        hold.setY(topPos+(condition.power()?92:69));
        hold.setMessage(label(latch?"band":"simple"));
        low.visible=high.visible && (generation || latch);
        var next=settings();
        invalid=!next.valid() || high.visible && upper.isEmpty() || low.visible && lower.isEmpty();
        if(!invalid && !next.equals(lastSent)){
            PacketDistributor.sendToServer(new ControlMenu.Apply(menu.containerId,next));
            lastSent=next;
        }
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        if(editing>=0){drawEditor(g);return;}
        g.drawString(font,title,10,9,0x373737,false);
        if(stockMode()){
            if(menu.kind.storage())g.drawWordWrap(font,label(menu.items==1?"chest":"tank"),12,31,216,0x373737);
            for(int i=0;i<StockRules.SIZE;i++)drawRule(g,40+i*18,101,menu.stock.get(i));
            g.drawWordWrap(font,label("stock_hint"),12,132,216,0x373737);
            return;
        }
        if(input)g.drawWordWrap(font,label("pause"),12,53,214,0x373737);
        boolean generation=condition.generation();
        if(generation && !input)g.drawWordWrap(font,label(condition==Control.Condition.BASE_GENERATION
                ?"base_generation_hint":"generation_hint"),12,94,216,0x373737);
        if(high.visible)g.drawString(font,label(generation?"max_watts":!latch && condition.power()?"above":"high"),12,123,0x373737,false);
        if(low.visible)g.drawString(font,label(generation?"min_watts":"low"),12,146,0x373737,false);
        if(!input && !condition.numeric())g.drawWordWrap(font,label("hint"),12,99,215,0x373737);
        if(invalid)g.drawString(font,label(generation?"invalid_range":"invalid"),12,164,0x992020,false);
    }
    private boolean stockMode(){return !input && menu.stock!=null && condition==Control.Condition.STOCK;}
    private Rule defaultRule(boolean fluid){
        return new Rule(fluid,null,-1,false,fluid?1000:1,0);
    }
    private void openRule(int index){
        editing=index;
        draft=menu.stock.get(index);
        if(draft==null)draft=defaultRule(menu.items==0);
        stockLatch=draft.hysteresis();
        rebuildWidgets();
    }
    private void closeRule(){
        editing=-1;
        draft=null;
        rebuildWidgets();
    }
    private Button action(int x,int y,int width,String key,Runnable run){
        return addRenderableWidget(Button.builder(label(key),b->run.run()).bounds(leftPos+x,topPos+y,width,17).build());
    }
    private void buildRule(){
        action(137,5,44,"clear",()->{send(editing,null);closeRule();});
        action(184,5,46,"back",this::closeRule);
        type=action(33,27,66,"item",()->{
            draft=defaultRule(!draft.fluid());
            stockLatch=draft.hysteresis();
            rebuildWidgets();
            changed();
        });
        type.active=menu.items>0 && menu.tanks>0;
        range=action(102,27,128,"slots",()->{
            int size=draft.fluid()?menu.tanks:menu.items;
            int next=draft.slot()+1;
            draft=new Rule(draft.fluid(),draft.id(),next==size?-1:next,draft.reverse(),draft.start(),draft.stop());
            changed();
        });
        range.active=!menu.kind.storage();
        direction=action(10,48,108,"rising",()->{
            draft=new Rule(draft.fluid(),draft.id(),draft.slot(),!draft.reverse(),draft.stop(),draft.start());
            updating=true;
            start.setValue(Long.toString(draft.start()));stop.setValue(Long.toString(draft.stop()));
            updating=false;
            changed();
        });
        stockModeButton=action(122,48,108,"simple",()->{
            stockLatch=!stockLatch;
            if(stockLatch && !start.getValue().isEmpty()){
                long on=Long.parseLong(start.getValue());
                long off=stop.getValue().isEmpty()?on:Long.parseLong(stop.getValue());
                if(draft.reverse()?off<=on:off>=on){
                    if(draft.reverse() && on<Long.MAX_VALUE)stop.setValue(Long.toString(on+1));
                    else if(!draft.reverse() && on>0)stop.setValue(Long.toString(on-1));
                }
            }
            changed();
        });
        start=number(69,"high",Long.toString(draft.start()),v->changed());
        stop=number(89,"low",Long.toString(draft.stop()),v->changed());
        updateLabels();
    }
    private Component slotLabel(Rule rule){
        if(rule.slot()<0)return label("slots");
        int inputs=rule.fluid()?menu.fluidInputs:menu.itemInputs;
        return Component.translatable("gui.orionstech.control."+ (rule.slot()<inputs?"input_slot":"output_slot"),rule.slot());
    }
    private void updateLabels(){
        type.setMessage(label(draft.fluid()?"fluid":"item"));
        range.setMessage(slotLabel(draft));
        direction.setMessage(label(draft.reverse()?"falling":"rising"));
        stockModeButton.setMessage(label(stockLatch?"band":"simple"));
        stop.visible=stockLatch;
    }
    private boolean complete(){
        return !start.getValue().isEmpty() && (!stockLatch || !stop.getValue().isEmpty())
                && stockLatch==draft.hysteresis() && draft.valid(menu.items,menu.tanks);
    }
    private void changed(){
        if(updating)return;
        if(!start.getValue().isEmpty() && (!stockLatch || !stop.getValue().isEmpty())){
            long on=Long.parseLong(start.getValue());
            draft=new Rule(draft.fluid(),draft.id(),draft.slot(),draft.reverse(),on,
                    stockLatch?Long.parseLong(stop.getValue()):on);
        }
        updateLabels();
        if(complete())send(editing,draft);
    }
    private void send(int index,Rule rule){
        if(java.util.Objects.equals(rule,menu.stock.get(index)))return;
        menu.stock.set(index,rule);
        PacketDistributor.sendToServer(new ControlMenu.Edit(menu.containerId,index,rule,menu.stock.all()));
    }
    private static int index(int x,int y){
        return x>=39 && x<201 && y>=100 && y<118?(x-39)/18:-1;
    }
    private static boolean key(int x,int y){return x>=10 && x<28 && y>=26 && y<44;}
    private ItemStack inventoryItem(int x,int y){
        if(x<39 || x>=201 || y<114 || y>=186)return ItemStack.EMPTY;
        int slot=(y-114)/18*9+(x-39)/18;
        return minecraft.player.getInventory().getItem((slot+9)%36);
    }
    private boolean stockClick(int x,int y,int button){
        if(editing<0){
            int i=index(x,y);
            if(i<0)return false;
            if(button==1)openRule(i);
            return true;
        }
        if(key(x,y)){
            if(button==1)setKey(editing,draft.fluid(),null);
            return true;
        }
        var stack=inventoryItem(x,y);
        if(stack.isEmpty())return false;
        return pickItem(editing,stack);
    }
    private boolean setKey(int i,boolean fluid,ResourceLocation id){
        if(fluid?menu.tanks==0:menu.items==0)return false;
        Rule rule=editing>=0?draft:menu.stock.get(i);
        if(rule==null || rule.fluid()!=fluid)rule=defaultRule(fluid);
        var next=new Rule(fluid,id,rule.slot(),rule.reverse(),rule.start(),rule.stop());
        if(editing<0)send(i,next);
        else {
            boolean switchType=draft.fluid()!=fluid;
            draft=next;
            if(switchType){stockLatch=draft.hysteresis();rebuildWidgets();}
            changed();
        }
        return true;
    }
    private boolean pickItem(int i,ItemStack stack){
        if(menu.items==0 || editing>=0 && draft.fluid()){
            var fluid=FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
            return !fluid.isEmpty() && setKey(i,true,BuiltInRegistries.FLUID.getKey(fluid.getFluid()));
        }
        return setKey(i,false,BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
    public boolean dropStock(ItemStack item,net.minecraft.world.level.material.Fluid fluid,int x,int y){
        if(!stockMode() || open!=null)return false;
        int i=editing<0?index(x-leftPos,y-topPos):key(x-leftPos,y-topPos)?editing:-1;
        if(i<0)return false;
        return fluid!=null?setKey(i,true,BuiltInRegistries.FLUID.getKey(fluid)):!item.isEmpty() && pickItem(i,item);
    }
    private void drawRule(GuiGraphics g,int x,int y,Rule rule){
        if(rule!=null && rule.fluid())ModGuiStyle.fluidSlot(g,x,y);
        else ModGuiStyle.slot(g,x,y);
        if(rule==null)return;
        if(rule.id()==null)g.drawCenteredString(font,"*",x+8,y+5,0xffffffff);
        else if(rule.fluid())FluidTankScreen.drawFluid(g,new FluidStack(BuiltInRegistries.FLUID.get(rule.id()),1),x+1,y+1,14,14,1);
        else g.renderItem(BuiltInRegistries.ITEM.get(rule.id()).getDefaultInstance(),x,y);
    }
    private void drawEditor(GuiGraphics g){
        g.drawString(font,Component.translatable("gui.orionstech.control.rule",editing+1),10,10,0x373737,false);
        drawRule(g,11,27,draft);
        int color=complete()?0x373737:0xaa1b12;
        g.drawString(font,label(draft.reverse()?"low_on":"high"),11,73,color,false);
        if(stockLatch)g.drawString(font,label(draft.reverse()?"high_off":"low"),11,93,color,false);
        for(int i=0;i<36;i++){
            int x=40+i%9*18,y=115+i/9*18;
            ModGuiStyle.slot(g,x,y);
            var stack=inventoryItem(x,y);
            if(!stack.isEmpty())g.renderItem(stack,x,y);
        }
    }
    private Component offLabel(Rule rule){
        if(!rule.hysteresis())return label(rule.reverse()?"above_off":"below_off");
        return label(rule.reverse()?"high_off":"low");
    }
    private Component resource(Rule rule){
        if(rule.id()==null)return label(rule.fluid()?"any_fluid":"any_item");
        return rule.fluid()?new FluidStack(BuiltInRegistries.FLUID.get(rule.id()),1).getHoverName()
                :BuiltInRegistries.ITEM.get(rule.id()).getDescription();
    }
    private void stockTooltip(GuiGraphics g,int x,int y){
        int mx=x-leftPos,my=y-topPos;
        if(editing>=0){
            var stack=inventoryItem(mx,my);
            if(!stack.isEmpty())g.renderTooltip(font,stack,x,y);
            else if(key(mx,my))g.renderComponentTooltip(font,List.of(resource(draft),label("ghost")),x,y);
            else if(!complete())g.renderTooltip(font,label("invalid"),x,y);
            return;
        }
        int i=index(mx,my);
        if(i<0)return;
        Rule r=menu.stock.get(i);
        if(r==null){g.renderTooltip(font,label("edit"),x,y);return;}
        var on=label(r.reverse()?"low_on":"high").copy().append(" "+r.start());
        var off=offLabel(r).copy().append(" "+r.stop());
        g.renderComponentTooltip(font,List.of(resource(r),slotLabel(r),label(r.hysteresis()?"band":"simple"),on,off,label("edit")),x,y);
    }
    private final class Choice<T> {
        private static final int ROW=16;
        private final Button anchor;
        private final List<T> values;
        private final List<Component> labels;
        private final Consumer<T> select;
        private final int rows;
        private int selected,first,cursor;
        private boolean dragging;

        Choice(int y,List<T> values,Function<T,Component> name,Consumer<T> select){
            this.values=values;
            this.labels=values.stream().map(name).toList();
            this.select=select;
            rows=Math.min(6,values.size());
            anchor=button(y,this::toggle);
        }
        void show(boolean visible,T value){
            anchor.visible=visible;
            if(!visible)return;
            selected=values.indexOf(value);
            anchor.active=values.size()>1;
            anchor.setMessage(selected<0?label("choose"):labels.get(selected));
        }
        void toggle(){
            if(values.size()==2){
                choose(selected==0?1:0);
                return;
            }
            cursor=Math.max(0,selected);
            first=Math.clamp(cursor-rows/2,0,values.size()-rows);
            dragging=false;
            open=this;
        }
        void choose(int index){
            open=null;
            select.accept(values.get(index));
            refresh();
        }
        int top(){return anchor.getY()+anchor.getHeight()+2;}
        int right(){return anchor.getX()+anchor.getWidth()-2;}
        int thumb(){return rows*ROW*rows/values.size();}
        void scrollTo(double y){
            double ratio=(y-top()-thumb()/2.0)/(rows*ROW-thumb());
            first=Math.clamp(Math.round(ratio*(values.size()-rows)),0,values.size()-rows);
        }
        void click(double x,double y){
            if(x<anchor.getX()+2 || x>=right() || y<top() || y>=top()+rows*ROW){
                open=null;
            }else if(rows<values.size() && x>=right()-8){
                dragging=true;
                scrollTo(y);
            }else choose(first+(int)(y-top())/ROW);
        }
        void arrow(GuiGraphics g){
            if(!anchor.visible || values.size()<=2)return;
            int x=right()-10,y=anchor.getY()+7;
            for(int i=0;i<4;i++){
                int w=open==this?i:3-i;
                g.fill(x-w,y+i,x+w+1,y+i+1,0xFFFFFFFF);
            }
        }
        void draw(GuiGraphics g,int x,int y){
            int left=anchor.getX()+2,top=top(),bottom=top+rows*ROW;
            int end=right()-(values.size()>rows?8:0);
            g.fill(left-2,top-2,right()+2,bottom+2,ModGuiStyle.BORDER);
            g.fill(left,top,right(),bottom,0xFF303030);
            int hover=x>=left && x<end && y>=top && y<bottom?first+(y-top)/ROW:cursor;
            for(int row=0;row<rows;row++){
                int index=first+row,yy=top+row*ROW;
                if(index==hover)g.fill(left,yy,end,yy+ROW,0xFF526D89);
                if(index==selected)g.fill(left,yy,left+3,yy+ROW,0xFF79D5FF);
                g.drawString(font,labels.get(index),left+8,yy+4,index==selected?0xFFACE8FF:0xFFFFFFFF,false);
            }
            if(rows<values.size()){
                int start=top+first*(rows*ROW-thumb())/(values.size()-rows);
                g.fill(end,top,right(),bottom,ModGuiStyle.SLOT_BORDER);
                g.fill(end+1,start,right()-1,start+thumb(),ModGuiStyle.BACKGROUND);
            }
        }
        void key(int key){
            switch(key){
                case GLFW.GLFW_KEY_ESCAPE -> open=null;
                case GLFW.GLFW_KEY_UP -> cursor=Math.max(0,cursor-1);
                case GLFW.GLFW_KEY_DOWN -> cursor=Math.min(values.size()-1,cursor+1);
                case GLFW.GLFW_KEY_ENTER,GLFW.GLFW_KEY_KP_ENTER,GLFW.GLFW_KEY_SPACE -> choose(cursor);
                default -> {return;}
            }
            first=Math.clamp(first,cursor-rows+1,cursor);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        super.render(g,x,y,partial);
        if(editing>=0 || stockMode() && open==null){
            if(editing<0)what.arrow(g);
            stockTooltip(g,x,y);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0,0,400);
        what.arrow(g);why.arrow(g);metric.arrow(g);
        if(open!=null)open.draw(g,x,y);
        g.pose().popPose();
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(open==null && (stockMode() || editing>=0) && stockClick((int)x-leftPos,(int)y-topPos,button))return true;
        if(open==null)return super.mouseClicked(x,y,button);
        if(button==0)open.click(x,y);
        else open=null;
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(open==null)return super.mouseScrolled(x,y,horizontal,vertical);
        open.first=Math.clamp(open.first-(int)Math.signum(vertical),0,open.values.size()-open.rows);
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(open==null)return super.mouseDragged(x,y,button,dx,dy);
        if(open.dragging)open.scrollTo(y);
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        if(open==null)return super.mouseReleased(x,y,button);
        open.dragging=false;
        setDragging(false);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(editing>=0){
            if(key==GLFW.GLFW_KEY_ESCAPE){closeRule();return true;}
            if(start.isFocused() || stop.isFocused()){
                getFocused().keyPressed(key,scan,mods);
                return true;
            }
            return super.keyPressed(key,scan,mods);
        }
        if(open!=null){open.key(key);return true;}
        if(key!=256 && (high.isFocused() && high.visible || low.isFocused() && low.visible)){
            if(getFocused()!=null)getFocused().keyPressed(key,scan,mods);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
}
