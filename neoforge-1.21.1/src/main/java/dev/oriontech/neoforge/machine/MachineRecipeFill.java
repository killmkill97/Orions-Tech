package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.boiler.BoilerBlock;
import dev.oriontech.neoforge.boiler.BoilerMenu;
import dev.oriontech.neoforge.filter.FilterPackets;
import dev.oriontech.neoforge.filter.FluidFilters;
import dev.oriontech.neoforge.filter.FluidSlotRule;
import dev.oriontech.neoforge.generator.GeneratorBlock;
import dev.oriontech.neoforge.generator.GeneratorMenu;
import dev.oriontech.neoforge.generator.GeneratorRecipe;
import dev.oriontech.neoforge.menu.FluidClearTarget;
import dev.oriontech.neoforge.menu.SingleMachineMenu;
import dev.oriontech.neoforge.tank.FluidTankItemTransfer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.List;

/** Server-side recipe lookup, filter replacement and transfer for the currently open machine. */
public final class MachineRecipeFill {
    private MachineRecipeFill() {}

    public static void apply(ServerPlayer player, AbstractContainerMenu menu, String id, boolean maximum) {
        if (!(menu instanceof FluidClearTarget.Menu tanks)) return;
        var inventory = player.getInventory();
        BlockEntity owner;
        RecipeItemFill items = null;
        List<ProcessingRecipe.FluidInput> fluids;
        int slots;
        if (menu instanceof SingleMachineMenu single) {
            var machine = single.machine();
            if (machine == null) return;
            var recipe = machine.recipeForFill(id);
            if (recipe == null) return;
            owner = machine;
            items = RecipeItemFill.plan(machine, recipe, inventory);
            if (items == null) {
                conflict(player);
                return;
            }
            fluids = recipe.fluidIngredients();
            slots = machine.kind().fluidInputs();
        } else if (menu instanceof GeneratorMenu || menu instanceof BoilerMenu) {
            var target = tanks.fluidClearTarget(0);
            if (target == null || !(target.owner() instanceof BlockEntity be)) return;
            owner = be;
            FluidStack input;
            if (be.getBlockState().getBlock() instanceof GeneratorBlock block) {
                var key = ResourceLocation.tryParse(id);
                if (key == null) return;
                var holder = player.serverLevel().getRecipeManager().byKey(key).orElse(null);
                if (holder == null || !(holder.value() instanceof GeneratorRecipe recipe)
                        || !recipe.generator().equals(block.kind()) || recipe.outputLimit(block.tier()) < recipe.energy()) return;
                input = new FluidStack(recipe.fluid(), recipe.fluidAmount());
            } else if (be.getBlockState().getBlock() instanceof BoilerBlock block
                    && BuiltInRegistries.BLOCK.getKey(block).getPath().equals(id)) {
                input = new FluidStack(Fluids.WATER, block.productionRate());
            } else return;
            fluids = List.of(new ProcessingRecipe.FluidInput(input, null, input.getAmount(), true));
            slots = 1;
        } else return;

        // Validate every occupied input before changing any filter, including the unused slots.
        var exemplars = new FluidStack[fluids.size()];
        for (int i = 0; i < slots; i++) {
            var current = tanks.fluidClearTarget(i).fluid().get();
            if (i >= fluids.size()) {
                if (!current.isEmpty()) {
                    conflict(player);
                    return;
                }
                continue;
            }
            var input = fluids.get(i);
            if (!current.isEmpty() && !input.matches(current)) {
                conflict(player);
                return;
            }
            exemplars[i] = current.isEmpty() ? exemplar(input, inventory) : current;
            if (exemplars[i].isEmpty() || input.amount() <= 0) return;
        }

        int batches = items == null ? Integer.MAX_VALUE : items.apply((SingleMachineBlockEntity) owner, inventory, maximum);
        for (int i = 0; i < slots; i++) {
            if (i >= fluids.size()) {
                FluidFilters.set(owner, i, new FluidSlotRule(1, FluidStack.EMPTY, true, false, ""));
                continue;
            }
            FluidFilters.set(owner, i, new FluidSlotRule(2, exemplars[i], true, false, ""));
            if (batches > 0) supply(inventory, tanks.fluidClearTarget(i).handler(), exemplars[i],
                    fluids.get(i), batches, maximum);
        }
        inventory.setChanged();
        menu.broadcastChanges();
        FilterPackets.sync(player, menu);
        if (batches == 0) player.displayClientMessage(Component.translatable("gui.orionstech.recipe_fill.filters_only"), true);
    }

    private static void conflict(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("gui.orionstech.recipe_fill.conflict"), true);
    }

    private static FluidStack exemplar(ProcessingRecipe.FluidInput input, Inventory inventory) {
        if (input.tag() != null) {
            for (var stack : inventory.items) {
                var stored = FluidTankItemTransfer.contents(stack);
                if (!stored.isEmpty() && input.matches(stored)) return stored;
            }
        }
        return input.display();
    }

    private static void supply(Inventory inventory, IFluidHandler tank, FluidStack fluid,
                               ProcessingRecipe.FluidInput input, int batches, boolean maximum) {
        int stored = tank.getFluidInTank(0).getAmount();
        int capacity = tank.getTankCapacity(0);
        if (!input.consumed()) batches = 1;
        else if (batches == Integer.MAX_VALUE)
            batches = maximum ? capacity / input.amount() : stored / input.amount() + 1;
        int target = (int) Math.min(capacity, (long) batches * input.amount());
        if (target > stored) FluidTankItemTransfer.supply(inventory, tank, fluid, target - stored);
    }
}
