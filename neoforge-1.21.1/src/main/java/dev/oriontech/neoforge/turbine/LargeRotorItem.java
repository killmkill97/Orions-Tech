package dev.oriontech.neoforge.turbine;

import dev.oriontech.neoforge.material.MetalTints;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public final class LargeRotorItem extends Item {
    /** The holder uses the same material names as the items. EMPTY is never registered as an item. */
    public enum Material implements StringRepresentable {
        EMPTY(0xFFFFFFFF, 0, 0, 0),
        STEEL(MetalTints.STEEL, 100, 120, 120),
        TITANIUM(MetalTints.TITANIUM, 140, 100, 180),
        ALUMINUM(MetalTints.ALUMINUM, 90, 150, 60),
        STAINLESS_STEEL(MetalTints.STAINLESS_STEEL, 120, 110, 150),
        MOLYBDENUM(MetalTints.MOLYBDENUM, 110, 120, 90),
        CHROMOLY_STEEL(MetalTints.CHROMOLY_STEEL, 150, 90, 120);

        private final String id = name().toLowerCase(Locale.ROOT);
        public final int tint, generationPercent, energyPercent, lifetimeSeconds;

        Material(int tint, int generationPercent, int energyPercent, int minutes) {
            this.tint = tint;
            this.generationPercent = generationPercent;
            this.energyPercent = energyPercent;
            this.lifetimeSeconds = minutes * 60;
        }

        @Override public String getSerializedName() { return id; }
    }

    private final Material material;

    public LargeRotorItem(Material material) {
        super(new Properties().durability(material.lifetimeSeconds).setNoRepair());
        this.material = material;
    }

    public static Material material(ItemStack stack) {
        return stack.getItem() instanceof LargeRotorItem rotor ? rotor.material : Material.EMPTY;
    }

    public static int remainingSeconds(ItemStack stack) {
        return stack.getItem() instanceof LargeRotorItem ? Math.max(0, stack.getMaxDamage() - stack.getDamageValue()) : 0;
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }

    public static Component remainingTimeText(ItemStack stack) {
        int seconds = remainingSeconds(stack);
        return Component.translatable("tooltip.orionstech.large_rotor.time", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        String prefix = "tooltip.orionstech.large_rotor.";
        var name = Component.translatable(prefix + "material." + material.getSerializedName());
        lines.add(Component.translatable(prefix + "material", name).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(prefix + "generation", material.generationPercent).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(prefix + "energy", material.energyPercent).withStyle(ChatFormatting.GRAY));
        lines.add(remainingTimeText(stack).copy().withStyle(ChatFormatting.GRAY));
    }
}
