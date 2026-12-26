package dev.oriontech.neoforge.drone;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class DispatchRules {
    public static final int SIZE = 36;
    public record Resource(boolean fluid, ResourceLocation id, boolean tag) {
        public static final Resource ENERGY = new Resource(false, ResourceLocation.parse("orionstech:drone_energy"));
        public boolean energy() { return equals(ENERGY); }
        public Resource(boolean fluid, ResourceLocation id) { this(fluid, id, false); }
        TagKey<Item> itemTag() { return TagKey.create(Registries.ITEM, id); }
        TagKey<Fluid> fluidTag() { return TagKey.create(Registries.FLUID, id); }

        public boolean valid() {
            if (energy()) return true;
            if (tag) return fluid ? BuiltInRegistries.FLUID.getTag(fluidTag()).isPresent()
                    : BuiltInRegistries.ITEM.getTag(itemTag()).isPresent();
            return fluid ? BuiltInRegistries.FLUID.get(id) != Fluids.EMPTY : BuiltInRegistries.ITEM.get(id) != Items.AIR;
        }
        public boolean matches(ItemStack stack) {
            return !fluid && !energy() && !stack.isEmpty() && (tag ? stack.is(itemTag()) : stack.is(BuiltInRegistries.ITEM.get(id)));
        }
        public boolean matches(FluidStack stack) {
            return fluid && !stack.isEmpty() && (tag ? stack.is(fluidTag()) : stack.is(BuiltInRegistries.FLUID.get(id)));
        }
    }

    public enum Remainder { WAIT, RETRY, RETURN }

    public record Rule(Resource resource, long amount, Remainder remainder) {
        public Rule(Resource resource, long amount) { this(resource, amount, Remainder.WAIT); }
        public Rule withAmount(long value) { return new Rule(resource, value, remainder); }
        CompoundTag save() {
            var entry = new CompoundTag();
            entry.putString("Id", resource.id.toString());
            entry.putBoolean("Fluid", resource.fluid);
            if (resource.tag) entry.putBoolean("Tag", true);
            entry.putLong("Amount", amount);
            entry.putString("Remainder", remainder.name());
            return entry;
        }
        static Rule read(CompoundTag entry) {
            var id = ResourceLocation.tryParse(entry.getString("Id"));
            long amount = entry.getLong("Amount");
            if (id == null || amount < 1) return null;
            var key = new Resource(entry.getBoolean("Fluid"), id, entry.getBoolean("Tag"));
            if (!key.energy() && amount > Integer.MAX_VALUE) return null;
            var mode = switch (entry.getString("Remainder")) {
                case "RETRY" -> Remainder.RETRY;
                case "RETURN" -> Remainder.RETURN;
                default -> Remainder.WAIT;
            };
            return new Rule(key, amount, mode);
        }
    }
    public final Rule[] slots = new Rule[SIZE];
    public boolean requireAll = true;
    public boolean exact;
    public boolean onboard;

    public Remainder remainder(ItemStack item, FluidStack fluid) {
        return remainder(item, fluid, Remainder.WAIT);
    }

    // A specific rule overrides a matching tag. The caller decides how to handle unlisted cargo.
    public Remainder remainder(ItemStack item, FluidStack fluid, Remainder fallback) {
        Remainder tagMode = null;
        for (var rule : slots) {
            if (rule == null) continue;
            var key = rule.resource;
            if (!(item != null ? key.matches(item) : fluid != null ? key.matches(fluid) : key.energy())) continue;
            if (!key.tag()) return rule.remainder;
            if (tagMode == null) tagMode = rule.remainder;
        }
        return tagMode == null ? fallback : tagMode;
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putBoolean("Any", !requireAll);
        tag.putBoolean("Exact", exact);
        tag.putBoolean("Onboard", onboard);
        for (int i = 0; i < slots.length; i++)
            if (slots[i] != null) tag.put(Integer.toString(i), slots[i].save());
        return tag;
    }

    public void load(CompoundTag tag) {
        requireAll = !tag.getBoolean("Any");
        exact = tag.getBoolean("Exact");
        onboard = tag.getBoolean("Onboard");
        // Tags may not be bound yet. Keep missing conditions so AND never silently weakens.
        for (int i = 0; i < slots.length; i++)
            slots[i] = Rule.read(tag.getCompound(Integer.toString(i)));
    }
}
