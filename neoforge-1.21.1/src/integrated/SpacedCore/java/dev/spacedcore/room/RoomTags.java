package dev.spacedcore.room;

import dev.spacedcore.SpacedCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Datapack-extensible shell material tags used by the built-in room types. */
public final class RoomTags {
    public static final TagKey<Block> SPACE_CASING = tag("space_casing");
    public static final TagKey<Block> SPACE_GLASS = tag("space_glass");
    /** Blocks in this tag invalidate the interior of every SpacedCore room type. */
    public static final TagKey<Block> ROOM_FORBIDDEN = tag("room_forbidden");

    private RoomTags() {
    }

    private static TagKey<Block> tag(String path) {
        return TagKey.create(
                Registries.BLOCK,
                ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, path)
        );
    }
}
