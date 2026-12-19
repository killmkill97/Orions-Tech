package dev.spacedcore.space;

import dev.spacedcore.item.SpaceSuitItem;
import dev.spacedcore.registry.NFContent;
import java.util.EnumSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;

/** Shared life-support state and oxygen consumption for a player's spacesuit. */
public final class SpaceSuitSystem {
    private static final String ACTIVE_KEY = "NeoFactorySpaceSuitActive";
    private static final String SATURATION_KEY = "NeoFactorySpaceSuitSaturation";
    private static final String TICKS_KEY = "NeoFactorySpaceSuitTicksUntilDrain";
    private static final int MAX_SATURATION = OxygenSystem.MAX_SATURATION;
    private static final ResourceLocation LUNAR_BOOTS_SPEED_ID = ResourceLocation.fromNamespaceAndPath(
            "orionstech", "lunar_space_suit_boots_speed");
    private static final AttributeModifier LUNAR_BOOTS_SPEED = new AttributeModifier(
            LUNAR_BOOTS_SPEED_ID, 0.5D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final ResourceLocation LUNAR_CHEST_ATTACK_SPEED_ID = ResourceLocation.fromNamespaceAndPath(
            "orionstech", "lunar_space_suit_chest_attack_speed");
    private static final AttributeModifier LUNAR_CHEST_ATTACK_SPEED = new AttributeModifier(
            LUNAR_CHEST_ATTACK_SPEED_ID, 0.2D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final EnumSet<EquipmentSlot> SUIT_SLOTS = EnumSet.of(
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    );

    private SpaceSuitSystem() {
    }

    /** Advances the one-second life-support cadence for a fully equipped suit. */
    public static void tick(Player player) {
        updateLunarSuitAttributes(player);
        CompoundTag data = player.getPersistentData();
        if (!hasFullSuit(player)) {
            data.putBoolean(ACTIVE_KEY, false);
            data.putInt(SATURATION_KEY, 0);
            data.putInt(TICKS_KEY, 0);
            return;
        }

        if (!data.getBoolean(ACTIVE_KEY)) {
            data.putBoolean(ACTIVE_KEY, true);
            data.putInt(SATURATION_KEY, MAX_SATURATION);
            data.putInt(TICKS_KEY, OxygenSystem.TICKS_PER_SATURATION_USE - 1);
        }

        // The suit is not consumed while the player is in a naturally
        // breathable dimension (for example, the Overworld).  Keep its
        // reserve topped off so entering vacuum starts from a full charge.
        if (!SpaceBaseEnvironment.isVacuum(player.level())) {
            data.putInt(SATURATION_KEY, MAX_SATURATION);
            data.putInt(TICKS_KEY, OxygenSystem.TICKS_PER_SATURATION_USE - 1);
            player.getInventory().setChanged();
            return;
        }

        OxygenSystem.TickResult result = OxygenSystem.tick(
                data.getInt(SATURATION_KEY),
                data.getInt(TICKS_KEY),
                MAX_SATURATION,
                oxygenSource(player)
        );
        data.putInt(SATURATION_KEY, result.saturation());
        data.putInt(TICKS_KEY, result.ticksUntilDrain());
        // A capability may have changed an equipped stack outside a menu
        // (for example, a pipe extracting oxygen), so make the armor inventory
        // participate in the next equipment synchronization.
        player.getInventory().setChanged();
    }

    public static boolean hasFullSuit(Player player) {
        return SUIT_SLOTS.stream().allMatch(slot -> {
            if (!(player.getItemBySlot(slot).getItem() instanceof SpaceSuitItem suit)) {
                return false;
            }
            return suit.getType().getSlot() == slot;
        });
    }

    /** A suit protects against vacuum only while it is complete and pressurized. */
    public static boolean protectsPlayer(Player player) {
        return hasFullSuit(player) && player.getPersistentData().getInt(SATURATION_KEY) > 0;
    }

    public static Status status(Player player) {
        CompoundTag data = player.getPersistentData();
        return new Status(
                data.getInt(SATURATION_KEY),
                MAX_SATURATION,
                oxygenAmount(player),
                hasAnySuit(player)
        );
    }

    private static OxygenSystem.OxygenSource oxygenSource(Player player) {
        return new OxygenSystem.OxygenSource() {
            @Override
            public int available() {
                return oxygenAmount(player);
            }

            @Override
            public int drain(int amount) {
                int remaining = amount;
                for (EquipmentSlot slot : SUIT_SLOTS) {
                    if (remaining <= 0) {
                        break;
                    }
                    remaining -= SpaceSuitItem.drainOxygen(player.getItemBySlot(slot), remaining);
                }
                if (remaining != amount) {
                    player.getInventory().setChanged();
                }
                return amount - remaining;
            }
        };
    }

    public static int oxygenAmount(Player player) {
        int amount = 0;
        for (EquipmentSlot slot : SUIT_SLOTS) {
            amount = Math.min(Integer.MAX_VALUE, amount + SpaceSuitItem.oxygenAmount(player.getItemBySlot(slot)));
        }
        return amount;
    }

    /** Draws oxygen from a facility and puts it into the player's chest plate. */
    public static int refillFrom(Player player, OxygenSystem.OxygenSource source, int amount) {
        if (amount <= 0) {
            return 0;
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof SpaceSuitItem suit)
                || suit.getType().getSlot() != EquipmentSlot.CHEST) {
            return 0;
        }
        int capacity = suit.oxygenCapacity();
        if (SpaceSuitItem.oxygenAmount(chest) >= capacity) {
            return 0;
        }
        int request = Math.min(amount, capacity - SpaceSuitItem.oxygenAmount(chest));
        request = Math.min(request, source.available());
        if (request <= 0) {
            return 0;
        }
        ItemStack filledChest = chest.copy();
        int accepted = SpaceSuitItem.fillOxygen(filledChest, request);
        if (accepted <= 0) {
            return 0;
        }
        int drawn = source.drain(accepted);
        if (drawn <= 0) {
            return 0;
        }
        if (drawn != accepted) {
            filledChest = chest.copy();
            SpaceSuitItem.fillOxygen(filledChest, drawn);
        }
        player.setItemSlot(EquipmentSlot.CHEST, filledChest);
        return drawn;
    }

    public static boolean hasAnySuit(Player player) {
        return SUIT_SLOTS.stream().anyMatch(slot -> {
            if (!(player.getItemBySlot(slot).getItem() instanceof SpaceSuitItem suit)) {
                return false;
            }
            return suit.getType().getSlot() == slot;
        });
    }

    private static void updateLunarSuitAttributes(Player player) {
        updateAttribute(
                player.getAttribute(Attributes.MOVEMENT_SPEED),
                LUNAR_BOOTS_SPEED_ID,
                LUNAR_BOOTS_SPEED,
                player.getItemBySlot(EquipmentSlot.FEET).is(NFContent.LUNAR_SPACE_SUIT_BOOTS.get())
        );
        updateAttribute(
                player.getAttribute(Attributes.ATTACK_SPEED),
                LUNAR_CHEST_ATTACK_SPEED_ID,
                LUNAR_CHEST_ATTACK_SPEED,
                player.getItemBySlot(EquipmentSlot.CHEST).is(NFContent.LUNAR_SPACE_SUIT_CHEST_PLATE.get())
        );
    }

    private static void updateAttribute(
            AttributeInstance attribute,
            ResourceLocation modifierId,
            AttributeModifier modifier,
            boolean equipped
    ) {
        if (attribute == null) {
            return;
        }
        if (equipped) {
            attribute.addOrUpdateTransientModifier(modifier);
        } else {
            attribute.removeModifier(modifierId);
        }
    }

    public record Status(int saturation, int maximum, int oxygenMb, boolean hasSuit) {
    }
}
