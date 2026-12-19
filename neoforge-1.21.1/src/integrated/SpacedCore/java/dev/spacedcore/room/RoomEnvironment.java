package dev.spacedcore.room;

import dev.spacedcore.block.entity.RoomControllerBlockEntity;
import net.minecraft.server.level.ServerLevel;

/** Pluggable runtime behavior for a formed room. */
@FunctionalInterface
public interface RoomEnvironment {
    RoomEnvironment ALWAYS_READY = (controller, level) -> true;

    /** Runs after the room has paid its power cost for this tick. */
    boolean tick(RoomControllerBlockEntity controller, ServerLevel level);

    /** Whether this environment owns the room-condition value instead of the cleaner. */
    default boolean managesCondition() {
        return false;
    }

    /** Initializes the condition when a room is first formed or re-formed. */
    default void initialize(RoomControllerBlockEntity controller) {
    }

    /** Clears transient state when a room is broken or re-formed. */
    default void reset(RoomControllerBlockEntity controller) {
    }
}
