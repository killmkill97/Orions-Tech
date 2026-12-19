package dev.kmutliblock.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class MultiblockConnectedSelectorItem extends Item {
    public MultiblockConnectedSelectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.kmutliblock.multiblock_connected_selector.use",
                MultiblockSelection.MAX_CONNECTED_BLOCKS).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.kmutliblock.multiblock_connected_selector.clear").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) return InteractionResult.PASS;
        Level level = context.getLevel();
        if (player instanceof ServerPlayer serverPlayer) {
            MultiblockSelection.selectConnected(serverPlayer, context.getClickedPos());
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        MultiblockSelection.clear(player, level);
        if (!level.isClientSide()) player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.cleared"));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}

