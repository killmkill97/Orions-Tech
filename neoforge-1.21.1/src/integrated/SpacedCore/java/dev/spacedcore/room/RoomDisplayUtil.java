package dev.spacedcore.room;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Client-safe naming convention shared by room-aware screens and recipe viewers. */
public final class RoomDisplayUtil {
    private RoomDisplayUtil() {
    }

    public static Component displayName(ResourceLocation roomId) {
        return Component.translatable(
                "room." + roomId.getNamespace() + "." + roomId.getPath().replace('/', '.')
        );
    }
}
