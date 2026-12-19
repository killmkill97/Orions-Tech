package dev.spacedcore.item;

import dev.spacedcore.registry.NFContent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.SwordItem;

/** Nano Slasher™ applies a single, refreshed five-second bleeding effect. */
public final class NanoSlasherItem extends SwordItem {
    public NanoSlasherItem(Item.Properties properties) {
        super(Tiers.NETHERITE, properties.attributes(TitaniumAlloySwordItem.createAttributes(16.0F, -2.4F)));
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!target.level().isClientSide) {
            target.addEffect(new MobEffectInstance(
                    NFContent.BLEEDING,
                    dev.spacedcore.effect.BleedingEffect.durationTicks(),
                    0,
                    false,
                    true,
                    true
            ));
        }
        return super.hurtEnemy(stack, target, attacker);
    }
}
