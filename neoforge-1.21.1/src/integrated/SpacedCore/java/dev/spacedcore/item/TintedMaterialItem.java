package dev.spacedcore.item;

import dev.spacedcore.material.MaterialForm;
import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.material.TintedMaterialCarrier;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** One shared texture layer, tinted per registered base-metal material. */
public final class TintedMaterialItem extends Item implements TintedMaterialCarrier {
    private final NFMaterial material;
    private final MaterialForm form;

    public TintedMaterialItem(Properties properties, NFMaterial material, MaterialForm form) {
        super(properties);
        this.material = material;
        this.form = form;
    }

    @Override
    public NFMaterial material() {
        return this.material;
    }

    public MaterialForm form() {
        return this.form;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(this.form.translationKey(), Component.translatable(this.material.translationKey()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flags) {
        tooltip.add(Component.literal(this.material.symbol()).withStyle(ChatFormatting.YELLOW));
    }
}
