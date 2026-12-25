package dev.oriontech.neoforge.me;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import java.util.*;

/** Committed ME work remains a work record, never turns back into refundable input materials. */
public final class MeJobState {
    public static final String ORIGIN="orionstech_me_work_origin";
    private static final List<String> WORK_KEYS=List.of("Recipe","BatchParallel","ActiveRecipeData","Progress","RecipeHookStart","RecipeHookTick","RecipeHookFinish","RecipeHookFail","FunctionRecipeSpeed","FunctionRecipeSpeedRemainder","FunctionRecipeEnergy","FunctionOutputCounts","FunctionRecipeOutputCounts","FunctionRecipeStateInitialized");
    public static boolean active(ApiMachineControllerBlockEntity c){return ((MeControllerAccess)(Object)c).orionstech$activeRecipe()!=null;}
    public static void capture(ApiMachineControllerBlockEntity c){
        if(dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime.owns(c)){MeLargeFurnace.capture(c);return;}
        if(!(c.getLevel() instanceof ServerLevel level)||!active(c))return;var origin=c.getPersistentData().getCompound(ORIGIN);if(!origin.hasUUID("id")||!origin.hasUUID("token"))return;
        var data=MeDeviceData.get(level,origin.getUUID("id"));if(data.job.hasUUID("token")&&!data.job.getUUID("token").equals(origin.getUUID("token")))return;
        var full=c.saveWithFullMetadata(level.registryAccess());var work=new CompoundTag();for(var key:WORK_KEYS)if(full.contains(key))work.put(key,full.get(key).copy());if(!work.contains("Recipe"))return;
        var job=new CompoundTag();job.putUUID("token",origin.getUUID("token"));job.putInt("slot",origin.getInt("slot"));job.putString("machine",c.targetDefinitionId().toString());job.put("work",work);job.put("origin_data",origin.copy());job.put("chance",c.getPersistentData().getList("orionstech_pending_chance_outputs",Tag.TAG_COMPOUND).copy());
        dev.oriontech.neoforge.multiblock.InheritedMachineRecipes.copyRolls(c.getPersistentData(),job);
        if(!job.equals(data.job)){data.job=job;data.changed();}
    }
    public static void beforeTick(ApiMachineControllerBlockEntity c){
        if(!c.isFormed()||active(c)||!(c.getLevel() instanceof ServerLevel level))return;
        for(var d:MeMultiblocks.devices(c)){var data=d.data();var job=data.job;if(d.kind()!=MeHatches.Kind.PATTERN||job.isEmpty()||!job.getString("machine").equals(c.targetDefinitionId().toString()))continue;
            var work=job.getCompound("work");var id=net.minecraft.resources.ResourceLocation.tryParse(work.getString("Recipe"));if(id==null||dev.kmutliblock.recipe.MultiblockRecipeRegistry.get(id).isEmpty())return;
            var full=c.saveWithFullMetadata(level.registryAccess());for(var key:WORK_KEYS)if(work.contains(key))full.put(key,work.get(key).copy());
            var origin=job.getCompound("origin_data").copy();origin.putUUID("id",d.id());origin.putInt("slot",job.getInt("slot"));var token=UUID.randomUUID();origin.putUUID("token",token);job.putUUID("token",token);var persistent=full.getCompound("NeoForgeData");persistent.put(ORIGIN,origin);persistent.put("orionstech_pending_chance_outputs",job.getList("chance",Tag.TAG_COMPOUND).copy());dev.oriontech.neoforge.multiblock.InheritedMachineRecipes.copyRolls(job,persistent);full.put("NeoForgeData",persistent);
            c.loadWithComponents(full,level.registryAccess());MeLegacyWork.start(c);data.changed();c.setChanged();return;
        }
    }
    public static boolean owns(ApiMachineControllerBlockEntity c){var origin=c.getPersistentData().getCompound(ORIGIN);if(!origin.hasUUID("id")||!(c.getLevel() instanceof ServerLevel level))return false;var job=MeDeviceData.get(level,origin.getUUID("id")).job;return !job.hasUUID("token")||origin.hasUUID("token")&&job.getUUID("token").equals(origin.getUUID("token"));}
    public static void finish(ApiMachineControllerBlockEntity c){var origin=c.getPersistentData().getCompound(ORIGIN);if(origin.hasUUID("id")&&c.getLevel() instanceof ServerLevel level&&owns(c)){var data=MeDeviceData.get(level,origin.getUUID("id"));data.job=new CompoundTag();data.changed();}}
    private MeJobState(){}
}
