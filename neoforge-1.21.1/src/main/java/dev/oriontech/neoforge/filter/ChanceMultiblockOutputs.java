package dev.oriontech.neoforge.filter;
import com.google.gson.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import net.minecraft.nbt.*;
import java.util.*;

/** Optional outputs live beside the original Kmutliblock JSON format without changing its JAR. */
public final class ChanceMultiblockOutputs {
    private static Map<ResourceLocation,List<ProcessingRecipe.ChanceOutput>> recipes=Map.of();
    private static final String KEY="orionstech_pending_chance_outputs";
    public static List<ProcessingRecipe.ChanceOutput> possible(ResourceLocation recipe){return recipes.getOrDefault(dev.oriontech.neoforge.ebf.EbfGasRecipes.original(recipe),List.of());}
    public static SimpleJsonResourceReloadListener listener(){return new SimpleJsonResourceReloadListener(new Gson(),"kmutliblock/recipes"){
        @Override protected void apply(Map<ResourceLocation,JsonElement> json,ResourceManager manager,ProfilerFiller profiler){
            var next=new HashMap<ResourceLocation,List<ProcessingRecipe.ChanceOutput>>();
            for(var entry:json.entrySet()){
                var object=entry.getValue().getAsJsonObject();if(!object.has("chance_item_outputs"))continue;
                var outputs=new ArrayList<ProcessingRecipe.ChanceOutput>();
                for(var value:object.getAsJsonArray("chance_item_outputs")){var o=value.getAsJsonObject();var id=ResourceLocation.parse(o.get("item").getAsString());int count=o.has("count")?o.get("count").getAsInt():1;double chance=o.get("chance").getAsDouble();if(!BuiltInRegistries.ITEM.containsKey(id)||count<1||count>9999)throw new IllegalArgumentException("Invalid optional output: "+entry.getKey());outputs.add(new ProcessingRecipe.ChanceOutput(new ItemStack(BuiltInRegistries.ITEM.get(id),count),chance));}
                next.put(entry.getKey(),List.copyOf(outputs));
            }recipes=Map.copyOf(next);
        }
    };}
    public static void start(ApiMachineControllerBlockEntity controller,ResourceLocation recipe){
        var saved=new ListTag();for(var output:possible(recipe)){var entry=new CompoundTag();entry.put("stack",output.stack().save(controller.getLevel().registryAccess()));entry.putDouble("chance",output.chance());saved.add(entry);}controller.getPersistentData().put(KEY,saved);controller.setChanged();
    }
    public static void finish(ApiMachineControllerBlockEntity controller,List<OutputPlan.Port> ports){
        var saved=controller.getPersistentData().getList(KEY,Tag.TAG_COMPOUND);
        for(int i=0;i<controller.batchParallel();i++) for(var value:saved){var entry=(CompoundTag)value;if(controller.getLevel().random.nextDouble()>=entry.getDouble("chance"))continue;
            var output=ItemStack.parseOptional(controller.getLevel().registryAccess(),entry.getCompound("stack"));
            for(var port:ports){if(output.isEmpty())break;if(!port.accepts().test(output))continue;var held=port.read().get();if(!held.isEmpty()&&!ItemStack.isSameItemSameComponents(held,output))continue;int n=Math.min(output.getCount(),Math.max(0,OutputPlan.limit(port,output)-(held.isEmpty()?0:held.getCount())));if(n>0){port.write().accept(output.copyWithCount((held.isEmpty()?0:held.getCount())+n));output.shrink(n);}}
            if(!output.isEmpty())dev.oriontech.neoforge.me.MeMultiblocks.keepOptionalRemainder(controller,output);
        }
        controller.getPersistentData().remove(KEY);controller.setChanged();
    }
    private ChanceMultiblockOutputs(){}
}
