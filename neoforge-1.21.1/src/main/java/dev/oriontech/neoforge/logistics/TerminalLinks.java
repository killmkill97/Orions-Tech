package dev.oriontech.neoforge.logistics;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

public final class TerminalLinks {
    private static final String KEY = "orionstech:terminal_selection";

    private TerminalLinks() {}

    private static CompoundTag selection(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(KEY);
    }

    public static void tooltip(ItemStack stack, List<Component> lines) {
        var saved = selection(stack);
        if (!saved.hasUUID("id")) return;
        BlockPos pos = BlockPos.of(saved.getLong("pos"));
        lines.add(Component.translatable("tooltip.orionstech.long_distance.first", saved.getString("dimension"),
                pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("tooltip.orionstech.long_distance.clear").withStyle(ChatFormatting.GRAY));
    }

    public static void clear(ServerPlayer player, ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
        message(player, "cleared");
    }

    public static void click(ServerPlayer player, ItemStack stack, BlockPos pos) {
        var level = player.serverLevel();
        var data = LongDistanceNetworkData.get(level, LongDistanceKind.INTEGRATED);
        if (data.unlink(level, pos)) {
            message(player, "unlinked");
            return;
        }
        var saved = selection(stack);
        String dimension = level.dimension().location().toString();
        if (!saved.hasUUID("id")) {
            var token = data.select(pos);
            if (token == null) { message(player, "stale"); return; }
            saved.putUUID("id", token);
            saved.putString("dimension", dimension);
            saved.putLong("pos", pos.asLong());
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, saved));
            message(player, "selected", pos.getX(), pos.getY(), pos.getZ());
            return;
        }
        if (!dimension.equals(saved.getString("dimension"))) {
            message(player, "separate");
            return;
        }
        var first = BlockPos.of(saved.getLong("pos"));
        var result = data.link(level, first, saved.getUUID("id"), pos);
        switch (result) {
            case SAME -> message(player, "same");
            case SEPARATE -> message(player, "separate");
            case STALE, LINKED -> {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
                message(player, result == LongDistanceNetworkData.LinkResult.LINKED ? "linked" : "stale");
            }
        }
    }

    private static void message(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.orionstech.long_distance." + key, args), true);
    }
}
