package dev.spacedcore.item;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Shared wrench recognition for common-tagged mod wrenches. */
public final class WrenchUtil {
    private static final TagKey<Item> COMMON_TOOLS_WRENCH = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("c", "tools/wrench")
    );
    private static final TagKey<Item> COMMON_WRENCHES = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("c", "wrenches")
    );

    private WrenchUtil() { }

    public static boolean isWrench(ItemStack stack) {
        return stack.is(COMMON_TOOLS_WRENCH)
                || stack.is(COMMON_WRENCHES);
    }
}
