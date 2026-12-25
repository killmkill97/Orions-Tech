package dev.spacedcore.item;

import dev.oriontech.neoforge.api.rdu.RduStack;
import dev.oriontech.neoforge.api.rdu.RduStorage;
import dev.oriontech.neoforge.api.rdu.RduTypes;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

/** Stores astronomical RDU downloaded from artificial satellites. */
public final class AstronomicalDataStickItem extends Item {
    private static final String AMOUNT = "AstronomicalRdu";
    private static final String DATA_SYSTEM_TAG = "AstronomicalDataSystem";
    private static final String DATA_PLANET_TAG = "AstronomicalDataPlanet";

    public AstronomicalDataStickItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    private static RduStack read(ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        long amount = tag.getLong(tag.contains(AMOUNT) ? AMOUNT : "AstronomicalDataBytes");
        return RduStack.astronomical(Math.max(0, amount), tag.getString(DATA_SYSTEM_TAG), tag.getString(DATA_PLANET_TAG));
    }

    public record Storage(ItemStack stack) implements RduStorage {
        @Override public Optional<RduStack> contents() {
            return stack.getItem() instanceof AstronomicalDataStickItem ? Optional.of(read(stack)) : Optional.empty();
        }

        @Override public long capacity() { return Long.MAX_VALUE; }

        private void write(long amount, RduStack source) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.remove("AstronomicalDataBytes");
                tag.putLong(AMOUNT, amount);
                tag.putString(DATA_SYSTEM_TAG, source.source().get("system"));
                tag.putString(DATA_PLANET_TAG, source.source().get("planet"));
            });
        }

        @Override public long insert(RduStack offered, boolean simulate) {
            if (!(stack.getItem() instanceof AstronomicalDataStickItem) || !offered.type().equals(RduTypes.ASTRONOMICAL)
                    || offered.source().size() != 2 || offered.source().getOrDefault("system", "").isBlank()
                    || offered.source().getOrDefault("planet", "").isBlank()) return 0;
            var current = read(stack);
            if (!current.matches(offered) && (!current.source().get("system").isBlank()
                    || !current.source().get("planet").isBlank())) return 0;
            long moved = Math.min(offered.amount(), capacity() - current.amount());
            if (!simulate && moved > 0) write(current.amount() + moved, offered);
            return moved;
        }

        @Override public long extract(RduStack requested, boolean simulate) {
            if (!(stack.getItem() instanceof AstronomicalDataStickItem)) return 0;
            var current = read(stack);
            if (!current.matches(requested)) return 0;
            long moved = Math.min(requested.amount(), current.amount());
            if (!simulate && moved > 0) write(current.amount() - moved, current);
            return moved;
        }
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        var data = read(stack);
        tooltip.add(Component.translatable(
                "tooltip.spaced_core.astronomical_data_stick.rdu",
                data.amount(), data.type().unit()
        ).withStyle(ChatFormatting.AQUA));
        String system = data.source().get("system");
        String planet = data.source().get("planet");
        if (!system.isBlank() && !planet.isBlank()) {
            tooltip.add(Component.translatable(
                    "tooltip.spaced_core.astronomical_data_stick.source",
                    system,
                    Component.translatable("space.spaced_core." + planet)
            ).withStyle(ChatFormatting.YELLOW));
        }
    }
}
