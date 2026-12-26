package dev.oriontech.neoforge.machine;

import dev.kmutliblock.recipe.*;
import dev.oriontech.neoforge.ebf.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;

/** Keep server and EMI restrictions in sync with both furnace recipe sets. */
public final class DustMeltingRules {
    private static volatile Set<ResourceLocation> serverInputs,clientInputs;
    private static final class Defaults {
        static final Set<ResourceLocation> INPUTS=inputs(EbfData.displayRecipes().stream().filter(EbfData.Display::restrictInputSmelting).map(EbfData.Display::recipe));
    }
    private static Set<ResourceLocation> inputs(java.util.stream.Stream<MultiblockRecipe> recipes){
        var ids=new HashSet<ResourceLocation>();
        // Titanium metal is unlocked by cooling the reduction product.
        ids.add(ResourceLocation.parse("orionstech:titanium_dust"));
        recipes.forEach(recipe -> recipe.itemInputs().forEach(input -> ids.add(input.itemId())));
        return Set.copyOf(ids);
    }
    public static Set<ResourceLocation> restricted(boolean client){
        var current=client?clientInputs:serverInputs;
        return current==null?Defaults.INPUTS:current;
    }
    public static void updateServer(Collection<MultiblockRecipe> recipes){
        serverInputs=inputs(recipes.stream().filter(r -> EbfRuntime.isFurnace(r.multiblockId())).filter(EbfData::restrictInputSmelting));
    }
    public static void refreshServer(){
        serverInputs=inputs(java.util.stream.Stream.of(EbfRuntime.ID,EbfRuntime.TMC)
                .flatMap(id -> MultiblockRecipeRegistry.forMultiblock(id).stream()).filter(EbfData::restrictInputSmelting));
    }
    public static void receive(List<String> ids){clientInputs=Set.copyOf(ids.stream().map(ResourceLocation::parse).toList());MetalProcessingRecipes.invalidateFilters();}
    public static boolean blocks(ProcessingRecipe.ItemInput dust,boolean client){
        for(var id:restricted(client)){
            var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
            if(item!=net.minecraft.world.item.Items.AIR&&dust.matches(new net.minecraft.world.item.ItemStack(item)))return true;
        }
        return false;
    }
    public static List<String> wire(){return restricted(false).stream().sorted().map(ResourceLocation::toString).toList();}
    public static void tick(ServerTickEvent.Post event){
        // 스크립트로 등록/제거된 레시피도 반영하며 기계별/틱별 전체 검색을 하지 않는다.
        if(event.getServer().getTickCount()%20==0){
            var previous=restricted(false);refreshServer();
            if(!previous.equals(restricted(false)))net.neoforged.neoforge.network.PacketDistributor.sendToAllPlayers(
                new EbfRecipeSync(EbfData.wireRecipes(),wire()));
        }
    }
    private DustMeltingRules(){}
}
