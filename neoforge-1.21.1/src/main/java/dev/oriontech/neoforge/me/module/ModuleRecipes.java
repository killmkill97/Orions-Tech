package dev.oriontech.neoforge.me.module;

import dev.oriontech.neoforge.filter.RecipeFilterEpoch;
import dev.oriontech.neoforge.machine.*;
import dev.oriontech.neoforge.me.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.item.crafting.RecipeManager;

/** Built once per kind and reload, shared by machines of every voltage. */
public final class ModuleRecipes {
    private static final Map<MachineKind,ModuleRecipes> indexes = new EnumMap<>(MachineKind.class);
    private static RecipeManager manager;
    private static int epoch;
    private record Query(int tier,MePatternSpec spec){}
    private final Map<Query,List<ProcessingRecipe>> matches=new LinkedHashMap<>(32,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Query,List<ProcessingRecipe>> eldest){return size()>512;}
    };
    private final Map<MeKey,List<ProcessingRecipe>> outputs = new HashMap<>();
    private final Map<ProcessingRecipe,String> signatures = new IdentityHashMap<>();

    private ModuleRecipes(List<ProcessingRecipe> recipes) {
        for (var recipe : recipes) {
            for (var key : ModuleRecipePlan.amounts(ModuleRecipePlan.guaranteed(recipe)).keySet())
                outputs.computeIfAbsent(key,k -> new ArrayList<>()).add(recipe);
        }
    }

    public static ModuleRecipes of(SingleMachineBlockEntity machine) {
        var current = machine.getLevel().getRecipeManager();
        if (manager != current || epoch != RecipeFilterEpoch.datapackGeneration) {
            indexes.clear();
            manager = current;
            epoch = RecipeFilterEpoch.datapackGeneration;
        }
        return indexes.computeIfAbsent(machine.kind(),k -> new ModuleRecipes(ProcessingRecipes.forMachine(k,current,false)));
    }

    public List<ProcessingRecipe> candidates(SingleMachineBlockEntity machine, MePatternSpec spec) {
        if (spec == null || spec.outputs().isEmpty()) return List.of();
        var query=new Query(machine.selectedTier(),spec);
        var known=matches.get(query);
        if(known!=null)return known;
        var result = new ArrayList<ProcessingRecipe>();
        for (var recipe : outputs.getOrDefault(spec.outputs().getFirst().key(),List.of())) {
            if (recipe.tier().ordinal() <= machine.selectedTier() && ModuleRecipePlan.outputsMatch(recipe,spec)
                    && ModuleRecipePlan.allocate(recipe,spec.inputs(),null) != null) result.add(recipe);
        }
        var completed=List.copyOf(result);
        matches.put(query,completed);
        return completed;
    }

    public String signature(ProcessingRecipe recipe, HolderLookup.Provider registries) {
        return signatures.computeIfAbsent(recipe,r -> {
            var tag = new CompoundTag();
            // 기존 ME 패턴과 대기 작업의 서명에만 예전 회로 ID와 LV 태그의 보조 항목을 유지한다.
            String prefix="data/orionstech/machine/circuit_assembler/";
            String id=r.id().startsWith(prefix) ? r.id().substring(prefix.length()) : r.id();
            tag.putString("id",id);
            tag.putInt("power",r.fePerTick());
            tag.putInt("time",r.duration());
            var inputs = new ListTag();
            for (var i : r.itemsIn()) {
                var t = new CompoundTag();
                var options = new ListTag();
                i.options().forEach(item -> options.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString())));
                if(id.equals("advanced2_original") && options.isEmpty() && i.tags().size()==1
                        && i.tags().getFirst().location().toString().equals("c:circuits/lv"))
                    options.add(StringTag.valueOf("orionstech:advanced1"));
                i.tags().forEach(key -> options.add(StringTag.valueOf("#"+key.location())));
                t.put("items",options);
                t.putInt("count",i.count());
                t.putBoolean("consume",i.consumed());
                inputs.add(t);
            }
            for (var f : r.fluidIngredients()) {
                var t = new CompoundTag();
                if (f.tag()!=null) t.putString("tag",f.tag().location().toString());
                else t.put("fluid",f.exact().save(registries));
                t.putInt("count",f.amount());
                t.putBoolean("consume",f.consumed());
                inputs.add(t);
            }
            tag.put("inputs",inputs);
            var out = new ListTag();
            for (var stack : ModuleRecipePlan.guaranteed(r)) {
                var t = stack.key().save(registries);
                t.putLong("amount",stack.amount());
                out.add(t);
            }
            for (var chance : r.chanceOutputs()) {
                var t = new CompoundTag();
                t.put("item",chance.stack().save(registries));
                for (var tier : PowerTier.values()) t.putDouble(tier.name(),chance.chanceAt(tier));
                out.add(t);
            }
            for (var chance : r.chanceFluids()) {
                var t = new CompoundTag();
                t.put("fluid",chance.stack().save(registries));
                t.putDouble("chance",chance.chance());
                out.add(t);
            }
            tag.put("outputs",out);
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(tag.toString().getBytes(StandardCharsets.UTF_8)));
            } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        });
    }
}
