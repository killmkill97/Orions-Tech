package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.itempipe.*;
import dev.oriontech.neoforge.itempipe.TransferSettings.Limit;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class RobotArmScreen extends AbstractContainerScreen<RobotArmMenu> {
    private static final int INK=0x373737, RULE_Y=72, KEY_Y=33;
    private Limit draft;
    private boolean advanced,export,exact,enabled;
    private int unit,editing=-1;
    private EditBox time,amount;
    private Button filter,compare,route,toggle,units;
    private Button fallback;
    private boolean hasOutlet;

    public RobotArmScreen(RobotArmMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        imageWidth=304;imageHeight=236;
    }
    private Component text(String key,Object... args){return Component.translatable("gui.orionstech.arm."+key,args);}
    private Button button(int x,int y,int w,Component label,Runnable action){
        return button(x,y,w,17,label,action);
    }
    private Button button(int x,int y,int w,int h,Component label,Runnable action){
        return addRenderableWidget(Button.builder(label,b->action.run()).bounds(leftPos+x,topPos+y,w,h).build());
    }
    private Button command(int x,int y,int w,Component label,int action){
        return button(x,y,w,label,()->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action));
    }
    private EditBox number(int x,int y,int w,int value,String label){
        var field=new EditBox(font,leftPos+x,topPos+y,w,13,text(label));
        field.setMaxLength(10);
        field.setFilter(s->s.isEmpty()||s.matches("[0-9]{1,10}")&&Long.parseLong(s)<=Integer.MAX_VALUE);
        field.setValue(Integer.toString(value));
        return addRenderableWidget(field);
    }
    private int read(EditBox field){return field.getValue().isEmpty()?-1:Integer.parseInt(field.getValue());}
    @Override protected void init(){super.init();build();}
    private boolean stock(){return advanced&&!export;}
    boolean showingFilters() { return !advanced && menu.settings() != null; }
    private void build(){
        clearWidgets();setFocused(null);
        time=amount=null;filter=compare=route=toggle=units=null;
        var s=menu.settings();if(s==null)return;
        export=menu.exporting();
        if(!stock()){draft=null;editing=-1;}
        if(draft!=null){buildRule();return;}
        if(menu.valve!=null){buildValve();return;}
        command(240,4,56,text("detach"),7);
        button(8,22,142,text(export?"send":"receive"),()->{advanced=false;build();}).active=advanced;
        button(154,22,142,text(export?"period":"limit"),()->{advanced=true;build();}).active=!advanced;
        if(!advanced){
            filter=command(47,73,103,Component.empty(),0);
            compare=command(154,73,103,Component.empty(),1);
            if(export)route=command(47,111,210,Component.empty(),2);
            else for(int i=0;i<4;i++)command(47+i*54,111,48,Component.literal(new String[]{"−10","−1","+1","+10"}[i]),3+i);
        }else if(export)buildTimer(s.transfer);
        refresh();
    }
    private void buildValve(){
        hasOutlet=menu.storage();
        if(advanced){
            button(8,22,288,text("back_to_profile",menu.profile()),()->{advanced=false;build();});
            return;
        }
        for(int i=0;i<9;i++){
            int index=i;
            button(9+21*i,22,19,16,Component.literal(Integer.toString(i)),()->{
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,RobotArmMenu.PROFILE+index);
                menu.select(index);
                build();
            });
        }
        toggle=command(203,22,92,Component.empty(),RobotArmMenu.ENABLE);
        filter=command(47,72,103,Component.empty(),0);
        compare=command(154,72,103,Component.empty(),1);
        var p=menu.valve.profiles[menu.profile()];
        time=number(69,96,29,p.min,"signal_min");
        amount=number(113,96,29,p.max,"signal_max");
        time.setMaxLength(2);
        amount.setMaxLength(2);
        time.setResponder(v->rangeChanged());
        amount.setResponder(v->rangeChanged());
        fallback=command(151,94,144,Component.empty(),RobotArmMenu.FALLBACK);
        if(hasOutlet){
            for(int i=0;i<4;i++)command(9+i*27+(i>=2?88:0),118,25,
                    Component.literal(new String[]{"−10","−1","+1","+10"}[i]),3+i);
            button(211,118,84,text("maintain"),()->{advanced=true;build();});
        }
        refresh();
    }
    private void rangeChanged(){
        int low=read(time),high=read(amount);
        boolean valid=low>=0 && low<=high && high<=15;
        time.setTextColor(valid?0xFFE0E0E0:0xFFFF5555);
        amount.setTextColor(valid?0xFFE0E0E0:0xFFFF5555);
        if(!valid)return;
        send(RobotArmMenu.RANGE,ItemStack.EMPTY,FluidStack.EMPTY,low,high,0,false,-1,false);
    }
    private void buildTimer(TransferSettings t){
        unit=t.unit;exact=t.exact;enabled=t.ticks>0;
        int ticks=enabled?t.ticks:t.pausedTicks;
        time=number(24,64,78,Math.max(1,ticks/TransferSettings.UNITS[unit]),"period");
        amount=number(176,64,105,t.amount,"quantity");
        units=button(107,62,57,Component.empty(),()->{unit=(unit+1)%4;timerChanged();});
        compare=button(24,110,126,Component.empty(),()->{exact=!exact;timerChanged();});
        toggle=button(155,110,126,Component.empty(),()->{enabled=!enabled;timerChanged();});
        time.setResponder(value->timerChanged());
        amount.setResponder(value->timerChanged());
    }
    private int ticks(){
        long value=(long)read(time)*TransferSettings.UNITS[unit];
        return value>0&&value<=Integer.MAX_VALUE?(int)value:0;
    }
    private boolean validTimer(){return read(amount)>0 && read(amount)<=menu.maximum(ticks());}
    private void timerChanged(){
        refresh();
        if(validTimer())send(-1,ItemStack.EMPTY,FluidStack.EMPTY,unit,read(amount),ticks(),exact,-1,enabled);
        else if(!enabled && menu.settings().transfer.ticks>0) {
            var previous=menu.settings().transfer;
            send(-1,ItemStack.EMPTY,FluidStack.EMPTY,previous.unit,previous.amount,previous.ticks,previous.exact,-1,false);
        }
    }
    private void openRule(int index){
        editing=index;
        var saved=menu.settings().transfer.limits[index];
        draft=saved==null?new Limit():saved.copy();
        build();
    }
    private void closeRule(){
        editing=-1;draft=null;build();
    }
    private Component mode(Limit rule){
        return text(rule.whitelist?"include_only":rule.hasKeys()?"exclude":"exclude_none");
    }
    private void buildRule(){
        button(252,12,18,Component.literal("×"),this::closeRule);
        filter=button(47,55,103,mode(draft),()->{
            draft.whitelist=!draft.whitelist;filter.setMessage(mode(draft));updateRule(-1);
        });
        compare=button(154,55,103,text(draft.data?"with_data":"item_only"),()->{
            draft.data=!draft.data;compare.setMessage(text(draft.data?"with_data":"item_only"));updateRule(-1);
        });
        var slot=number(47,93,54,Math.max(0,draft.slot),"slot");
        if(draft.slot<0)slot.setValue("");
        slot.setHint(text("all"));
        slot.setEditable(menu.indexedSlots()>0);
        slot.setTooltip(Tooltip.create(menu.indexedSlots()>0?text("range",menu.indexedSlots()-1):text("global_only")));
        slot.setResponder(value->{
            int index=read(slot);
            boolean valid=index<menu.indexedSlots();
            slot.setTextColor(valid?0xFFE0E0E0:0xFFFF5555);
            if(valid&&draft.slot!=index){draft.slot=index;updateRule(-1);}
        });
        button(105,91,45,text("all"),()->slot.setValue(""));
        var count=number(155,93,101,draft.count,"quantity");
        count.setResponder(value->{
            int n=read(count);
            count.setTextColor(n>=0?0xFFE0E0E0:0xFFFF5555);
            if(n>=0){draft.count=n;updateRule(-1);}
        });
        button(154,114,103,text("clear"),()->{updateRule(-2);closeRule();});
    }
    private void updateRule(int key){
        send(9+editing,key<0?ItemStack.EMPTY:draft.item(key),key<0?FluidStack.EMPTY:draft.fluid(key),
                draft.slot,draft.count,0,draft.data,key,draft.whitelist);
    }
    private void refresh(){
        var settings=menu.settings();
        if(settings==null)return;
        if(!advanced){
            if(menu.valve!=null){
                toggle.setMessage(text(menu.valve.profiles[menu.profile()].enabled?"enabled":"disabled"));
                fallback.setMessage(text(menu.valve.defaultOpen?"fallback_open":"fallback_closed"));
            }
            if(filter!=null){
                filter.setMessage(text(settings.whitelist?"whitelist":"blacklist"));
                compare.setMessage(text(settings.matchData?"with_data":"item_only"));
            }
            if(route!=null)route.setMessage(text(switch(settings.distribution){
                case FARTHEST->"farthest";case ROUND_ROBIN->"round_robin";case P2C->"p2c";default->"nearest";
            }));
        }else if(export){
            compare.setMessage(text(exact?"exact":"partial"));
            units.setMessage(text("unit"+unit));
            toggle.setMessage(text(enabled?"enabled":"disabled"));
            toggle.active=enabled||validTimer();
            amount.setTextColor(validTimer()?0xFFE0E0E0:0xFFFF5555);
        }
    }
    @Override protected void containerTick(){
        super.containerTick();
        if(menu.settings()==null)return;
        if(export!=menu.exporting()||children().isEmpty()||menu.valve!=null&&hasOutlet!=menu.storage()){advanced=false;build();}
        else if(!advanced)refresh();
    }
    private void send(int slot,ItemStack stack,FluidStack liquid,int index,int count,int period,boolean flag,int key,boolean active){
        PacketDistributor.sendToServer(new SetArmFilterPayload(menu.containerId,slot,stack,liquid,index,count,period,flag,key,active));
    }
    private int rowAt(double x,double y,int top){
        int dx=(int)Math.floor(x-leftPos-72);
        double dy=y-topPos-top;
        return dx>=0&&dx<162&&dy>=0&&dy<16&&dx%18<16?dx/18:-1;
    }
    private int ruleAt(double x,double y){
        return stock()&&draft==null&&menu.settings()!=null?rowAt(x,y,RULE_Y):-1;
    }
    private int ghostAt(double x,double y){
        if(menu.settings()==null)return -1;
        return draft!=null?rowAt(x,y,KEY_Y):!advanced?rowAt(x,y,49):-1;
    }
    private boolean ghost(int index,ItemStack item,FluidStack fluid){
        if(index<0)return false;
        if(draft!=null){
            if(item.isEmpty()&&fluid.isEmpty()&&draft.item(index).isEmpty()&&draft.fluid(index).isEmpty())return true;
            draft.set(index,item,fluid);
            filter.setMessage(mode(draft));
            updateRule(index);
        }else send(index,item,fluid,0,0,0,false,-1,false);
        return true;
    }
    public boolean dropGhost(ItemStack stack,int x,int y){
        if(stack.isEmpty())return false;
        if(menu.fluid)return dropFluid(FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY),x,y);
        return ghost(ghostAt(x,y),stack.copyWithCount(1),FluidStack.EMPTY);
    }
    public boolean dropFluid(FluidStack stack,int x,int y){
        return menu.fluid&&!stack.isEmpty()&&ghost(ghostAt(x,y),ItemStack.EMPTY,stack.copyWithAmount(1));
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        int row=ruleAt(x,y);
        if(row>=0){
            if(button==1)openRule(row);
            return true;
        }
        int i=ghostAt(x,y);
        if(i>=0&&(button==0||button==1)){
            if(button==1)ghost(i,ItemStack.EMPTY,FluidStack.EMPTY);
            else dropGhost(menu.getCarried(),(int)x,(int)y);
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(draft!=null&&key==GLFW.GLFW_KEY_ESCAPE){closeRule();return true;}
        if(getFocused() instanceof EditBox box&&key!=GLFW.GLFW_KEY_ESCAPE){
            if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)setFocused(null);
            else box.keyPressed(key,scan,mods);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    private ItemStack itemAt(int i){return draft!=null?draft.item(i):menu.settings().filters.get(i);}
    private FluidStack fluidAt(int i){return draft!=null?draft.fluid(i):menu.settings().fluids.get(i);}
    private void drawKey(GuiGraphics g,int x,int y,ItemStack item,FluidStack fluid){
        if(menu.fluid){
            ModGuiStyle.fluidSlot(g,x,y);
            FluidTankScreen.drawFluid(g,fluid,x+1,y+1,14,14,1);
        }else{
            ModGuiStyle.slot(g,x,y);g.renderItem(item,x,y);
        }
    }
    private void drawRules(GuiGraphics g,TransferSettings transfer){
        for(int i=0;i<transfer.limits.length;i++){
            int sx=leftPos+72+i*18,sy=topPos+RULE_Y;
            ModGuiStyle.slot(g,sx,sy);
            var rule=transfer.limits[i];
            if(rule==null)continue;
            if(!rule.hasKeys())g.drawCenteredString(font,rule.active()?"*":"–",sx+8,sy+4,0xFFFFFF);
            else for(int key=0;key<Limit.KEYS;key++){
                if(rule.item(key).isEmpty()&&rule.fluid(key).isEmpty())continue;
                drawKey(g,sx,sy,rule.item(key),rule.fluid(key));
                break;
            }
            g.fill(sx,sy+17,sx+16,sy+19,rule.active()?0xFF14748A:0xFF926131);
        }
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
        for(var slot:menu.slots)ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);
        if(menu.settings()==null)return;
        if(draft!=null){
            g.fill(leftPos+2,topPos+2,leftPos+302,topPos+140,0x80000000);
            ModGuiStyle.panel(g,leftPos+28,topPos+6,248,131);
        }else if(stock()){
            drawRules(g,menu.settings().transfer);return;
        }else if(advanced)return;
        for(int i=0;i<9;i++)drawKey(g,leftPos+72+i*18,topPos+(draft!=null?KEY_Y:49),itemAt(i),fluidAt(i));
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        var s=menu.settings();if(s==null||children().isEmpty())return;
        g.drawString(font,playerInventoryTitle,72,142,INK,false);
        if(draft!=null){
            g.drawString(font,text("rule",editing),39,16,INK,false);
            g.drawString(font,text("slot_number"),47,79,INK,false);
            g.drawString(font,text(menu.fluid?"volume":"cap"),155,79,INK,false);
            g.drawString(font,text(draft.active()?"enabled":"inactive"),47,118,draft.active()?0x13527B:INK,false);
            return;
        }
        g.drawString(font,title,8,8,INK,false);
        if(menu.valve!=null){
            int active=menu.valve.active(menu.signal());
            var status=text("signal_status",menu.signal(),active<0?"–":"#"+active);
            g.drawString(font,status,295-font.width(status),8,INK,false);
            if(!advanced){
                if(active>=0)g.renderOutline(8+active*21,21,21,18,0xFF21D675);
                g.renderOutline(7+menu.profile()*21,20,23,20,0xFFFFD744);
                g.drawString(font,text("signal_range"),9,99,INK,false);
                g.drawString(font,"~",102,99,INK,false);
                if(hasOutlet){
                    var label=text("priority",s.priority);
                    g.drawString(font,label,106-font.width(label)/2,123,INK,false);
                }
                else g.drawString(font,text("outlet_hint"),9,122,INK,false);
                return;
            }
        }
        if(!advanced){
            g.drawString(font,export?text("distribution"):text("priority",s.priority),47,97,INK,false);
        }else if(export){
            g.drawString(font,text("period"),24,50,INK,false);
            g.drawString(font,text(menu.fluid?"volume":"quantity"),176,50,INK,false);
            g.drawString(font,text("maximum",menu.maximum(ticks())),24,88,validTimer()?INK:0xA01616,false);
        }else{
            for(int i=0;i<9;i++)g.drawString(font,Integer.toString(i),77+i*18,RULE_Y-13,INK,false);
            var hint=text("edit_rule");
            g.drawString(font,hint,(imageWidth-font.width(hint))/2,104,INK,false);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        super.render(g,x,y,partial);
        int row=ruleAt(x,y),i=ghostAt(x,y);
        if(row<0&&i<0){renderTooltip(g,x,y);return;}
        var lines=new java.util.ArrayList<Component>();
        if(row>=0){
            var rule=menu.settings().transfer.limits[row];
            lines.add(text("rule",row));
            if(rule==null)lines.add(text("unset"));
            else{
                lines.add(mode(rule));
                for(int k=0;k<Limit.KEYS;k++){
                    if(!rule.item(k).isEmpty())lines.add(rule.item(k).getHoverName());
                    if(!rule.fluid(k).isEmpty())lines.add(rule.fluid(k).getHoverName());
                }
                lines.add(text("stock",rule.slot<0?text("all"):rule.slot,rule.count+(menu.fluid?" mB":"")));
                if(!rule.active())lines.add(text("inactive"));
            }
            lines.add(text("edit_rule"));
        }else{
            if(menu.fluid&&!fluidAt(i).isEmpty())lines.add(fluidAt(i).getHoverName());
            if(!menu.fluid&&!itemAt(i).isEmpty())lines.add(itemAt(i).getHoverName());
            lines.add(text("ghost"));
        }
        g.renderTooltip(font,lines,java.util.Optional.empty(),x,y);
    }
}
