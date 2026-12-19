package dev.oriontech.neoforge.machine;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.registry.ModCircuits;
import dev.oriontech.neoforge.substation.block.SubstationControllerBlock;
import dev.spacedcore.block.ObservatoryBlock;
import dev.spacedcore.block.RoomControllerBlock;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.*;
import java.util.stream.Stream;

/** A reverse operation consumes one complete production batch, so fractional parts are never rounded. */
@EventBusSubscriber(modid="orionstech")
public final class DisassemblyRecipes {
    public static final int POWER = 2048, TICKS = 200;
    private static final Set<String> PARTS = Set.of("motor","piston","robot_arm","conveyor","emitter");
    private static final Map<RecipeManager,List<ProcessingRecipe>> CACHE = new WeakHashMap<>();

    @SubscribeEvent
    public static synchronized void tagsChanged(TagsUpdatedEvent event) { CACHE.clear(); }

    public static synchronized List<ProcessingRecipe> recipes(RecipeManager manager, boolean client) {
        return manager == null ? List.of() : CACHE.computeIfAbsent(manager, key -> build(key, client));
    }

    static boolean eligible(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        if (!id.getNamespace().equals("orionstech")) return false;
        if (item instanceof BlockItem block) {
            return block.getBlock() instanceof SingleMachineBlock || block.getBlock() instanceof MachineControllerBlock
                    || block.getBlock() instanceof SubstationControllerBlock || block.getBlock() instanceof RoomControllerBlock
                    || block.getBlock() instanceof ObservatoryBlock;
        }
        int split = id.getPath().indexOf('_');
        if (split < 0 || !PARTS.contains(id.getPath().substring(split + 1))) return false;
        String prefix = id.getPath().substring(0, split);
        for (var tier : PowerTier.values()) if (tier.label().equalsIgnoreCase(prefix)) return true;
        return false;
    }

    private static List<ProcessingRecipe> build(RecipeManager manager, boolean client) {
        Map<Item,Batch> best = new HashMap<>();
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            var recipe = holder.value();
            if (recipe.getClass() != ShapedRecipe.class && recipe.getClass() != ShapelessRecipe.class) continue;
            var result = recipe.getResultItem(RegistryAccess.EMPTY);
            if (!eligible(result.getItem())) continue;
            var batch = new Batch(result, holder.id().toString());
            if (batch.fromCrafting(recipe)) batch.offer(best);
        }
        for (var recipe : ProcessingRecipes.forMachine(MachineKind.ASSEMBLER, manager, client)) {
            if (recipe.itemsOut().size() != 1 || !recipe.fluidsOut().isEmpty()
                    || !recipe.chanceOutputs().isEmpty() || !recipe.chanceFluids().isEmpty()) continue;
            var result = recipe.itemsOut().getFirst();
            if (!eligible(result.getItem())) continue;
            var batch = new Batch(result, recipe.id());
            if (batch.fromMachine(recipe)) batch.offer(best);
        }
        var recipes = new ArrayList<ProcessingRecipe>();
        for (var holder : manager.getAllRecipesFor(dev.oriontech.neoforge.registry.ModGenerators.MACHINE_TYPE.get())) {
            var id = holder.id();
            var explicit = holder.value().convert("data/" + id.getNamespace() + "/" + id.getPath(), MachineKind.DISASSEMBLER);
            if (explicit != null) {
                recipes.add(explicit);
                best.remove(explicit.itemsIn().getFirst().options().getFirst());
            }
        }
        best.values().stream().map(Batch::reverse).forEach(recipes::add);
        recipes.sort(Comparator.comparing(ProcessingRecipe::id));
        return List.copyOf(recipes);
    }

    private static Item representative(Stream<Item> choices) {
        var items = choices.distinct().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).toList();
        if (items.size() > 1) {
            // CIRCUITS is ordered from the earliest generation to the latest.
            for (var circuit : ModCircuits.CIRCUITS) if (items.contains(circuit.item().get())) return circuit.item().get();
        }
        return items.isEmpty() ? Items.AIR : items.getFirst();
    }

    private static final class Batch {
        private final ItemStack product;
        private final String source;
        private final Map<Item,Integer> items = new LinkedHashMap<>();
        private final Map<Fluid,Long> fluids = new LinkedHashMap<>();

        Batch(ItemStack product, String source) { this.product = product; this.source = source; }

        boolean fromCrafting(CraftingRecipe recipe) {
            for (var ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) continue;
                if (!ingredient.isSimple()) return false;
                var item = representative(Arrays.stream(ingredient.getItems()).map(ItemStack::getItem));
                if (item == Items.AIR) return false;
                var stack = new ItemStack(item);
                if (stack.hasCraftingRemainingItem()) {
                    if (stack.getCraftingRemainingItem().is(Items.BUCKET)) {
                        var fluid = FluidUtil.getFluidContained(stack);
                        if (fluid.isEmpty()) return false;
                        fluids.merge(fluid.get().getFluid(), (long)fluid.get().getAmount(), Long::sum);
                    }
                    continue;
                }
                items.merge(item, 1, Integer::sum);
            }
            return true;
        }

        boolean fromMachine(ProcessingRecipe recipe) {
            for (var input : recipe.itemsIn()) {
                if (!input.consumed()) continue;
                var tagged = input.tags().stream().flatMap(tag -> BuiltInRegistries.ITEM.getTag(tag).stream())
                        .flatMap(set -> set.stream()).map(holder -> holder.value());
                var item = representative(Stream.concat(input.options().stream(), tagged));
                if (item == Items.AIR) return false;
                items.merge(item, input.count(), Integer::sum);
            }
            for (var input : recipe.fluidIngredients()) {
                if (!input.consumed()) continue;
                var fluid = input.display();
                if (fluid.isEmpty()) return false;
                fluids.merge(fluid.getFluid(), (long)input.amount(), Long::sum);
            }
            return true;
        }

        void offer(Map<Item,Batch> best) {
            if (product.getCount() > product.getMaxStackSize() || items.isEmpty() && fluids.isEmpty()) return;
            long slots = 0;
            for (var entry : items.entrySet()) slots += Math.ceilDiv((long)entry.getValue(), new ItemStack(entry.getKey()).getMaxStackSize());
            if (slots > MachineKind.DISASSEMBLER.itemOutputs() || fluids.size() > MachineKind.DISASSEMBLER.fluidOutputs()) return;
            if (fluids.values().stream().anyMatch(amount -> amount > MachineFluidStorage.CAPACITY)) return;
            best.merge(product.getItem(), this, (a,b) -> a.compareCost(b) <= 0 ? a : b);
        }

        // Choose the fewest consumed items per produced unit, then the least fluid per unit.
        int compareCost(Batch other) {
            int n = product.getCount(), m = other.product.getCount();
            long cost = items.values().stream().mapToLong(Integer::longValue).sum();
            long otherCost = other.items.values().stream().mapToLong(Integer::longValue).sum();
            int cmp = Long.compare(cost * m, otherCost * n);
            if (cmp != 0) return cmp;
            long mb = fluids.values().stream().mapToLong(Long::longValue).sum();
            long otherMb = other.fluids.values().stream().mapToLong(Long::longValue).sum();
            cmp = Long.compare(mb * m, otherMb * n);
            return cmp == 0 ? source.compareTo(other.source) : cmp;
        }

        ProcessingRecipe reverse() {
            var output = items.entrySet().stream().map(e -> new ItemStack(e.getKey(), e.getValue())).toList();
            var liquid = fluids.entrySet().stream().map(e -> new FluidStack(e.getKey(), Math.toIntExact(e.getValue()))).toList();
            return new ProcessingRecipe(BuiltInRegistries.ITEM.getKey(product.getItem()).getPath(),
                    List.of(ProcessingRecipe.ItemInput.exact(product.getItem(), product.getCount())), List.of(),
                    output, liquid, POWER, TICKS);
        }
    }
    private DisassemblyRecipes() {}
}
