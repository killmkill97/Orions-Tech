package dev.spacedcore.rocket;

import dev.spacedcore.space.AsteroidConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The mission has exclusive access to the bays. Slots can only fill, so index
 * them once in rocket order and retire each slot when it reaches its limit.
 */
final class AsteroidCargo {
    private record Slot(List<ItemStack> bay, int index) {
        ItemStack get() { return bay.get(index); }
        void set(ItemStack value) { bay.set(index, value); }
    }

    private static final class Material {
        final ItemStack sample;
        final int limit;
        final ArrayDeque<Slot> partial = new ArrayDeque<>();

        Material(Item item) {
            sample = new ItemStack(item);
            limit = Math.min(64, sample.getMaxStackSize());
        }
    }

    private record Roll(Material material, double chance, int count) { }
    private final List<Roll> rolls = new ArrayList<>();
    private final ArrayDeque<Slot> empty = new ArrayDeque<>();
    private int openStacks;

    AsteroidCargo(Collection<? extends List<ItemStack>> bays, AsteroidConfig.Type type) {
        Map<Item, Material> materials = new HashMap<>();
        for (var drop : type.drops()) {
            if (drop.chance() == 0) continue;
            var material = materials.computeIfAbsent(drop.material(), Material::new);
            rolls.add(new Roll(material, drop.chance(), drop.count()));
        }
        for (var bay : bays) {
            for (int i = 0; i < bay.size(); i++) {
                ItemStack stack = bay.get(i);
                if (stack.isEmpty()) {
                    empty.addLast(new Slot(bay, i));
                    continue;
                }
                Material material = materials.get(stack.getItem());
                if (material != null && stack.getCount() < material.limit
                        && ItemStack.isSameItemSameComponents(stack, material.sample)) {
                    material.partial.addLast(new Slot(bay, i));
                    openStacks++;
                }
            }
        }
    }

    boolean full() { return empty.isEmpty() && openStacks == 0; }

    boolean mine(RandomSource random) {
        boolean changed = false;
        for (Roll roll : rolls) {
            if (random.nextDouble() * 100 < roll.chance) changed |= insert(roll.material, roll.count);
        }
        return changed;
    }

    private boolean insert(Material material, int amount) {
        int left = amount;
        while (left > 0) {
            if (material.partial.isEmpty()) {
                Slot slot = empty.pollFirst();
                if (slot == null) break;
                material.partial.addLast(slot);
                openStacks++;
            }
            Slot slot = material.partial.getFirst();
            int stored = slot.get().getCount();
            int added = Math.min(material.limit - stored, left);
            slot.set(material.sample.copyWithCount(stored + added));
            left -= added;
            if (stored + added == material.limit) {
                material.partial.removeFirst();
                openStacks--;
            }
        }
        return left < amount;
    }
}
