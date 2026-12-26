package dev.oriontech.neoforge.me;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.me.module.ModuleRecipePlan;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import net.minecraft.resources.ResourceLocation;

/** A controller supplies the recipe lookup and keeps its own power, parallel and execution rules. */
public final class ActiveCrafting {
    public record Route<R>(MeMultiblocks.Selection source, MePatternSpec pattern, R recipe) {
        public boolean hasFullBatch() {
            return source.device().data().inputs[source.slot()].consume(pattern.inputs(), false);
        }
    }

    private static final Map<ResourceLocation, Adapter<?>> ADAPTERS = new HashMap<>();

    /** Register during machine setup. The resolver must return a current, executable recipe or null. */
    public static <R> void register(ResourceLocation machine, Adapter<R> adapter) {
        if (ADAPTERS.putIfAbsent(machine, adapter) != null)
            throw new IllegalStateException("Duplicate active crafting adapter for " + machine);
    }

    static Adapter<?> adapter(ApiMachineControllerBlockEntity controller) {
        return controller.hasActiveCraftingModule() ? ADAPTERS.get(controller.targetDefinitionId()) : null;
    }

    /** Admission and execution share the same resolver, including after a datapack reload. */
    public record Adapter<R>(BiFunction<ApiMachineControllerBlockEntity, MePatternSpec, R> resolve,
                             BiPredicate<MeDeviceEntity, R> accepts) {
        boolean canProcess(MeDeviceEntity device, MePatternSpec spec) {
            var controller = device.controller();
            if (controller == null) return false;
            var recipe = resolve.apply(controller, spec);
            return recipe != null && accepts.test(device, recipe);
        }

        public List<Route<R>> routes(ApiMachineControllerBlockEntity controller) {
            return adapter(controller) == this ? deliveries(controller, resolve) : List.of();
        }
    }

    /** Resolve only delivered requests. Never pool ingredients across slots or with regular inputs. */
    static <R> List<Route<R>> deliveries(ApiMachineControllerBlockEntity controller,
                                         BiFunction<ApiMachineControllerBlockEntity, MePatternSpec, R> resolve) {
        if (MeMultiblocks.activeSelection(controller) != null) return List.of();
        List<Route<R>> result = null;
        for (var device : MeMultiblocks.devices(controller)) {
            if (device.kind() != MeHatches.Kind.PATTERN || device.controller() != controller) continue;
            var data = device.data();
            if (data.hasExtraOutputs() || !data.job.isEmpty()) continue;
            for (int slot = 0; slot < data.inputs.length; slot++) {
                if (data.returning[slot] || data.hasCancelPending(slot) || data.inputs[slot].isEmpty()) continue;
                var spec = device.spec(slot);
                if (spec == null || spec.inputs().isEmpty() || spec.outputs().isEmpty()) continue;
                var recipe = resolve.apply(controller, spec);
                if (recipe == null) continue;
                if (result == null) result = new ArrayList<>();
                result.add(new Route<>(new MeMultiblocks.Selection(device, slot), spec, recipe));
            }
        }
        return result == null ? List.of() : result;
    }

    /** Guaranteed products must match exactly. A returned mold may also appear in the pattern. */
    public static boolean matches(MePatternSpec spec, ProcessingRecipe recipe) {
        if (recipe == null || spec.inputs().isEmpty() || spec.outputs().isEmpty()) return false;
        var spent = MeMultiblocks.patternConsumption(spec, recipe);
        if (spent == null) return false;
        var products = ModuleRecipePlan.amounts(ModuleRecipePlan.guaranteed(recipe));
        if (products.isEmpty()) return false;
        var wanted = ModuleRecipePlan.amounts(spec.outputs());
        if (products.equals(wanted)) return true;
        for (int i = 0; i < spent.length; i++) {
            var input = spec.inputs().get(i);
            if (input.amount() > spent[i]) products.merge(input.key(), input.amount() - spent[i], Long::sum);
        }
        return products.equals(wanted);
    }

    private ActiveCrafting() {}
}
