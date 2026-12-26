package dev.oriontech.neoforge.me;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import java.util.ArrayList;
import java.util.List;
import dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.machine.ProcessingRecipes;
import dev.oriontech.neoforge.recipe.OreCookingRecipes;

/** Preserve the existing large furnace's parallel calculation; select one isolated pattern input group. */
public final class MeLargeFurnace {
    public static final String BATCH="orionstech:large_furnace_batch";
    public record Plan(RecipeHolder<SmeltingRecipe> smelting, ProcessingRecipe alloy, ItemStack output) {}
    public record Group(List<Container> inputs, List<Container> outputs, MeMultiblocks.Selection selection,
                        MePatternSpec spec, Plan plan) {
        public boolean matches(ItemStack input, ItemStack output) {
            return spec == null || MeLargeFurnace.matches(spec, input, output);
        }
        public void commit(ApiMachineControllerBlockEntity c) {
            if (selection != null) MeMultiblocks.begin(c, selection);
        }
    }

    public static boolean matches(MePatternSpec spec, ItemStack input, ItemStack output) {
        if (spec.inputs().size() != 1 || spec.outputs().size() != 1 || output.isEmpty()) return false;
        var in = spec.inputs().getFirst();
        var out = spec.outputs().getFirst();
        return in.key().matches(input) && out.key().matches(output)
                && out.amount() % output.getCount() == 0 && out.amount() / output.getCount() == in.amount();
    }

    private static Plan resolve(ApiMachineControllerBlockEntity c, MePatternSpec spec) {
        if (!(c.getLevel() instanceof ServerLevel level) || spec.outputs().size() != 1) return null;
        var manager = level.getRecipeManager();
        if (spec.inputs().size() == 1 && !spec.inputs().getFirst().key().isFluid()) {
            var input = spec.inputs().getFirst().key().item();
            if (LargeFurnaceRuntime.permitted(input)) {
                var single = new SingleRecipeInput(input);
                for (var recipe : manager.getRecipesFor(RecipeType.SMELTING, single, level)) {
                    var output = recipe.value().assemble(single, level.registryAccess());
                    if (matches(spec, input, output) && OreCookingRecipes.permitsOutput(input, output, false))
                        return new Plan(recipe, null, output);
                }
            }
        }
        if (!c.hasActiveCraftingModule()) return null;
        long voltage = LargeFurnaceRuntime.maximumVoltage(c);
        for (var recipe : ProcessingRecipes.forMachine(MachineKind.ALLOY_SMELTER, manager, false)) {
            if (recipe.fePerTick() <= voltage && LargeFurnaceRuntime.supportsAlloy(recipe)
                    && ActiveCrafting.matches(spec, recipe))
                return new Plan(null, recipe, recipe.itemsOut().getFirst());
        }
        return null;
    }

    public static final ActiveCrafting.Adapter<Plan> CRAFTING = new ActiveCrafting.Adapter<>(
            MeLargeFurnace::resolve, (device, plan) -> LargeFurnaceRuntime.canFitOutput(device.controller(), device, plan.output()));

    public static boolean canProcess(MeDeviceEntity be, MePatternSpec spec) {
        return CRAFTING.canProcess(be, spec);
    }

    public static List<Group> groups(ApiMachineControllerBlockEntity c, List<Container> ordinaryIn, List<Container> ordinaryOut) {
        var groups = new ArrayList<Group>();
        if (c.hasActiveCraftingModule() || !LargeFurnaceRuntime.alloyMode(c)) {
            var routes = c.hasActiveCraftingModule() ? CRAFTING.routes(c) : ActiveCrafting.deliveries(c, MeLargeFurnace::resolve);
            for (var route : routes) {
                // A proportional smelting pattern may already have been partially smelted.
                if (route.recipe().alloy() != null && !route.hasFullBatch()) continue;
                var selection = route.source();
                var device = selection.device();
                int slot = selection.slot();
                groups.add(new Group(List.of(new MePorts.Items(device, device.data().inputs[slot], false, slot)),
                        device.absorb() ? List.of(new MePorts.Items(device, device.data().main, true)) : ordinaryOut,
                        selection, route.pattern(), route.recipe()));
            }
        }
        groups.add(new Group(ordinaryIn, ordinaryOut, null, null, null));
        return groups;
    }
    public static List<Container> outputs(ApiMachineControllerBlockEntity c,List<Container> ordinary){var selected=MeMultiblocks.activeSelection(c);return selected!=null&&selected.device().absorb()?List.of(new MePorts.Items(selected.device(),selected.device().data().main,true)):ordinary;}
    public static void restore(ApiMachineControllerBlockEntity c){if(!c.isFormed()||c.getPersistentData().contains(BATCH)||!(c.getLevel() instanceof ServerLevel))return;for(var d:MeMultiblocks.devices(c)){var job=d.data().job;if(d.kind()!=MeHatches.Kind.PATTERN||!job.contains("large_furnace")||!job.getString("machine").equals(c.targetDefinitionId().toString()))continue;MeMultiblocks.begin(c,new MeMultiblocks.Selection(d,job.getInt("slot")));job.putUUID("token",c.getPersistentData().getCompound(MeJobState.ORIGIN).getUUID("token"));c.getPersistentData().put(BATCH,job.getCompound("large_furnace").copy());c.setChanged();return;}}
    public static void capture(ApiMachineControllerBlockEntity c){if(!(c.getLevel() instanceof ServerLevel level)||!c.getPersistentData().contains(BATCH))return;var origin=c.getPersistentData().getCompound(MeJobState.ORIGIN);if(!origin.hasUUID("id")||!origin.hasUUID("token"))return;var data=MeDeviceData.get(level,origin.getUUID("id"));if(data.job.hasUUID("token")&&!data.job.getUUID("token").equals(origin.getUUID("token")))return;var job=new net.minecraft.nbt.CompoundTag();job.putUUID("token",origin.getUUID("token"));job.putInt("slot",origin.getInt("slot"));job.putString("machine",c.targetDefinitionId().toString());job.put("large_furnace",c.getPersistentData().getCompound(BATCH).copy());if(!job.equals(data.job)){data.job=job;data.changed();}}
    private MeLargeFurnace(){}
}
