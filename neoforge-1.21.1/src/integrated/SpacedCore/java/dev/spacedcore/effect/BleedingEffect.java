package dev.spacedcore.effect;

import dev.spacedcore.SpacedCore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Movement-triggered bleeding used by Nano Slasher™.
 *
 * <p>The effect itself supplies the 0.5x movement speed modifier. Damage is
 * evaluated once per entity tick from horizontal displacement only, so simply
 * standing still never causes damage.</p>
 */
public final class BleedingEffect extends MobEffect {
    private static final int DURATION_TICKS = 100;
    private static final double MOVEMENT_EPSILON = 1.0E-4D;

    public BleedingEffect() {
        super(MobEffectCategory.HARMFUL, 0x8A1010);
        addAttributeModifier(
                Attributes.MOVEMENT_SPEED,
                ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "bleeding_speed"),
                -0.5D,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
        );
    }

    public static int durationTicks() {
        return DURATION_TICKS;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity livingEntity, int amplifier) {
        // Effect ticking also occurs on the client for visual prediction. Only
        // the logical server is allowed to create damage.
        if (!livingEntity.level().isClientSide && livingEntity.isAlive()) {
            // ServerLevel resets xo/zo immediately before firing the entity
            // tick event, so use the entity's current per-tick movement
            // vector instead of comparing against those fields.
            double dx = livingEntity.getDeltaMovement().x;
            double dz = livingEntity.getDeltaMovement().z;
            double horizontalDelta = Math.sqrt(dx * dx + dz * dz);
            if (horizontalDelta > MOVEMENT_EPSILON) {
                float damage = (float) (2.0D
                        * (1.0D + amplifier)
                        * (1.0D + 2.0D * horizontalDelta));
                livingEntity.hurt(livingEntity.damageSources().magic(), damage);
            }
        }
        return true;
    }
}
