package dev.spacedcore.item;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class MultiblockConnectedSelectorItem extends Item {
    private static final int MAX_CONNECTED_BLOCKS = 64;

    public MultiblockConnectedSelectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_connected_selector.select")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_connected_selector.neighbors")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_connected_selector.clear")
                .withStyle(ChatFormatting.GRAY));
    }

    public static boolean handleRightClickBlock(Player player, InteractionHand hand, Level level, BlockPos pos) {
        if (!(player.getItemInHand(hand).getItem() instanceof MultiblockConnectedSelectorItem)) {
            return false;
        }

        if (player.isShiftKeyDown()) {
            return true;
        }

        selectConnectedBlocks(player, level, pos);
        return true;
    }

    public static boolean handleRightClickAir(Player player, InteractionHand hand, Level level) {
        if (!(player.getItemInHand(hand).getItem() instanceof MultiblockConnectedSelectorItem)
                || !player.isShiftKeyDown()) {
            return false;
        }

        MultiblockPatternToolItem.clearSelection(player, level);
        MultiblockAreaSelectorItem.clearPendingPoint(player, level);
        if (!level.isClientSide() && player instanceof ServerPlayer) {
            player.sendSystemMessage(Component.translatable("message.spaced_core.multiblock_pattern_tool.cleared"));
        }
        return true;
    }

    private static void selectConnectedBlocks(Player player, Level level, BlockPos startPos) {
        Block targetBlock = level.getBlockState(startPos).getBlock();
        if (level.getBlockState(startPos).isAir()) {
            return;
        }

        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        int added = 0;
        int matched = 0;

        BlockPos immutableStart = startPos.immutable();
        queue.add(immutableStart);
        visited.add(immutableStart);

        while (!queue.isEmpty() && matched < MAX_CONNECTED_BLOCKS) {
            BlockPos current = queue.remove();
            if (level.getBlockState(current).getBlock() != targetBlock) {
                continue;
            }

            matched++;
            if (MultiblockPatternToolItem.selectPosition(player, level, current)) {
                added++;
            }

            for (int xOffset = -1; xOffset <= 1; xOffset++) {
                for (int yOffset = -1; yOffset <= 1; yOffset++) {
                    for (int zOffset = -1; zOffset <= 1; zOffset++) {
                        if (xOffset == 0 && yOffset == 0 && zOffset == 0) {
                            continue;
                        }

                        BlockPos neighbor = current.offset(xOffset, yOffset, zOffset);
                        if (visited.add(neighbor.immutable())
                                && level.getBlockState(neighbor).getBlock() == targetBlock) {
                            queue.add(neighbor.immutable());
                        }
                    }
                }
            }
        }

        if (!level.isClientSide() && player instanceof ServerPlayer) {
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(targetBlock);
            player.sendSystemMessage(Component.translatable(
                    "message.spaced_core.multiblock_connected_selector.selected",
                    matched,
                    blockId.toString(),
                    added,
                    MultiblockPatternToolItem.selectedCount(player, level)
            ));
        }
    }
}
