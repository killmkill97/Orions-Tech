package dev.spacedcore.item;

import dev.spacedcore.block.entity.RecipeWorkbenchBlockEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/** Captures a configured crafting recipe as copyable JSON. */
public final class RecipeMakerItem extends Item {
    public RecipeMakerItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.spaced_core.recipe_maker").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        BlockEntity blockEntity = context.getLevel().getBlockEntity(context.getClickedPos());
        if (blockEntity instanceof RecipeWorkbenchBlockEntity workbench) {
            if (!workbench.hasIngredients()) {
                serverPlayer.sendSystemMessage(Component.translatable("message.spaced_core.recipe_maker.empty")
                        .withStyle(ChatFormatting.RED));
                return InteractionResult.SUCCESS;
            }
            if (workbench.getConfiguredOutput().isEmpty()) {
                serverPlayer.sendSystemMessage(Component.translatable("message.spaced_core.recipe_maker.result_empty")
                        .withStyle(ChatFormatting.RED));
                return InteractionResult.SUCCESS;
            }
            sendRecipe(serverPlayer, workbench.recipeJson());
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static void sendRecipe(ServerPlayer player, String json) {
        player.sendSystemMessage(Component.translatable("message.spaced_core.recipe_maker.generated")
                .withStyle(ChatFormatting.GREEN));
        player.sendSystemMessage(Component.literal(json)
                .withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, json))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("message.spaced_core.recipe_maker.copy_hover")
                        ))));
    }
}
