package dev.kmutliblock.block;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/**
 * Shared helpers for dropping machine parts that keep their block entity state.
 */
public final class BlockEntityDropUtil {
    private BlockEntityDropUtil() {
    }

    /**
     * Creates a single self block drop and stores the block entity's custom data
     * on the dropped item so it is restored when the item is placed again.
     */
    public static List<ItemStack> selfWithBlockEntityData(
            BlockState state,
            LootParams.Builder params,
            BlockEntity blockEntity
    ) {
        ItemStack stack = new ItemStack(state.getBlock());
        blockEntity.saveToItem(stack, params.getLevel().registryAccess());
        return List.of(stack);
    }
}
