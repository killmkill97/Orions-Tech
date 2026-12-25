package dev.oriontech.neoforge.recipeeditor;

import com.google.gson.*;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import java.math.*;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import static dev.oriontech.neoforge.recipeeditor.EditorMenu.*;

public final class EditorScreen extends AbstractContainerScreen<EditorMenu> {
    private enum Page { MACHINES, SLOTS, FILES, PICK, DETAIL, DELETE, JSON, ALL, INSPECT }
    private enum Unit {
        TICKS("틱",1),SECONDS("초",20),MINUTES("분",1200),HOURS("시간",72000);
        final String label;final int factor;
        Unit(String label,int factor){this.label=label;this.factor=factor;}
    }
    private Page page=Page.MACHINES;
    private RecipeDraft draft=new RecipeDraft(RecipeForm.SHAPED,new JsonObject());
    private final JsonElement[] renderedValues=new JsonElement[SIZE];
    private final EditorIcon[] renderedIcons=new EditorIcon[SIZE];
    private final ItemStack[] observed=new ItemStack[SIZE];
    private final Map<String,List<EditorList.Row>> catalogs=new HashMap<>();
    private List<EditorList.Row> rows=List.of();
    private EditorList list;
    private static boolean filesTiled,picksTiled;
    private boolean pickingTag,fromDetails,catalyst;
    private int selected;
    private String name="",query="",status="",quantity="",percent="",initialPercent="",raw="",time="200";
    private JsonElement detail;
    private Unit unit=Unit.TICKS;
    private RuntimeRecipeCatalog catalog;
    private RuntimeRecipeCatalog.Entry inspected;
    private Page returnList;
    private RecipeSources store;
    private String storeFolder;
    private RecipeSources.Document loaded;
    private JsonArray savedOutputs;

    EditorScreen(EditorMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=280;imageHeight=234;Arrays.fill(observed,ItemStack.EMPTY);
    }
    @Override protected void init(){
        super.init();menu.showSlots=page==Page.SLOTS;
        String folder=RecipeForm.sourceFolder(draft.type);
        if(store==null || !folder.equals(storeFolder)) {
            store=null;
            attempt(()->{
                store=new RecipeSources(Path.of(EditorMenu.PROJECT),draft.type);
                storeFolder=folder;
            });
        }
        switch(page){
            case MACHINES -> {
                button(187,3,86,"전체 레시피",()->attempt(()->{catalog=RuntimeRecipeCatalog.collect();rows=catalog.rows(null);query="";open(Page.ALL);}));
                for(int i=0;i<RecipeForm.TYPES.size();i++){
                    String type=RecipeForm.TYPES.get(i);
                    button(7+i%2*134,23+i/2*18,131,display(type),()->{
                        if(!draft.type.equals(type))reset(type,null);
                        int index=RecipeForm.TYPES.indexOf(type);
                        menu.clickMenuButton(minecraft.player,index);
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId,index);
                        open(Page.SLOTS);
                    });
                }
            }
            case SLOTS -> {
                button(6,4,98,display(draft.type),()->open(Page.MACHINES));
                button(107,4,70,"기존 레시피",()->attempt(this::browse));
                button(180,4,41,"새로",()->{reset(draft.type,null);open(Page.SLOTS);});
                button(224,4,50,"JSON",()->attempt(()->{syncSamples();commitTime();raw=RecipeSources.JSON.toJson(draft.encode());open(Page.JSON);}));
                if (draft.type.equals(RecipeForm.TMC)) {
                    var heatHint = Component.translatable(draft.heatPerTick ? "editor.orionstech.heat_tick" : "editor.orionstech.heat");
                    addRenderableWidget(Button.builder(Component.literal(draft.heatPerTick ? "HU/t" : "HU/FE"), b -> {
                        draft.heatPerTick = !draft.heatPerTick;
                        rebuildWidgets();
                    }).bounds(leftPos+201,topPos+81,46,12).tooltip(Tooltip.create(heatHint)).build());
                    field(201,94,46,draft.heatAmount,s->draft.heatAmount=s,heatHint.getString());
                    field(201,38,71,draft.pressureRange,s->draft.pressureRange=s,
                            Component.translatable("editor.orionstech.pressure_range_hint").getString());
                    field(201,66,46,draft.pressureRate,s->draft.pressureRate=s,
                            Component.translatable("editor.orionstech.pressure_rate_hint").getString());
                }
                if (draft.supportsParallelCosts()) {
                    parallelButton(false,65);
                    parallelButton(true,93);
                }
                if(draft.machine())field(185,127,87,draft.power,s->draft.power=s,"소비 전력 (FE/t)");
                if(draft.type.equals(RecipeForm.FURNACE))field(185,127,87,draft.experience,s->draft.experience=s,"경험치");
                if(timed()){
                    field(185,173,51,time,s->time=s,"처리 시간");
                    button(238,172,36,unit.label,()->attempt(()->{
                        commitTime();unit=Unit.values()[(unit.ordinal()+1)%Unit.values().length];
                        time=displayTime();rebuildWidgets();
                    }));
                }
                if(loaded==null)field(23,211,148,name,s->name=s,"빈 ID는 결과 이름 사용");
                else button(183,211,42,"삭제",()->open(Page.DELETE));
                button(229,210,45,"저장",()->attempt(this::save));
            }
            case ALL,FILES,PICK -> {
                boolean all=page==Page.ALL;
                boolean files=all || page==Page.FILES;
                button(6,4,42,"뒤로",()->open(all?Page.MACHINES:files||!fromDetails?Page.SLOTS:Page.DETAIL));
                field(52,5,145,query,s->{query=s;if(list!=null)list.filter(s);},"이름 또는 ID 검색");
                button(201,4,72,(files?filesTiled:picksTiled)?"타일 ▾":"리스트 ▾",()->{
                    if(files)filesTiled=!filesTiled;else picksTiled=!picksTiled;rebuildWidgets();
                });
                list=addRenderableWidget(new EditorList(leftPos+6,topPos+25,268,189,rows,files?filesTiled:picksTiled,query,row->attempt(()->{
                    if(files){
                        var entry=catalog==null?null:catalog.get(row.id());
                        if(entry==null){reset(draft.type,store.load(row.id()));open(Page.SLOTS);}
                        else selectRecipe(entry);
                    }else {
                        var entry=draft.entry(selected,row.id(),pickingTag);
                        var previous=fromDetails?detail:draft.cells[selected];
                        if(previous!=null && previous.isJsonObject()){
                            var old=previous.getAsJsonObject();
                            for(String key:List.of("count","amount","consumed","chance","chance_by_tier","chance_increase_per_tier"))
                                if(old.has(key))entry.add(key,old.get(key).deepCopy());
                        }
                        if(fromDetails){detail=entry;open(Page.DETAIL);}
                        else {release(selected);draft.cells[selected]=entry;open(Page.SLOTS);}
                    }
                })));
            }
            case DETAIL -> {
                button(9,30,113,RecipeDraft.fluid(selected)?"유체 목록":"아이템 목록",()->pick(false,true));
                if(!RecipeDraft.output(selected))button(127,30,113,"태그 목록",()->pick(true,true));
                if(canCount())field(91,81,94,quantity,s->quantity=s,"수량 / mB");
                if(draft.machine() && !environment() && RecipeDraft.output(selected))field(91,104,94,percent,s->percent=s,"출력 확률 (%)");
                if(draft.machine() && !environment() && !RecipeDraft.output(selected))button(90,104,95,catalyst?"촉매 · 비소모":"재료 · 소모",()->{catalyst=!catalyst;rebuildWidgets();});
                button(9,151,69,"칸 비우기",()->{release(selected);draft.cells[selected]=null;open(Page.SLOTS);});
                button(108,183,70,"취소",()->open(Page.SLOTS));
                button(186,183,82,"적용",()->attempt(this::applyDetails));
            }
            case INSPECT -> {
                button(6,4,42,"뒤로",()->open(returnList));
                String info=inspected.row().hint()+"\n"+inspected.details().get();
                var lines=new ArrayList<EditorList.Row>();
                for(String line:info.split("\\R")){
                    for(var part:font.split(Component.literal(line),245)){
                        var text=new StringBuilder();
                        part.accept((i,style,cp)->{text.appendCodePoint(cp);return true;});
                        lines.add(new EditorList.Row("",text.toString(),List.of(),line));
                    }
                }
                list=addRenderableWidget(new EditorList(leftPos+6,topPos+25,268,189,lines,false,"",r->{}));
            }
            case DELETE -> {
                button(19,116,110,"취소",()->open(Page.SLOTS));
                button(148,116,110,"삭제 확인",()->attempt(()->{
                    store.delete(loaded);reset(draft.type,null);browse();status="레시피를 삭제했습니다.";
                }));
            }
            case JSON -> {
                var box=addRenderableWidget(new MultiLineEditBox(font,leftPos+7,topPos+22,265,169,Component.empty(),Component.literal("레시피 JSON")));
                box.setCharacterLimit(RecipeSources.LIMIT);box.setValue(raw);box.setValueListener(s->raw=s);
                button(10,199,70,"취소",()->open(Page.SLOTS));
                button(177,199,95,"슬롯에 적용",()->attempt(()->{
                    var json=JsonParser.parseString(raw).getAsJsonObject();
                    RecipeForm.validate(draft.type,json,minecraft.level.registryAccess());
                    replace(new RecipeDraft(draft.type,json));open(Page.SLOTS);
                }));
            }
        }
    }
    private void replace(RecipeDraft next){
        for(int i=0;i<SIZE;i++)release(i);
        draft=next;unit=Unit.TICKS;time=draft.ticks;
    }
    private void reset(String type,RecipeSources.Document doc){
        var json=doc==null?new JsonObject():JsonParser.parseString(doc.source()).getAsJsonObject();
        replace(new RecipeDraft(type,json));loaded=doc;name="";
        savedOutputs=doc==null?null:draft.outputIdentity();
    }
    private void release(int slot){
        if(!menu.samples.getItem(slot).isEmpty()){
            menu.clickMenuButton(minecraft.player,RETURN_SAMPLE+slot);
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,RETURN_SAMPLE+slot);
        }
        observed[slot]=ItemStack.EMPTY;
    }
    private void syncSamples(){
        for(int i=0;i<SIZE;i++){
            var stack=menu.samples.getItem(i);
            if(ItemStack.matches(stack,observed[i]))continue;
            draft.sample(i,stack,minecraft.level.registryAccess());observed[i]=stack.copy();
        }
    }
    @Override protected void containerTick(){if(page==Page.SLOTS)attempt(this::syncSamples);}
    private boolean timed(){return draft.machine()||draft.type.equals(RecipeForm.FURNACE);}
    private String displayTime(){
        return new BigDecimal(draft.ticks).divide(BigDecimal.valueOf(unit.factor),12,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
    private void commitTime(){
        if(!timed()||time.equals(displayTime()))return;
        int ticks=new BigDecimal(time).multiply(BigDecimal.valueOf(unit.factor)).setScale(0,RoundingMode.CEILING).intValueExact();
        if(ticks<1)throw new IllegalArgumentException("처리 시간은 1틱 이상입니다.");
        draft.ticks=Integer.toString(ticks);
    }
    private void save()throws Exception{
        if(!EditorClient.enabled()||minecraft.getSingleplayerServer()==null)throw new IllegalStateException("로컬 개발 월드가 필요합니다.");
        syncSamples();commitTime();
        var json=draft.encode();RecipeForm.validate(draft.type,json,minecraft.level.registryAccess());
        var outputs=draft.outputIdentity();
        boolean changedOutput=loaded!=null&&!outputs.equals(savedOutputs);
        loaded=store.save(changedOutput?"":name,changedOutput?null:loaded,
                RecipeSources.JSON.toJson(json)+System.lineSeparator(),draft.defaultName());
        savedOutputs=outputs;
        status=(changedOutput?"새 레시피 저장 · ":"저장 완료 · ")+loaded.id();rebuildWidgets();
    }
    private void selectRecipe(RuntimeRecipeCatalog.Entry entry) throws Exception {
        if (!entry.source().isEmpty() && RecipeForm.TYPES.contains(entry.type())) {
            String folder=RecipeForm.sourceFolder(entry.type());
            var target=folder.equals(storeFolder)?store:new RecipeSources(Path.of(EditorMenu.PROJECT),entry.type());
            if(target.editable(entry.source())){
                var document=target.load(entry.source());
                reset(entry.type(),document);
                int index=RecipeForm.TYPES.indexOf(entry.type());
                menu.clickMenuButton(minecraft.player,index);
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,index);
                open(Page.SLOTS);
                return;
            }
        }
        inspected=entry;returnList=page;open(Page.INSPECT);
    }
    private void browse()throws Exception{
        var local=EditorCatalog.recipes(store,draft.type);
        var known=new HashSet<String>();
        local.forEach(r->known.add(r.id()));
        var result=new ArrayList<>(local);
        catalog=RuntimeRecipeCatalog.collect();
        for(var row:catalog.rows(draft.type)){
            if(!known.contains(catalog.get(row.id()).source()))result.add(row);
        }
        rows=result;query="";open(Page.FILES);
    }
    private void pick(boolean tag,boolean details){
        pickingTag=tag;fromDetails=details;
        boolean fluid=RecipeDraft.fluid(selected);
        rows=catalogs.computeIfAbsent(fluid+"/"+tag,k->EditorCatalog.picks(fluid,tag));
        query="";open(Page.PICK);
    }
    void details(int i){
        selected=i;detail=draft.cells[i]==null?null:draft.cells[i].deepCopy();
        var obj=detail!=null&&detail.isJsonObject()?detail.getAsJsonObject():new JsonObject();
        quantity=RecipeDraft.value(obj,RecipeDraft.fluid(i)?"amount":"count",RecipeDraft.fluid(i)?"1000":"1");
        initialPercent=obj.has("chance")?obj.get("chance").getAsBigDecimal().movePointRight(2).stripTrailingZeros().toPlainString():"100";
        percent=initialPercent;catalyst=obj.has("consumed")&&!obj.get("consumed").getAsBoolean();open(Page.DETAIL);
    }
    private boolean environment(){return draft.type.equals("rock_generator");}
    private boolean canCount(){return draft.machine()&&!environment()||RecipeDraft.output(selected);}
    private void applyDetails(){
        if(detail==null)throw new IllegalArgumentException("먼저 재료 또는 태그를 선택하세요.");
        if(detail.isJsonObject()){
            var obj=detail.getAsJsonObject();
            if(canCount()){
                int n=Integer.parseInt(quantity);if(n<1)throw new IllegalArgumentException("수량은 1 이상입니다.");
                obj.addProperty(RecipeDraft.fluid(selected)?"amount":"count",n);
            }
            if(draft.machine() && !RecipeDraft.output(selected)){
                if(catalyst)obj.addProperty("consumed",false);else obj.remove("consumed");
            }
            if(draft.machine() && RecipeDraft.output(selected) && !percent.equals(initialPercent)){
                var p=new BigDecimal(percent);
                if(p.signum()<0 || p.compareTo(BigDecimal.valueOf(100))>0)throw new IllegalArgumentException("확률은 0~100%입니다.");
                if(p.compareTo(BigDecimal.valueOf(100))==0&&!obj.has("chance_by_tier")&&!obj.has("chance_increase_per_tier"))obj.remove("chance");
                else obj.addProperty("chance",p.movePointLeft(2));
            }
        }
        release(selected);draft.cells[selected]=detail;open(Page.SLOTS);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(page==Page.SLOTS && button<=1){
            for(int i=0;i<SIZE;i++){
                var slot=menu.getSlot(i);
                if(!slot.isActive()||!isHovering(slot.x,slot.y,16,16,x,y))continue;
                selected=i;
                if(hasAltDown()){attempt(()->{syncSamples();details(selected);});return true;}
                if(menu.getCarried().isEmpty()&&!slot.hasItem()&&!hasShiftDown()){pick(false,false);return true;}
                break;
            }
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(list!=null && getFocused()==list && b==0)return list.mouseDragged(x,y,b,dx,dy);
        return super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int b){
        if(list!=null && getFocused()==list && b==0){list.onRelease(x,y);return true;}
        return super.mouseReleased(x,y,b);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_ESCAPE && page!=Page.SLOTS && page!=Page.MACHINES){
            open(page==Page.INSPECT?returnList:page==Page.ALL?Page.MACHINES:page==Page.PICK && fromDetails?Page.DETAIL:Page.SLOTS);return true;
        }
        if(key!=GLFW.GLFW_KEY_ESCAPE && (getFocused() instanceof EditBox||getFocused() instanceof MultiLineEditBox)){
            getFocused().keyPressed(key,scan,mods);return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    private void open(Page next){page=next;status="";list=null;rebuildWidgets();}
    private interface Action{void run()throws Exception;}
    private void attempt(Action action){try{action.run();}catch(Exception e){status=Objects.toString(e.getMessage(),"입력값을 확인하세요.");}}
    private void parallelButton(boolean heat, int y) {
        boolean compact = draft.type.equals(RecipeForm.TMC);
        boolean enabled = heat ? draft.parallelHeat : draft.parallelPressure;
        String key = "editor.orionstech.parallel.";
        var label = Component.translatable(key + (heat ? "heat" : "pressure"));
        String mark = enabled ? "*" : "×1";
        var button = Button.builder(compact ? Component.literal(mark) : label.copy().append(" " + mark), b -> {
            if (heat) draft.parallelHeat = !draft.parallelHeat;
            else draft.parallelPressure = !draft.parallelPressure;
            rebuildWidgets();
        }).bounds(leftPos + (compact ? 250 : 201),topPos + y,compact ? 23 : 72,16);
        String target = compact || draft.type.equals(RecipeForm.EBF) ? "tmc" : "forming";
        button.tooltip(Tooltip.create(Component.translatable(key + (enabled ? "scaled" : "fixed"),
                Component.translatable(key + target), label)));
        addRenderableWidget(button.build());
    }
    private void button(int x,int y,int w,String label,Runnable run){
        addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(label,w-4)),b->run.run()).bounds(leftPos+x,topPos+y,w,16)
                .tooltip(Tooltip.create(Component.literal(label))).build());
    }
    private void field(int x,int y,int w,String text,Consumer<String> changed,String hint){
        var box=addRenderableWidget(new EditBox(font,leftPos+x,topPos+y,w,14,Component.literal(hint)));
        box.setMaxLength(80);box.setValue(text);box.setResponder(changed);box.setTooltip(Tooltip.create(Component.literal(hint)));
    }
    private static String display(String id){
        return switch(id){case RecipeForm.SHAPED->"제작대 · 정형";case RecipeForm.SHAPELESS->"제작대 · 비정형";case RecipeForm.FURNACE->"화로";
            case RecipeForm.TOWER->Component.translatable("block.orionstech.distillation_tower_controller").getString();
            case RecipeForm.EBF->Component.translatable("block.orionstech.electric_blast_furnace_controller").getString();
            case RecipeForm.TMC->Component.translatable("block.orionstech.thermobaric_metallurgical_complex_controller").getString();
            case RecipeForm.VACUUM->Component.translatable("block.orionstech.vacuum_cooler_controller").getString();
            case "large_chemical_reactor"->Component.translatable("block.orionstech.hv_large_chemical_reactor").getString();
            default->Component.translatableWithFallback("block.orionstech.lv_"+id,id).getString();};
    }
    private void label(GuiGraphics g,String text,int x,int y){g.drawString(font,text,x,y,0xff303030,false);}
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        switch(page){
            case MACHINES->label(g,"레시피를 만들 기계를 선택하세요",7,7);
            case ALL,FILES,PICK->{ }
            case INSPECT->label(g,"등록 레시피 · 읽기 전용",61,8);
            case DELETE->{label(g,"이 레시피의 원본 파일을 삭제할까요?",18,56);label(g,loaded.id(),18,78);}
            case JSON->label(g,"레시피 JSON",7,7);
            case DETAIL->{
                label(g,"슬롯 세부설정",9,9);
                if(detail!=null){EditorIcon.read(detail,RecipeDraft.fluid(selected)).draw(g,9,53,true);label(g,font.plainSubstrByWidth(detail.toString(),235),32,57);}
                if(canCount())label(g,RecipeDraft.fluid(selected)?"유체량 (mB)":"수량",9,84);
                if(environment()&&!RecipeDraft.output(selected))label(g,"인접한 한 면에 배치 · 비소모",9,108);
                else if(draft.machine()&&!environment())label(g,RecipeDraft.output(selected)?"출력 확률 (%)":"입력 방식",9,108);
            }
            case SLOTS->{
                label(g,environment()?"인접 블록":"아이템 입력",8,26);label(g,"아이템 출력",104,26);
                if(draft.machine()){label(g,environment()?"인접 원천":"유체 입력",8,90);if(!environment())label(g,"유체 출력",104,90);}
                label(g,"인벤토리",8,121);
                if (draft.type.equals(RecipeForm.TMC)) {
                    label(g,Component.translatable("editor.orionstech.pressure_range").getString(),201,26);
                    label(g,Component.translatable("editor.orionstech.pressure_rate").getString(),201,55);
                } else if (draft.supportsParallelCosts()) {
                    label(g,Component.translatable("editor.orionstech.parallel." +
                            (draft.type.equals(RecipeForm.EBF) ? "tmc" : "forming")).getString(),201,50);
                }
                if(timed()){label(g,draft.machine()?"소비 전력 (FE/t)":"화로 경험치",185,116);label(g,"처리 시간",185,162);}
                if(draft.machine()){
                    try{long n=Long.parseLong(draft.power);
                        label(g,n<=0?"1 FE/t 이상":n>PowerTier.LUV.voltage()?"LuV 정격 초과":"최소 "+PowerTier.forRecipePower(n).label(),185,145);
                    }catch(NumberFormatException invalid){label(g,"전력을 입력하세요",185,145);}
                }
                label(g,loaded==null?"ID":font.plainSubstrByWidth(loaded.id(),170),7,213);
                for(int i=0;i<SIZE;i++){
                    var slot=menu.getSlot(i);
                    if(draft.cells[i]!=null&&!slot.hasItem()&&slot.isActive()){
                        if(renderedValues[i]!=draft.cells[i]){
                            renderedValues[i]=draft.cells[i];renderedIcons[i]=EditorIcon.read(draft.cells[i],RecipeDraft.fluid(i));
                        }
                        renderedIcons[i].draw(g,slot.x,slot.y,true);
                    }
                }
            }
        }
        if(!status.isEmpty())label(g,font.plainSubstrByWidth(status,267),7,224);
        else if(page==Page.SLOTS)label(g,"빈 칸 클릭 · 목록 선택     Alt+클릭 · 슬롯 세부설정",7,224);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
        if(menu.showSlots)for(var slot:menu.slots)if(slot.isActive()){
            if(slot.index>=FLUID_IN && slot.index<SIZE)ModGuiStyle.fluidSlot(g,leftPos+slot.x,topPos+slot.y);
            else ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        super.render(g,x,y,partial);renderTooltip(g,x,y);
        if(page==Page.SLOTS && hoveredSlot!=null && hoveredSlot.index<SIZE && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()){
            var value=draft.cells[hoveredSlot.index];
            if(value!=null)g.renderTooltip(font,Component.literal(value.toString()),x,y);
        }
    }
}

