package dev.spacedcore.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

/** Stores bytes downloaded from artificial satellites. */
public final class AstronomicalDataStickItem extends Item {
    private static final String DATA_BYTES_TAG = "AstronomicalDataBytes";
    private static final String DATA_SYSTEM_TAG = "AstronomicalDataSystem";
    private static final String DATA_PLANET_TAG = "AstronomicalDataPlanet";

    public AstronomicalDataStickItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static long dataBytes(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof AstronomicalDataStickItem)) {
            return 0L;
        }
        return Math.max(0L, stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().getLong(DATA_BYTES_TAG));
    }

    public static String dataSystem(ItemStack stack) {
        return stack == null || stack.isEmpty()
                ? ""
                : stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString(DATA_SYSTEM_TAG);
    }

    public static String dataPlanet(ItemStack stack) {
        return stack == null || stack.isEmpty()
                ? ""
                : stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString(DATA_PLANET_TAG);
    }

    public static boolean acceptsTarget(ItemStack stack, String system, String planet) {
        String storedSystem = dataSystem(stack);
        String storedPlanet = dataPlanet(stack);
        return (storedSystem.isBlank() && storedPlanet.isBlank())
                || (storedSystem.equals(system) && storedPlanet.equals(planet));
    }

    public static void addData(ItemStack stack, String system, String planet, long amount) {
        if (stack == null || stack.isEmpty() || amount <= 0L
                || !(stack.getItem() instanceof AstronomicalDataStickItem)) {
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            long current = Math.max(0L, tag.getLong(DATA_BYTES_TAG));
            tag.putLong(DATA_BYTES_TAG, Long.MAX_VALUE - current < amount ? Long.MAX_VALUE : current + amount);
            tag.putString(DATA_SYSTEM_TAG, system == null ? "" : system);
            tag.putString(DATA_PLANET_TAG, planet == null ? "" : planet);
        });
    }

    /** Removes buffered bytes from this stick without changing its celestial source. */
    public static long consumeData(ItemStack stack, long amount) {
        if (stack == null || stack.isEmpty() || amount <= 0L
                || !(stack.getItem() instanceof AstronomicalDataStickItem)) {
            return 0L;
        }
        long consumed = Math.min(dataBytes(stack), amount);
        if (consumed <= 0L) {
            return 0L;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag ->
                tag.putLong(DATA_BYTES_TAG, Math.max(0L, tag.getLong(DATA_BYTES_TAG) - consumed)));
        return consumed;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        tooltip.add(Component.translatable(
                "tooltip.spaced_core.astronomical_data_stick.bytes",
                dataBytes(stack)
        ).withStyle(ChatFormatting.AQUA));
        String system = dataSystem(stack);
        String planet = dataPlanet(stack);
        if (!system.isBlank() && !planet.isBlank()) {
            tooltip.add(Component.translatable(
                    "tooltip.spaced_core.astronomical_data_stick.source",
                    system,
                    Component.translatable("space.spaced_core." + planet)
            ).withStyle(ChatFormatting.YELLOW));
        }
    }
}
