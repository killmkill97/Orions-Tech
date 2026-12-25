package dev.oriontech.neoforge.recipeeditor;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import dev.oriontech.neoforge.machine.DataMachineRecipe;
import dev.oriontech.neoforge.machine.MachineKind;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.Recipe;
import java.util.*;

final class RecipeForm {
    static final String SHAPED="crafting_shaped", SHAPELESS="crafting_shapeless", FURNACE="smelting";
    static final String FIXED_SHAPED="orionstech:crafting_fixed_shaped";
    static final String LCR="large_chemical_reactor";
    static final String TMC="thermobaric_metallurgical_complex";
    static final String VACUUM="vacuum_cooler";
    static final String EBF="electric_blast_furnace";
    static final String TOWER="distillation_tower";
    static String sourceFolder(String type) {
        return switch(type) { case LCR, EBF, TMC, VACUUM -> type; case TOWER -> "distillation"; default -> ""; };
    }
    static final List<String> TYPES;
    static {
        var types=new ArrayList<>(List.of(SHAPED,SHAPELESS,FURNACE));
        for (var kind:MachineKind.values()) types.add(kind.id());
        types.add(LCR);
        types.add(TOWER);
        types.add(EBF);
        types.add(TMC);
        types.add(VACUUM);
        TYPES=List.copyOf(types);
    }
    static String typeOf(JsonObject recipe) {
        if (recipe.has("multiblock") && ("orionstech:"+VACUUM).equals(recipe.get("multiblock").getAsString())) return VACUUM;
        if (recipe.has("multiblock") && ("orionstech:"+EBF).equals(recipe.get("multiblock").getAsString())) return EBF;
        if (recipe.has("multiblock") && ("orionstech:"+TMC).equals(recipe.get("multiblock").getAsString())) return TMC;
        if (recipe.has("multiblock") && ("orionstech:"+LCR).equals(recipe.get("multiblock").getAsString())) return LCR;
        if (recipe.has("multiblock") && ("orionstech:"+TOWER).equals(recipe.get("multiblock").getAsString())) return TOWER;
        String type=recipe.get("type").getAsString();
        if (type.equals("orionstech:machine")) return recipe.get("machine").getAsString();
        return switch(type) {
            case "minecraft:crafting_shaped", FIXED_SHAPED -> SHAPED;
            case "minecraft:crafting_shapeless" -> SHAPELESS;
            case "minecraft:smelting" -> FURNACE;
            default -> "";
        };
    }

    static void validate(String selected,JsonObject data,HolderLookup.Provider registries) {
        if (!TYPES.contains(selected)||!selected.equals(typeOf(data))) throw new IllegalArgumentException("선택한 기계와 JSON 종류가 다릅니다.");
        if (!sourceFolder(selected).isEmpty()) {
            if (selected.equals(EBF) || selected.equals(TMC)) dev.oriontech.neoforge.ebf.EbfData.parseRequirements(
                    Map.of(net.minecraft.resources.ResourceLocation.parse("orionstech:editor/preview"),data));
            if(selected.equals(TOWER) && (!data.has("fluid_inputs") || data.getAsJsonArray("fluid_inputs").size()!=1
                    || !data.has("fluid_outputs") || data.getAsJsonArray("fluid_outputs").isEmpty()
                    || data.has("item_inputs") || data.has("item_outputs") || data.has("chance_item_outputs")))
                throw new IllegalArgumentException("증류탑에는 유체 입력 한 종류와 층별 유체 출력이 필요합니다.");
            for (String group : List.of("item_inputs","item_outputs","fluid_inputs","fluid_outputs","chance_item_outputs")) {
                if (!data.has(group)) continue;
                for (var value : data.getAsJsonArray(group)) {
                    var entry=value.getAsJsonObject();
                    boolean catalyst = entry.has("consumed") && !entry.get("consumed").getAsBoolean();
                    if (entry.has("tag") || catalyst && !(selected.equals(LCR) && group.equals("item_inputs"))
                            || entry.has("chance_by_tier") || entry.has("chance_increase_per_tier")
                            || !group.equals("chance_item_outputs") && entry.has("chance"))
                        throw new IllegalArgumentException("이 멀티블록 레시피는 고정 재료와 아이템 확률 출력을 지원합니다.");
                    if (group.equals("chance_item_outputs") && !(entry.get("chance").getAsDouble()>=0 && entry.get("chance").getAsDouble()<=1))
                        throw new IllegalArgumentException("확률은 0~100%입니다.");
                    boolean fluid=group.startsWith("fluid");
                    var key=net.minecraft.resources.ResourceLocation.parse(entry.get(fluid?"fluid":"item").getAsString());
                    if (!(fluid?net.minecraft.core.registries.BuiltInRegistries.FLUID.containsKey(key)
                            :net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key)))
                        throw new IllegalArgumentException("등록되지 않은 재료 " + key);
                }
            }
            dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener.parseRecipe(
                    net.minecraft.resources.ResourceLocation.parse("orionstech:editor/preview"), data);
            return;
        }
        var recipe=Recipe.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE),data).getOrThrow();
        if (recipe instanceof DataMachineRecipe machine) {
            var kind=MachineKind.valueOf(selected.toUpperCase(Locale.ROOT));
            if (machine.convert("editor",kind)==null) throw new IllegalArgumentException("기계의 입출력 한도, 재료 ID 또는 확률 설정을 확인하세요.");
        } else if (selected.equals(FURNACE) && data.has("cookingtime") && data.get("cookingtime").getAsInt()<=0)
            throw new IllegalArgumentException("처리 시간은 1틱 이상이어야 합니다.");
    }
}

