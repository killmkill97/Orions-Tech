package dev.spacedcore.client;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.space.ArtificialSatelliteData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Adds the deployed satellite identity only while the player holds Shift. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class RocketLinkerTooltipEvents {
    private RocketLinkerTooltipEvents() {
    }

    @SubscribeEvent
    public static void appendSatelliteUuid(ItemTooltipEvent event) {
        if (!Screen.hasShiftDown() || !(event.getItemStack().getItem() instanceof RocketLinkerItem)) {
            return;
        }
        RocketLinkerItem.satelliteUuid(event.getItemStack()).ifPresent(uuid -> {
            String name = RocketLinkerItem.satelliteName(event.getItemStack());
            if (name.isBlank()) {
                name = ClientSpaceCatalog.get().satellites().stream()
                        .filter(satellite -> satellite.uuid().equals(uuid))
                        .map(ArtificialSatelliteData::customName)
                        .findFirst()
                        .orElse("");
            }
            MutableComponent tooltip = name.isBlank()
                    ? Component.translatable(
                            "tooltip.spaced_core.rocket_linker.satellite_uuid",
                            uuid.toString()
                    )
                    : Component.translatable(
                            "tooltip.spaced_core.rocket_linker.satellite_name",
                            name
                    );
            event.getToolTip().add(tooltip.withStyle(ChatFormatting.LIGHT_PURPLE));
        });
    }
}
