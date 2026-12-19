package dev.spacedcore.room;

import net.minecraft.network.chat.Component;

/** Result returned by a room structure validator. */
public record RoomValidationResult(boolean formed, RoomBounds bounds, Component error) {
    public static RoomValidationResult formed(RoomBounds bounds) {
        return new RoomValidationResult(true, bounds, Component.empty());
    }

    public static RoomValidationResult invalid(Component error) {
        return new RoomValidationResult(false, null, error);
    }
}
