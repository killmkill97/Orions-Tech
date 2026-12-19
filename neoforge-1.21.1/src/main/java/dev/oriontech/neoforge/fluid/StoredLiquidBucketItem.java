package dev.oriontech.neoforge.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;

/** BucketItem 호환 용기지만 플레이어/디스펜서의 월드 설치는 허용하지 않는다. */
public final class StoredLiquidBucketItem extends BucketItem {
    public StoredLiquidBucketItem(Fluid fluid, Properties properties) { super(fluid, properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return InteractionResultHolder.pass(player.getItemInHand(hand)); }
    @Override public boolean emptyContents(Player player, Level level, BlockPos pos, BlockHitResult hit) { return false; }
    @Override public boolean emptyContents(Player player, Level level, BlockPos pos, BlockHitResult hit, ItemStack container) { return false; }
}
