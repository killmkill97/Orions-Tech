package dev.spacedcore.item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class MultiblockAreaSelectorItem extends Item {
    private static final long MAX_AREA_VOLUME = 8_388_608L;
    private static final Map<UUID, PendingPoint> SERVER_PENDING_POINTS = new HashMap<>();
    private static final Map<UUID, PendingPoint> CLIENT_PENDING_POINTS = new HashMap<>();

    public MultiblockAreaSelectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_area_selector.first")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_area_selector.second")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_area_selector.clear")
                .withStyle(ChatFormatting.GRAY));
    }

    public static boolean handleRightClickBlock(Player player, InteractionHand hand, Level level, BlockPos pos) {
        if (!(player.getItemInHand(hand).getItem() instanceof MultiblockAreaSelectorItem)) {
            return false;
        }

        if (player.isShiftKeyDown()) {
            return true;
        }

        handlePointSelection(player, level, pos);
        return true;
    }

    public static boolean handleRightClickAir(Player player, InteractionHand hand, Level level) {
        if (!(player.getItemInHand(hand).getItem() instanceof MultiblockAreaSelectorItem)
                || !player.isShiftKeyDown()) {
            return false;
        }

        clearPendingPoint(player, level);
        MultiblockPatternToolItem.clearSelection(player, level);
        if (!level.isClientSide() && player instanceof ServerPlayer) {
            player.sendSystemMessage(Component.translatable("message.spaced_core.multiblock_pattern_tool.cleared"));
        }
        return true;
    }

    public static void clearPendingPoint(Player player, Level level) {
        pendingPointMap(level.isClientSide()).remove(player.getUUID());
    }

    private static void handlePointSelection(Player player, Level level, BlockPos pos) {
        Map<UUID, PendingPoint> points = pendingPointMap(level.isClientSide());
        PendingPoint firstPoint = points.get(player.getUUID());
        if (firstPoint == null || !firstPoint.dimension().equals(level.dimension())) {
            points.put(player.getUUID(), new PendingPoint(level.dimension(), pos.immutable()));
            MultiblockPatternToolItem.selectPosition(player, level, pos);
            if (!level.isClientSide() && player instanceof ServerPlayer) {
                player.sendSystemMessage(Component.translatable(
                        "message.spaced_core.multiblock_area_selector.first_point",
                        formatPos(pos)
                ));
            }
            return;
        }

        long volume = volume(firstPoint.pos(), pos);
        if (volume > MAX_AREA_VOLUME) {
            if (!level.isClientSide() && player instanceof ServerPlayer) {
                player.sendSystemMessage(Component.translatable(
                        "message.spaced_core.multiblock_area_selector.too_large",
                        volume,
                        MAX_AREA_VOLUME
                ).withStyle(ChatFormatting.RED));
            }
            return;
        }

        int added = MultiblockPatternToolItem.addBoxSelection(player, level, firstPoint.pos(), pos);
        int total = MultiblockPatternToolItem.selectedCount(player, level);
        points.remove(player.getUUID());
        if (!level.isClientSide() && player instanceof ServerPlayer) {
            player.sendSystemMessage(Component.translatable(
                    "message.spaced_core.multiblock_area_selector.selected_area",
                    formatPos(firstPoint.pos()),
                    formatPos(pos),
                    added,
                    total
            ));
        }
    }

    private static long volume(BlockPos first, BlockPos second) {
        long x = Math.abs((long) first.getX() - second.getX()) + 1L;
        long y = Math.abs((long) first.getY() - second.getY()) + 1L;
        long z = Math.abs((long) first.getZ() - second.getZ()) + 1L;
        return x * y * z;
    }

    private static Map<UUID, PendingPoint> pendingPointMap(boolean clientSide) {
        return clientSide ? CLIENT_PENDING_POINTS : SERVER_PENDING_POINTS;
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private record PendingPoint(ResourceKey<Level> dimension, BlockPos pos) {
    }
}
