package dev.oriontech.neoforge.distillation;
import java.util.*;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import dev.kmutliblock.recipe.*;
public record TowerSync(List<String> recipes) implements CustomPacketPayload {
 public static final Type<TowerSync> TYPE=new Type<>(ResourceLocation.parse("orionstech:tower_recipes"));
 public static List<MultiblockRecipe> CLIENT=List.of();
 public static List<MultiblockRecipe> vacuumCoolerRecipes=List.of();
 public static List<MultiblockRecipe> laserRecipes=List.of();
 public static List<MultiblockRecipe> chemicalReactorRecipes=List.of();
 public static final StreamCodec<RegistryFriendlyByteBuf,TowerSync> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.recipes.size());for(var r:p.recipes)b.writeUtf(r,32767);},b->{int n=b.readVarInt();if(n<0||n>4096)throw new IllegalArgumentException();var list=new ArrayList<String>();for(int i=0;i<n;i++)list.add(b.readUtf(32767));return new TowerSync(list);});
 public Type<? extends CustomPacketPayload> type(){return TYPE;}
 public static void register(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e){e.registrar("1").playToClient(TYPE,CODEC,(p,c)->c.enqueueWork(()->{var list=new ArrayList<MultiblockRecipe>();for(var s:p.recipes){var j=com.google.gson.JsonParser.parseString(s).getAsJsonObject();list.add(MultiblockRecipeJsonReloadListener.parseRecipe(ResourceLocation.parse(j.get("id").getAsString()),j));}CLIENT=list.stream().filter(r->r.multiblockId().equals(TowerRuntime.ID)).toList();
 vacuumCoolerRecipes=list.stream().filter(r->r.multiblockId().equals(dev.oriontech.neoforge.registry.ModVacuumCooler.ID)).toList();
 laserRecipes=list.stream().filter(r->r.multiblockId().equals(dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver.ID)).toList();
 chemicalReactorRecipes=list.stream().filter(r->r.multiblockId().equals(dev.oriontech.neoforge.registry.ModLargeChemicalReactor.ID)).toList();if(net.neoforged.fml.ModList.get().isLoaded("emi"))dev.oriontech.neoforge.compat.emi.EbfEmiRefresh.refresh();}));}
 public static void sync(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
     var serialized = new ArrayList<String>();
     for (var machine : List.of(TowerRuntime.ID, dev.oriontech.neoforge.registry.ModLargeChemicalReactor.ID,
             dev.oriontech.neoforge.registry.ModVacuumCooler.ID, dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver.ID)) {
         for (var recipe : MultiblockRecipeRegistry.forMultiblock(machine)) {
             if (dev.oriontech.neoforge.multiblock.InheritedMachineRecipes.isInherited(recipe)) continue;
             // The six built-in engravings already have dedicated EMI displays.
             if (dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime.catalystFor(recipe.id()) != null) continue;
             serialized.add(MultiblockRecipeJsonReloadListener.toJson(recipe).toString());
         }
     }
     var packet = new TowerSync(serialized);
     event.getRelevantPlayers().forEach(player ->
             net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, packet));
 }
}
