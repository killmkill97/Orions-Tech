package dev.oriontech.neoforge.recipeeditor;

import com.mojang.serialization.JsonOps;
import dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.oriontech.neoforge.machine.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.*;
import java.util.function.Supplier;

/** Browsing a registered recipe never grants write access to its source. */
final class RuntimeRecipeCatalog {
    record Entry(String type, String source, EditorList.Row row, Supplier<String> details) {}
    private final Map<String,Entry> entries = new LinkedHashMap<>();

    static RuntimeRecipeCatalog collect() {
        var catalog = new RuntimeRecipeCatalog();
        var level = Minecraft.getInstance().level;
        var manager = level.getRecipeManager();
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (var holder : manager.getRecipes()) {
            var recipe = holder.value();
            String type = recipe instanceof DataMachineRecipe data ? data.machine()
                    : BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).getPath();
            var result = recipe.getResultItem(level.registryAccess());
            var outputs = result.isEmpty() ? List.<EditorIcon>of() : List.of(item(result));
            catalog.add(holder.id().toString(), type, localSource(holder.id()), outputs,
                    () -> Recipe.CODEC.encodeStart(ops, recipe).result().map(RecipeSources.JSON::toJson)
                            .orElse(holder.id().toString()));
        }
        for (var recipe : MultiblockRecipeRegistry.all()) {
            var outputs = new ArrayList<EditorIcon>();
            for (var o : recipe.itemOutputs()) outputs.add(item(new ItemStack(BuiltInRegistries.ITEM.get(o.itemId()),o.count())));
            for (var o : recipe.fluidOutputs()) outputs.add(fluid(new FluidStack(BuiltInRegistries.FLUID.get(o.fluidId()),o.amountMb())));
            var type = recipe.multiblockId().getPath();
            String source = localSource(recipe.id());
            String folder=RecipeForm.sourceFolder(type);
            source = !folder.isEmpty() && source.startsWith(folder+"/") ? source.substring(folder.length()+1) : "";
            catalog.add(recipe.id().toString(),type,source,outputs,
                    () -> RecipeSources.JSON.toJson(MultiblockRecipeJsonReloadListener.toJson(recipe)));
        }
        for (var kind : MachineKind.values()) {
            for (var recipe : ProcessingRecipes.forMachine(kind,manager,true)) {
                var outputs = new ArrayList<EditorIcon>();
                for (var o : recipe.itemsOut()) outputs.add(item(o));
                for (var o : recipe.fluidsOut()) outputs.add(fluid(o));
                for (var o : recipe.chanceOutputs()) outputs.add(item(o.stack()));
                for (var o : recipe.chanceFluids()) outputs.add(fluid(o.stack()));
                String id = recipe.id();
                String source = "";
                if (id.startsWith("data/")) {
                    var parts = id.split("/",3);
                    if(parts.length!=3)continue;
                    id=parts[1]+":"+parts[2];
                    if(parts[1].equals("orionstech"))source=parts[2];
                } else id="orionstech:/processing/"+kind.id()+"/"+id;
                catalog.add(id,kind.id(),source,outputs,() -> describe(recipe));
            }
        }
        if (net.neoforged.fml.ModList.get().isLoaded("emi")) EditorEmiCatalog.addRecipes(catalog);
        return catalog;
    }

    private static String describe(ProcessingRecipe r) {
        var b=new StringBuilder(r.fePerTick()+" W · "+r.duration()+"틱");
        for (var i:r.itemsIn()) b.append("\n입력 ").append(i.options()).append(" ").append(i.tags()).append(" × ").append(i.count());
        for (var i:r.fluidIngredients()) b.append("\n유체 ").append(i.display().getHoverName().getString()).append(" ").append(i.amount()).append(" mB");
        for (var o:r.itemsOut()) b.append("\n출력 ").append(o);
        for (var o:r.fluidsOut()) b.append("\n출력 ").append(o);
        for (var o:r.chanceOutputs()) b.append("\n확률 출력 ").append(o.stack()).append(" ").append(o.chance()*100).append("%");
        for (var o:r.chanceFluids()) b.append("\n확률 출력 ").append(o.stack()).append(" ").append(o.chance()*100).append("%");
        return b.toString();
    }

    static String localSource(ResourceLocation id) { return id.getNamespace().equals("orionstech")?id.getPath():""; }
    static EditorIcon item(ItemStack stack) { return new EditorIcon(stack,FluidStack.EMPTY,stack.getCount(),false); }
    static EditorIcon fluid(FluidStack stack) { return new EditorIcon(ItemStack.EMPTY,stack,stack.getAmount(),false); }

    void add(String id,String type,String source,List<EditorIcon> outputs,Supplier<String> details) {
        String names = String.join(", ",outputs.stream().map(i->i.fluid().isEmpty()
                ? i.item().getHoverName().getString() : i.fluid().getHoverName().getString()).toList());
        String label = names.isEmpty() ? id : names;
        String hint = label+"\n"+id+"\n"+type;
        if(type.equals(RecipeForm.LCR)||id.contains("large_chemical_reactor"))hint+="\nLCR 대형 화학 반응기";
        entries.put(id,new Entry(type,source,new EditorList.Row(id,label,outputs,hint),details));
    }
    boolean contains(String id){return entries.containsKey(id);}
    Entry get(String id){return entries.get(id);}
    List<EditorList.Row> rows(String type){
        return entries.values().stream().filter(e->type==null||e.type.equals(type))
                .sorted(Comparator.comparing(e->e.row.id())).map(Entry::row).toList();
    }
}
