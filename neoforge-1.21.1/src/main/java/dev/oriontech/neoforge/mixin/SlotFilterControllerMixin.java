package dev.oriontech.neoforge.mixin;
import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.filter.*;
import dev.oriontech.neoforge.multiblock.InheritedMachineRecipes;
import dev.oriontech.neoforge.me.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.*;

@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class SlotFilterControllerMixin {
    @Shadow private List<ItemBusBlockEntity> itemBuses(ServerLevel level,PartRole role){throw new AssertionError();}
    @Shadow private List<FluidHatchBlockEntity> fluidHatches(ServerLevel level,PartRole role){throw new AssertionError();}
    @Shadow private boolean canFitOutputs(ServerLevel level,MultiblockRecipe recipe){throw new AssertionError();}
    @Unique private List<ItemStack> orionstech$outputs(MultiblockRecipe recipe){if (InheritedMachineRecipes.isInherited(recipe)) return InheritedMachineRecipes.items((ApiMachineControllerBlockEntity)(Object)this, recipe); return recipe.itemOutputs().stream().map(o->new ItemStack(BuiltInRegistries.ITEM.get(o.itemId()),o.count())).toList();}
    @Unique private java.util.List<net.neoforged.neoforge.fluids.FluidStack> orionstech$fluids(MultiblockRecipe recipe){if (InheritedMachineRecipes.isInherited(recipe)) return InheritedMachineRecipes.fluids((ApiMachineControllerBlockEntity)(Object)this, recipe); return recipe.fluidOutputs().stream().map(f->new net.neoforged.neoforge.fluids.FluidStack(BuiltInRegistries.FLUID.get(f.fluidId()),f.amountMb())).toList();}
    @Inject(method="consumeInputs",at=@At("RETURN"),remap=false)
    private void orionstech$rememberChance(ServerLevel level,MultiblockRecipe recipe,CallbackInfoReturnable<Boolean> result){if(result.getReturnValueZ())ChanceMultiblockOutputs.start((ApiMachineControllerBlockEntity)(Object)this,recipe.id());}
    @Inject(method="canConsumeInputs",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$select(ServerLevel level,MultiblockRecipe recipe,CallbackInfoReturnable<Boolean> result){
        var c=(ApiMachineControllerBlockEntity)(Object)this;
        if(dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime.owns(c) && !MeMultiblocks.hasDevices(c)
                &&!dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime.hasCatalyst(recipe,itemBuses(level,PartRole.ITEM_INPUT))){result.setReturnValue(false);return;}
        if(dev.oriontech.neoforge.vacuum.VacuumCoolerRuntime.requiresAirIntake(recipe) && !MeMultiblocks.hasDevices(c)
                &&!dev.oriontech.neoforge.vacuum.VacuumCoolerRuntime.hasCatalyst(recipe,itemBuses(level,PartRole.ITEM_INPUT))){result.setReturnValue(false);return;}
        if ((dev.oriontech.neoforge.registry.ModLargeChemicalReactor.ID.equals(c.targetDefinitionId())
                || dev.oriontech.neoforge.registry.ModLargeElectrolyzer.ID.equals(c.targetDefinitionId()))
                && dev.oriontech.neoforge.machine.PowerTier.forRecipePower(recipe.energyPerTick()).ordinal()
                    > dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime.selected(c)) {
            result.setReturnValue(false);
            return;
        }
        MeMultiblocks.prepare(c,recipe);
        if(!canFitOutputs(level,recipe))result.setReturnValue(false);
        else if(InheritedMachineRecipes.isInherited(recipe) || MeMultiblocks.hasDevices(c))result.setReturnValue(MeMultiblocks.configured(c,recipe)&&MeMultiblocks.inputs(c,recipe,itemBuses(level,PartRole.ITEM_INPUT),fluidHatches(level,PartRole.FLUID_INPUT),false));
    }
    @Inject(method="consumeInputs",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$consumeMe(ServerLevel level,MultiblockRecipe recipe,CallbackInfoReturnable<Boolean> result){
        var c=(ApiMachineControllerBlockEntity)(Object)this;
        if(dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime.owns(c) && !MeMultiblocks.hasDevices(c)
                &&!dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime.hasCatalyst(recipe,itemBuses(level,PartRole.ITEM_INPUT))){result.setReturnValue(false);return;}
        if(dev.oriontech.neoforge.vacuum.VacuumCoolerRuntime.requiresAirIntake(recipe) && !MeMultiblocks.hasDevices(c)){
            if(!dev.oriontech.neoforge.vacuum.VacuumCoolerRuntime.hasCatalyst(recipe,itemBuses(level,PartRole.ITEM_INPUT)))result.setReturnValue(false);
            else result.setReturnValue(true); // Air intake is the required recipe input, but remains in the bus.
            return;
        }
        if(InheritedMachineRecipes.isInherited(recipe) || MeMultiblocks.hasDevices(c)){
            boolean consumed=MeMultiblocks.configured(c,recipe)&&canFitOutputs(level,recipe)
                    &&MeMultiblocks.inputs(c,recipe,itemBuses(level,PartRole.ITEM_INPUT),fluidHatches(level,PartRole.FLUID_INPUT),true);
            if(consumed)ChanceMultiblockOutputs.start(c,recipe.id());
            result.setReturnValue(consumed);
        }
    }
    @Inject(method="canFitOutputs",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$capacity(ServerLevel level,MultiblockRecipe recipe,CallbackInfoReturnable<Boolean> result){
        var c=(ApiMachineControllerBlockEntity)(Object)this;MeMultiblocks.prepare(c,recipe);if(MeMultiblocks.missingOrigin(c)){result.setReturnValue(false);return;}
        if(MeLegacyWork.applies(c)){var selected=MeMultiblocks.selection(c,recipe);if(selected!=null){result.setReturnValue(MeLegacyWork.active(c)?MeLegacyWork.room(c):MeLegacyWork.canProcess(selected.device(),selected.device().spec(selected.slot())));return;}}
        if(dev.oriontech.neoforge.distillation.TowerRuntime.owns((ApiMachineControllerBlockEntity)(Object)this)){result.setReturnValue(dev.oriontech.neoforge.distillation.TowerRuntime.blocked((ApiMachineControllerBlockEntity)(Object)this,recipe)==0);return;}
        result.setReturnValue(OutputPlan.apply(MeMultiblocks.itemOutputs(c,recipe,OutputPlan.buses(itemBuses(level,PartRole.ITEM_OUTPUT))),orionstech$outputs(recipe),false)&&FluidOutputPlan.apply(MeMultiblocks.fluidOutputs(c,recipe,FluidOutputPlan.hatches(fluidHatches(level,PartRole.FLUID_OUTPUT))),orionstech$fluids(recipe),false));
    }
    @Inject(method="insertOutputs",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$insert(ServerLevel level,MultiblockRecipe recipe,CallbackInfoReturnable<Boolean> result){
        var c=(ApiMachineControllerBlockEntity)(Object)this;MeMultiblocks.prepare(c,recipe);if(MeMultiblocks.missingOrigin(c)){result.setReturnValue(false);return;}
        if(MeLegacyWork.active(c)){result.setReturnValue(MeLegacyWork.room(c));return;}
        if(dev.oriontech.neoforge.distillation.TowerRuntime.owns((ApiMachineControllerBlockEntity)(Object)this)){boolean inserted=dev.oriontech.neoforge.distillation.TowerRuntime.insert(c,recipe);if(inserted)MeMultiblocks.finished(c);result.setReturnValue(inserted);return;}
        if(!canFitOutputs(level,recipe)){result.setReturnValue(false);return;}
        if(!OutputPlan.apply(MeMultiblocks.itemOutputs(c,recipe,OutputPlan.buses(itemBuses(level,PartRole.ITEM_OUTPUT))),orionstech$outputs(recipe),true)){result.setReturnValue(false);return;}
        FluidOutputPlan.apply(MeMultiblocks.fluidOutputs(c,recipe,FluidOutputPlan.hatches(fluidHatches(level,PartRole.FLUID_OUTPUT))),orionstech$fluids(recipe),true);
        ChanceMultiblockOutputs.finish((ApiMachineControllerBlockEntity)(Object)this,MeMultiblocks.itemOutputs(c,recipe,OutputPlan.buses(itemBuses(level,PartRole.ITEM_OUTPUT))));
        MeMultiblocks.finished(c);result.setReturnValue(true);
    }
}


