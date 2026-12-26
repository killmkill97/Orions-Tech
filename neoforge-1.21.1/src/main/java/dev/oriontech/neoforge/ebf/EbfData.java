package dev.oriontech.neoforge.ebf;

import com.google.gson.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import java.util.*;

/** 코일 종류/등급과 레시피 요구 등급은 모두 데이터 팩에서 공급한다. 누락은 허용하지 않는다. */
public final class EbfData {
    private static volatile Map<ResourceLocation,Integer> coils=Map.of(),requirements=Map.of();
    private static volatile List<String> wireRecipes=List.of();
    private static volatile Map<ResourceLocation,Boolean> smeltingRestrictions = Map.of();
    public record Coil(ResourceLocation block, int grade) {}
    public record Display(dev.kmutliblock.recipe.MultiblockRecipe recipe,int grade,boolean restrictInputSmelting,ResourceLocation coilBlock,List<Coil> options){
        public Component coilName() {
            return coilBlock == null ? EbfData.coilName(grade) : BuiltInRegistries.BLOCK.get(coilBlock).getName();
        }
    }
    private static boolean restrictInputSmelting(JsonObject recipe) {
        // Direct TMC alloy recipes must not lock their individual ingredients by default.
        return recipe.has("restrict_input_smelting") ? recipe.get("restrict_input_smelting").getAsBoolean()
                : EbfRuntime.ID.toString().equals(recipe.get("multiblock").getAsString());
    }
    public static boolean restrictInputSmelting(dev.kmutliblock.recipe.MultiblockRecipe recipe) {
        return smeltingRestrictions.getOrDefault(EbfGasRecipes.original(recipe.id()), EbfRuntime.ID.equals(recipe.multiblockId()));
    }
    private static volatile List<Display> clientRecipes;
    public static List<String> wireRecipes() {
        var profiles = new JsonObject();
        coils.entrySet().stream().sorted(Map.Entry.<ResourceLocation,Integer>comparingByValue()
                .thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> profiles.addProperty(entry.getKey().toString(),entry.getValue()));
        return java.util.stream.Stream.concat(wireRecipes.stream(), EbfGasRecipes.displayData().stream()).map(text -> {
            var json = JsonParser.parseString(text).getAsJsonObject();
            minimumCoil(json.get("required_coil_grade").getAsInt()).ifPresent(id -> json.addProperty("_coil_block", id.toString()));
            if (!json.has("pressure")) {
                var machine = ResourceLocation.parse(json.get("multiblock").getAsString());
                dev.kmutliblock.multiblock.MultiblockDefinitions.get(machine)
                        .map(dev.kmutliblock.multiblock.MachineDefinition::pressure).ifPresent(rule -> rule.write(json));
            }
            if (!json.has("heat_per_fe") && !json.has("heat_per_tick") && EbfRuntime.TMC.toString().equals(json.get("multiblock").getAsString())) {
                dev.kmutliblock.multiblock.MultiblockDefinitions.get(EbfRuntime.TMC).ifPresent(def ->
                        json.addProperty("heat_per_fe",java.math.BigDecimal.valueOf(def.microHuPerFe(),6)));
            }
            json.add("_coil_grades", profiles);
            return json.toString();
        }).toList();
    }
    public static void receive(List<String> json){
        var result=new ArrayList<Display>();
        for(var text:json){
            var o=JsonParser.parseString(text).getAsJsonObject();
            var id=ResourceLocation.parse(o.get("_id").getAsString());
            int grade=o.get("required_coil_grade").getAsInt();
            var options=new ArrayList<Coil>();
            if(o.has("_coil_grades")) o.getAsJsonObject("_coil_grades").entrySet().forEach(entry -> {
                int actual=entry.getValue().getAsInt();
                if(actual>=grade) options.add(new Coil(ResourceLocation.parse(entry.getKey()),actual));
            });
            result.add(new Display(dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener.parseRecipe(id,o),
                    grade,restrictInputSmelting(o),o.has("_coil_block") ? ResourceLocation.parse(o.get("_coil_block").getAsString()) : null,List.copyOf(options)));
        }
        clientRecipes=List.copyOf(result);
    }
    public static List<Display> displayRecipes(){
        if(clientRecipes!=null)return clientRecipes;
        try{
            var bundled=new ArrayList<Display>();
            for(String name:List.of("aluminum","silicon","silicon_boule","solder_alloy","stainless_steel","kanthal","nichrome","hot_titanium","inconel_718","chromoly_steel","magnalium","nickel_aluminide",
                    "duralumin","titanium_palladium","aluminum_bronze","silumin","naval_brass","manganese_steel")){
                var recipe=bundledRecipe(EbfRuntime.ID,name);if(recipe!=null)bundled.add(recipe);
            }
            for(String name:List.of("tungsten","tungsten_steel")){
                var recipe=bundledRecipe(EbfRuntime.TMC,name);if(recipe!=null)bundled.add(recipe);
            }
            return List.copyOf(bundled);
        }catch(java.io.IOException error){throw new IllegalStateException(error);}
    }
    private static Display bundledRecipe(ResourceLocation machine,String name)throws java.io.IOException{
        try(var stream=EbfData.class.getResourceAsStream("/data/orionstech/kmutliblock/recipes/"+machine.getPath()+"/"+name+".json")){
            if(stream==null)return null;
            var o=JsonParser.parseReader(new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var id=machine.withSuffix("/"+name);
            return new Display(dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener.parseRecipe(id,o),o.get("required_coil_grade").getAsInt(),restrictInputSmelting(o), null,List.of());
        }
    }
    public static int grade(ResourceLocation block){return coils.getOrDefault(block,0);}
    /** EMI에는 숫자 등급 대신 그 등급을 만족하는 가장 낮은 코일의 실제 이름을 표시한다. */
    public static Component coilName(int requiredGrade){
        var profile=minimumCoil(requiredGrade);
        if(profile.isEmpty())return Component.translatable("emi.orionstech.ebf.unknown_coil");
        var block=BuiltInRegistries.BLOCK.get(profile.get());
        return block==net.minecraft.world.level.block.Blocks.AIR?Component.translatable("emi.orionstech.ebf.unknown_coil"):block.getName();
    }
    private static Optional<ResourceLocation> minimumCoil(int grade) {
        return coils.entrySet().stream().filter(entry -> entry.getValue() >= grade)
                .min(Comparator.<Map.Entry<ResourceLocation,Integer>>comparingInt(Map.Entry::getValue).thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getKey);
    }
    public static int required(ResourceLocation recipe){return requirements.getOrDefault(EbfGasRecipes.original(recipe),Integer.MAX_VALUE);}
    public static Map<ResourceLocation,Integer> parseCoils(Map<ResourceLocation,JsonElement> json){
        var result=new HashMap<ResourceLocation,Integer>();
        json.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry->{var o=entry.getValue().getAsJsonObject();int grade=o.get("grade").getAsInt();if(grade<1)throw new IllegalArgumentException("Coil grade must be positive: "+entry.getKey());var block=ResourceLocation.parse(o.get("block").getAsString());if(result.put(block,grade)!=null)throw new IllegalArgumentException("Duplicate coil profile: "+block);});return Map.copyOf(result);
    }
    public static Map<ResourceLocation,Integer> parseRequirements(Map<ResourceLocation,JsonElement> json){
        var result=new HashMap<ResourceLocation,Integer>();for(var entry:json.entrySet()){
            var o=entry.getValue().getAsJsonObject();if(!o.has("multiblock")||!EbfRuntime.isFurnace(ResourceLocation.tryParse(o.get("multiblock").getAsString())))continue;
            if(!o.has("hooks")||!o.getAsJsonObject("hooks").has("on_start")||!o.getAsJsonObject("hooks").has("on_processing_tick")
                    ||!o.getAsJsonObject("hooks").get("on_start").getAsString().equals("orionstech:ebf/start")
                    ||!o.getAsJsonObject("hooks").get("on_processing_tick").getAsString().equals("orionstech:ebf/tick"))throw new IllegalArgumentException("EBF power/pause hooks are required: "+entry.getKey());
            int grade=o.get("required_coil_grade").getAsInt();if(grade<1)throw new IllegalArgumentException("Required coil grade must be positive: "+entry.getKey());result.put(entry.getKey(),grade);
        }return Map.copyOf(result);
    }
    public static int uniformGrade(List<ResourceLocation> blocks,Map<ResourceLocation,Integer> profiles){
        if(blocks.isEmpty())return 0;var type=blocks.getFirst();if(blocks.stream().anyMatch(b->!b.equals(type)))return 0;return profiles.getOrDefault(type,0);
    }
    public static SimpleJsonResourceReloadListener coilListener(){return new SimpleJsonResourceReloadListener(new Gson(),"ebf/coils"){
        @Override protected void apply(Map<ResourceLocation,JsonElement> json,ResourceManager manager,ProfilerFiller profiler){coils=parseCoils(json);}
    };}
    public static SimpleJsonResourceReloadListener recipeListener(){return new SimpleJsonResourceReloadListener(new Gson(),"kmutliblock/recipes"){
        @Override protected void apply(Map<ResourceLocation,JsonElement> json,ResourceManager manager,ProfilerFiller profiler){requirements=parseRequirements(json);
            smeltingRestrictions=requirements.keySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                    id -> id, id -> restrictInputSmelting(json.get(id).getAsJsonObject())));
            wireRecipes=requirements.keySet().stream().sorted().map(id->{var copy=json.get(id).getAsJsonObject().deepCopy();copy.addProperty("_id",id.toString());return copy.toString();}).toList();}
    };}
    private EbfData(){}
}


