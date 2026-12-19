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
        public Resource(boolean fluid, ResourceLocation id) { this(fluid, id, false); }
        TagKey<Item> itemTag() { return TagKey.create(Registries.ITEM, id); }
        TagKey<Fluid> fluidTag() { return TagKey.create(Registries.FLUID, id); }

        public boolean valid() {
            if (tag) return fluid ? BuiltInRegistries.FLUID.getTag(fluidTag()).isPresent()
                    : BuiltInRegistries.ITEM.getTag(itemTag()).isPresent();
            return fluid ? BuiltInRegistries.FLUID.get(id) != Fluids.EMPTY : BuiltInRegistries.ITEM.get(id) != Items.AIR;
        }
        boolean matches(ItemStack stack) {
            return !fluid && !stack.isEmpty() && (tag ? stack.is(itemTag()) : stack.is(BuiltInRegistries.ITEM.get(id)));
        }
        boolean matches(FluidStack stack) {
            return fluid && !stack.isEmpty() && (tag ? stack.is(fluidTag()) : stack.is(BuiltInRegistries.FLUID.get(id)));
        }
    }

    public record Rule(Resource resource, int amount) {
        CompoundTag save() {
            var entry = new CompoundTag();
            entry.putString("Id", resource.id.toString());
            entry.putBoolean("Fluid", resource.fluid);
            if (resource.tag) entry.putBoolean("Tag", true);
            entry.putInt("Amount", amount);
            return entry;
        }
        static Rule read(CompoundTag entry) {
            var id = ResourceLocation.tryParse(entry.getString("Id"));
            if (id == null || entry.getInt("Amount") < 1) return null;
            var key = new Resource(entry.getBoolean("Fluid"), id, entry.getBoolean("Tag"));
            return new Rule(key, entry.getInt("Amount"));
        }
    }
    public final Rule[] slots = new Rule[SIZE];
    public boolean requireAll = true;
    public boolean exact;

    public CompoundTag save() {
        var tag = new CompoundTag();
        tag.putBoolean("Any", !requireAll);
        tag.putBoolean("Exact", exact);
        for (int i = 0; i < slots.length; i++)
            if (slots[i] != null) tag.put(Integer.toString(i), slots[i].save());
        return tag;
    }

    public void load(CompoundTag tag) {
        requireAll = !tag.getBoolean("Any");
        exact = tag.getBoolean("Exact");
        // Tags may not be bound yet. Keep missing conditions so AND never silently weakens.
        for (int i = 0; i < slots.length; i++)
            slots[i] = Rule.read(tag.getCompound(Integer.toString(i)));
    }
}
