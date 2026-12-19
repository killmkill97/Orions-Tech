package dev.spacedcore.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Bucket container for registry-only gases. It intentionally cannot place a fluid block. */
public final class GasBucketItem extends BucketItem {
    public GasBucketItem(Fluid content, Properties properties) {
        super(content, properties);
    }

    @Override
    public boolean emptyContents(
            @Nullable Player player,
            Level level,
            BlockPos pos,
            @Nullable BlockHitResult result,
            @Nullable ItemStack container
    ) {
        return false;
    }
}
