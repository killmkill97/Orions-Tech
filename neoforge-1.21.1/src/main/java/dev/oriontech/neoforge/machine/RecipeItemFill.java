package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.filter.SlotFilters;
import dev.oriontech.neoforge.filter.SlotRule;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Reserves complete item batches before changing either inventory. Each EMI input occupies one slot. */
final class RecipeItemFill {
    private static final class Stock {
        final ItemStack sample;
        int available;

        Stock(ItemStack stack) { sample = stack.copyWithCount(1); }
    }

    private static final class Input {
        final int slot;
        final ProcessingRecipe.ItemInput ingredient;
        final int present;
        final List<Stock> choices = new ArrayList<>();
        ItemStack exemplar = ItemStack.EMPTY;

        Input(int slot, ProcessingRecipe.ItemInput ingredient, int present) {
            this.slot = slot;
            this.ingredient = ingredient;
            this.present = present;
        }

        int needed(int batches) {
            int target = ingredient.consumed() ? ingredient.count() * batches : ingredient.count();
            return Math.max(0, target - present);
        }
    }

    private final List<Input> inputs = new ArrayList<>();
    private final List<Stock> stock = new ArrayList<>();
    private int limit = Integer.MAX_VALUE;
    private int present = Integer.MAX_VALUE;
    private boolean hasConsumables;

    private Stock group(ItemStack stack) {
        for (var entry : stock)
            if (ItemStack.isSameItemSameComponents(entry.sample, stack)) return entry;
        var entry = new Stock(stack);
        stock.add(entry);
        return entry;
    }

    static RecipeItemFill plan(SingleMachineBlockEntity machine, ProcessingRecipe recipe, Inventory inventory) {
        var plan = new RecipeItemFill();
        for (var stack : inventory.items) if (!stack.isEmpty()) plan.group(stack).available += stack.getCount();
        for (int i = 0; i < machine.kind().itemInputs(); i++) {
            var stack = machine.getItem(i);
            if (i >= recipe.itemsIn().size()) {
                if (!stack.isEmpty()) return null;
                continue;
            }
            var input = new Input(i, recipe.itemsIn().get(i), stack.getCount());
            if (!stack.isEmpty()) {
                if (!matches(machine.kind(), recipe, input, stack)) return null;
                input.choices.add(plan.group(stack));
            } else {
                for (var group : plan.stock)
                    if (group.available > 0 && matches(machine.kind(), recipe, input, group.sample))
                        input.choices.add(group);
                input.choices.sort(Comparator.comparingInt((Stock group) -> group.available).reversed());
            }
            input.exemplar = input.choices.isEmpty() ? fallback(machine.kind(), recipe, input) : input.choices.getFirst().sample;
            if (input.exemplar.isEmpty()) return null;
            int capacity = 0;
            for (var choice : input.choices) {
                int max = Math.min(machine.getMaxStackSize(), choice.sample.getMaxStackSize());
                capacity = Math.max(capacity, Math.min(max, choice.available + input.present));
            }
            if (input.ingredient.consumed()) {
                plan.hasConsumables = true;
                plan.present = Math.min(plan.present, input.present / input.ingredient.count());
                plan.limit = Math.min(plan.limit, capacity / input.ingredient.count());
            } else {
                if (input.present < input.ingredient.count()) plan.present = 0;
                if (capacity < input.ingredient.count()) plan.limit = 0;
            }
            plan.inputs.add(input);
        }
        plan.inputs.sort(Comparator.comparingInt(input -> input.choices.size()));
        return plan;
    }

    private static boolean matches(MachineKind kind, ProcessingRecipe recipe, Input input, ItemStack stack) {
        return recipe.matchesItem(input.ingredient, stack) && ProcessingRecipes.matchesMoldSlot(kind, input.slot, stack);
    }

    private static ItemStack fallback(MachineKind kind, ProcessingRecipe recipe, Input input) {
        for (var item : input.ingredient.options()) {
            var stack = new ItemStack(item);
            if (matches(kind, recipe, input, stack)) return stack;
        }
        for (var tag : input.ingredient.tags()) {
            for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
                var stack = new ItemStack(holder);
                if (matches(kind, recipe, input, stack)) return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    // Overlapping tags may need different alternatives. A stack reserved here cannot satisfy another slot.
    private boolean assign(int index, int batches) {
        if (index == inputs.size()) return true;
        var input = inputs.get(index);
        int needed = input.needed(batches);
        for (var choice : input.choices) {
            if (needed > choice.available || needed + input.present > choice.sample.getMaxStackSize()) continue;
            choice.available -= needed;
            boolean fits = assign(index + 1, batches);
            choice.available += needed;
            if (fits) {
                input.exemplar = choice.sample;
                return true;
            }
        }
        return false;
    }

    /** Returns the resulting batch count, or an unbounded count for fluid-only consumption. */
    int apply(SingleMachineBlockEntity machine, Inventory inventory, boolean maximum) {
        int low = 0;
        int high = !hasConsumables ? Math.min(1, limit) : maximum ? limit : Math.min(limit, present + 1);
        while (low < high) {
            int mid = (low + high + 1) / 2;
            if (assign(0, mid)) low = mid;
            else high = mid - 1;
        }
        for (int slot = inputs.size(); slot < machine.kind().itemInputs(); slot++)
            SlotFilters.set(machine, slot, new SlotRule(1, ItemStack.EMPTY, true, false, ""));
        for (var input : inputs) {
            SlotFilters.set(machine, input.slot, new SlotRule(2, new ItemStack(input.exemplar.getItem()), true, false, ""));
            if (low == 0) continue;
            int needed = input.needed(low);
            if (needed == 0) continue;
            machine.setItem(input.slot, input.exemplar.copyWithCount(input.present + needed));
            for (int i = 0; i < inventory.items.size() && needed > 0; i++) {
                var stack = inventory.items.get(i);
                if (!ItemStack.isSameItemSameComponents(stack, input.exemplar)) continue;
                needed -= inventory.removeItem(i, Math.min(needed, stack.getCount())).getCount();
            }
        }
        return low > 0 && !hasConsumables ? Integer.MAX_VALUE : low;
    }
}
