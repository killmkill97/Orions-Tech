package dev.oriontech.neoforge.recipeeditor;

import dev.oriontech.neoforge.machine.ParallelCosts;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import java.util.Arrays;
import static dev.oriontech.neoforge.recipeeditor.EditorMenu.*;

/** Source fragments are templates, never stacks in the player's inventory. */
final class RecipeDraft {
    final String type;
    final JsonElement[] cells=new JsonElement[SIZE];
    final JsonObject source;
    final JsonElement[] originalInputs;
    String power,ticks,experience;
    String heatAmount="";
    boolean heatPerTick;
    boolean parallelHeat, parallelPressure;
    boolean supportsParallelCosts() {
        return type.equals(RecipeForm.TMC) || type.equals(RecipeForm.EBF)
                || dev.oriontech.neoforge.multiblock.MetalForming.MODES.stream().anyMatch(kind -> kind.id().equals(type));
    }
    String pressureRange="", pressureRate="";

    RecipeDraft(String type,JsonObject source){
        this.type=type;
        this.source=source.deepCopy();
        if (supportsParallelCosts()) {
            var defaults = type.equals(RecipeForm.TMC) || type.equals(RecipeForm.EBF)
                    ? ParallelCosts.TMC : ParallelCosts.FIXED;
            var costs = ParallelCosts.read(source, defaults);
            parallelHeat = costs.heat();
            parallelPressure = costs.pressure();
        }
        heatPerTick=source.has("heat_per_tick");
        heatAmount=value(source,heatPerTick?"heat_per_tick":"heat_per_fe","");
        if (type.equals(RecipeForm.TMC) && source.has("pressure")) {
            pressureRange=value(source.getAsJsonObject("pressure"),"range","");
            pressureRate=Integer.toString(dev.oriontech.neoforge.pressure.PressureRequirement.read(source).perSecond());
        }
        power=value(source,"energy_per_tick","32"); ticks=value(source,machine()?"duration_ticks":"cookingtime","200"); experience=value(source,"experience","0");
        if(type.equals(RecipeForm.SHAPED) && source.has("pattern")){
            var keys=source.getAsJsonObject("key");
            var rows=source.getAsJsonArray("pattern");
            for(int y=0;y<rows.size();y++){
                String row=rows.get(y).getAsString();
                for(int x=0;x<row.length();x++) if(row.charAt(x)!=' ') cells[y*3+x]=keys.get(row.substring(x,x+1)).deepCopy();
            }
        } else if(type.equals(RecipeForm.SHAPELESS)) read("ingredients",0,OUTPUT);
        else if(type.equals(RecipeForm.FURNACE)) cells[0]=source.get("ingredient");
        if(machine()){
            read("item_inputs",0,OUTPUT);
            int next=read("item_outputs",OUTPUT,FLUID_IN);
            read("chance_item_outputs",next,FLUID_IN);
            read("fluid_inputs",FLUID_IN,FLUID_OUT);
            read("fluid_outputs",FLUID_OUT,SIZE);
        } else cells[OUTPUT]=source.get("result");
        if((machine()||type.equals(RecipeForm.SHAPELESS))&&source.has("orionstech:editor_slots")){
            var layout=source.getAsJsonArray("orionstech:editor_slots");
            var packed=cells.clone();
            Arrays.fill(cells,null);int n=0;
            for(int i=0;i<SIZE;i++)if(packed[i]!=null){
                int to=layout.get(n++).getAsInt();
                if(to<0||to>=SIZE||range(i)!=range(to)||cells[to]!=null)throw new IllegalArgumentException("잘못된 편집 슬롯 배치");
                cells[to]=packed[i];
            }
            if(n!=layout.size())throw new IllegalArgumentException("잘못된 편집 슬롯 수");
        }
        originalInputs=Arrays.copyOf(cells,OUTPUT);
    }
    boolean machine(){return !type.equals(RecipeForm.SHAPED)&&!type.equals(RecipeForm.SHAPELESS)&&!type.equals(RecipeForm.FURNACE);}
    static String value(JsonObject data,String key,String fallback){return data.has(key)?data.get(key).getAsString():fallback;}
    private int read(String key,int from,int end){
        if(!source.has(key))return from;
        for(var entry:source.getAsJsonArray(key)){
            if(from==end)throw new IllegalArgumentException("편집 슬롯 수를 초과한 원본입니다: "+key);
            cells[from++]=entry.deepCopy();
        }
        return from;
    }
    static boolean output(int i){return i>=OUTPUT&&i<FLUID_IN||i>=FLUID_OUT;}
    private static int range(int i){return i<OUTPUT?0:i<FLUID_IN?1:i<FLUID_OUT?2:3;}
    static boolean fluid(int i){return i>=FLUID_IN;}
    String idKey(int i){return fluid(i)?"fluid":!machine()&&output(i)?"id":"item";}
    JsonObject entry(int i,String id,boolean tag){
        var obj=new JsonObject();obj.addProperty(tag?"tag":idKey(i),id);
        if(fluid(i))obj.addProperty("amount",1000);
        return obj;
    }
    void sample(int i,ItemStack stack,HolderLookup.Provider registry){
        if(stack.isEmpty()){cells[i]=null;return;}
        if(fluid(i)){
            var contents=FluidUtil.getFluidContained(stack.copyWithCount(1)).orElseThrow(()->new IllegalArgumentException("채워진 유체 용기를 넣으세요."));
            var obj=entry(i,BuiltInRegistries.FLUID.getKey(contents.getFluid()).toString(),false);
            obj.addProperty("amount",Math.multiplyExact(contents.getAmount(),stack.getCount())); cells[i]=obj;
        } else if(!machine() && output(i)){
            cells[i]=ItemStack.CODEC.encodeStart(registry.createSerializationContext(JsonOps.INSTANCE),stack).getOrThrow();
        } else {
            var obj=entry(i,BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),false);
            if(machine())obj.addProperty("count",stack.getCount());
            cells[i]=obj;
        }
    }
    JsonObject encode(){
        var json=source.deepCopy();
        if (supportsParallelCosts()) new ParallelCosts(parallelHeat, parallelPressure).write(json);
        if (type.equals(RecipeForm.TMC)) {
            json.remove("heat_per_fe");
            json.remove("heat_per_tick");
            if (!heatAmount.isBlank()) json.addProperty(heatPerTick?"heat_per_tick":"heat_per_fe",new java.math.BigDecimal(heatAmount));
            if (pressureRange.isBlank() && pressureRate.isBlank()) json.remove("pressure");
            else {
                var rule=dev.oriontech.neoforge.pressure.PressureRequirement.parse(pressureRange,
                        pressureRate.isBlank()?0:Integer.parseInt(pressureRate));
                rule.write(json);
                json.getAsJsonObject("pressure").addProperty("range",pressureRange.trim());
            }
        }
        if(machine()){
            if (!RecipeForm.sourceFolder(type).isEmpty()) {
                json.addProperty("multiblock","orionstech:"+type);
                boolean tower=type.equals(RecipeForm.TOWER);
                boolean ebf=type.equals(RecipeForm.EBF) || type.equals(RecipeForm.TMC);
                if(!json.has("category"))json.addProperty("category",tower?"distillation":ebf?"blast_furnace":type);
                if(ebf){
                    if(!json.has("required_structure"))json.addProperty("required_structure","main");
                    if(!json.has("required_coil_grade"))json.addProperty("required_coil_grade",1);
                }
                String hook=tower?"orionstech:tower/":ebf?"orionstech:ebf/":"orionstech:recipe_multiblock/";
                var hooks=new JsonObject();
                hooks.addProperty("on_start",hook+"start");
                hooks.addProperty("on_processing_tick",hook+"tick");
                json.add("hooks",hooks);
            } else {
                json.addProperty("type","orionstech:machine");json.addProperty("machine",type);
            }
            json.addProperty("energy_per_tick",Integer.parseInt(power));json.addProperty("duration_ticks",Integer.parseInt(ticks));
            group(json,"item_inputs",0,OUTPUT,false);group(json,"item_outputs",OUTPUT,FLUID_IN,false);
            group(json,"chance_item_outputs",OUTPUT,FLUID_IN,true);
            group(json,"fluid_inputs",FLUID_IN,FLUID_OUT,false);group(json,"fluid_outputs",FLUID_OUT,SIZE,false);
            if (type.equals("rock_generator")) {
                for (String group : java.util.List.of("item_inputs", "fluid_inputs")) {
                    if (!json.has(group)) continue;
                    for (var value : json.getAsJsonArray(group)) {
                        var entry = value.getAsJsonObject();
                        entry.addProperty("consumed", false);
                        if (group.equals("item_inputs")) entry.addProperty("count", 1);
                        else entry.addProperty("amount", 1000);
                    }
                }
            }
        } else {
            boolean fixed=type.equals(RecipeForm.SHAPED) && RecipeForm.FIXED_SHAPED.equals(value(source,"type",""));
            json.addProperty("type",fixed?RecipeForm.FIXED_SHAPED:"minecraft:"+type);
            if(cells[OUTPUT]==null)throw new IllegalArgumentException("결과를 선택하세요.");
            json.add("result",cells[OUTPUT]);
            if(type.equals(RecipeForm.FURNACE)){
                if(cells[0]==null)throw new IllegalArgumentException("화로 재료를 선택하세요.");
                json.add("ingredient",cells[0]);json.addProperty("cookingtime",Integer.parseInt(ticks));
                double xp=Double.parseDouble(experience);
                if(!Double.isFinite(xp)||xp<0)throw new IllegalArgumentException("경험치는 0 이상입니다.");
                json.addProperty("experience",xp);
            } else if(type.equals(RecipeForm.SHAPELESS))group(json,"ingredients",0,OUTPUT,false);
            else if(!json.has("pattern")||!Arrays.equals(originalInputs,Arrays.copyOf(cells,OUTPUT))){
                var pattern=new JsonArray();var keys=new JsonObject();
                for(int y=0;y<3;y++){
                    StringBuilder row=new StringBuilder();
                    for(int x=0;x<3;x++){
                        int i=y*3+x;
                        char key=cells[i]==null?' ':(char)('A'+i); row.append(key);
                        if(key!=' ')keys.add(String.valueOf(key),cells[i]);
                    }
                    pattern.add(row.toString());
                }
                json.add("pattern",pattern);json.add("key",keys);
            }
        }
        if(machine()||type.equals(RecipeForm.SHAPELESS)){
            // Data recipes separate guaranteed and optional items. Remember the author's layout when packing loses it.
            json.remove("orionstech:editor_slots");
            var layout=new JsonArray();boolean changed=false;
            int[] bounds={0,OUTPUT,FLUID_IN,FLUID_OUT,SIZE};
            for(int r=0;r<4;r++){
                int packed=bounds[r];
                for(int pass=0;pass<(machine()&&r==1?2:1);pass++){
                    for(int i=bounds[r];i<bounds[r+1];i++){
                        if(cells[i]==null || machine()&&r==1&&(cells[i].getAsJsonObject().has("chance")!=(pass==1)))continue;
                        layout.add(i);
                        if(i!=packed++)changed=true;
                    }
                }
            }
            if(changed)json.add("orionstech:editor_slots",layout);
        }
        return json;
    }
    private void group(JsonObject json,String name,int from,int to,boolean chance){
        var entries=new JsonArray();
        for(int i=from;i<to;i++) if(cells[i]!=null){
            if(machine() && from==OUTPUT && cells[i].getAsJsonObject().has("chance")!=chance)continue;
            entries.add(cells[i]);
        }
        if(entries.isEmpty()&&!source.has(name))json.remove(name);else json.add(name,entries);
    }
    JsonArray outputIdentity(){
        var result=new JsonArray();
        for(int i=OUTPUT;i<SIZE;i++){
            if(!output(i))continue;
            if(cells[i]==null){result.add(JsonNull.INSTANCE);continue;}
            var cell=cells[i].getAsJsonObject();
            var identity=new JsonObject();
            String key=idKey(i);
            identity.addProperty(key,net.minecraft.resources.ResourceLocation.parse(cell.get(key).getAsString()).toString());
            if(cell.has("components")&&!cell.getAsJsonObject("components").isEmpty())
                identity.add("components",cell.get("components").deepCopy());
            result.add(identity);
        }
        return result;
    }
    String defaultName(){
        for(boolean optional:new boolean[]{false,true})for(int i=OUTPUT;i<SIZE;i++){
            if(!output(i)||cells[i]==null)continue;
            var obj=cells[i].getAsJsonObject();
            if((obj.has("chance")&&obj.get("chance").getAsDouble()<1)!=optional)continue;
            return net.minecraft.resources.ResourceLocation.parse(obj.get(idKey(i)).getAsString()).getPath();
        }
        throw new IllegalArgumentException("출력이 필요합니다.");
    }
}
