package dev.oriontech.neoforge.clipboard;

import dev.oriontech.neoforge.logistics.TerminalLinks;
import dev.oriontech.neoforge.registry.ModLongDistance;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

public final class ClipboardItem extends Item {
    private static final String SETTINGS = "orionstech:clipboard_settings";

    public ClipboardItem() { super(new Properties().stacksTo(1)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player.pick(player.blockInteractionRange(), 1, false).getType() != HitResult.Type.MISS)
            return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer server && !server.isSpectator()) {
            if (player.isShiftKeyDown()) {
                if (!dev.oriontech.neoforge.drone.DroneLinks.clear(server, stack)) TerminalLinks.clear(server, stack);
            }
            else ClipboardNotes.open(server, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var stack = event.getItemStack();
        if (!(stack.getItem() instanceof ClipboardItem) || event.getUseItem() == TriState.FALSE
                || event.getUseBlock() == TriState.FALSE) return;
        var level = event.getLevel();
        var target = level.getBlockEntity(event.getPos());
        boolean integrated = level.getBlockState(event.getPos()).is(ModLongDistance.INTEGRATED_TERMINAL.get());
        String kind = MachineSettings.kind(target);
        boolean port = event.getEntity().isShiftKeyDown() && target instanceof dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity controller && controller.drone != null;
        if (!port && !integrated && kind == null) return;
        var player = event.getEntity();
        if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, event.getPos())
                || !player.mayUseItemAt(event.getPos(), event.getHitVec().getDirection(), stack)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (level.isClientSide) return;
        if (port && player instanceof ServerPlayer server) {
            dev.oriontech.neoforge.drone.DroneLinks.click(server, stack, event.getPos());
            return;
        }
        if (integrated) {
            if (player instanceof ServerPlayer server) TerminalLinks.click(server, stack, event.getPos());
            return;
        }
        var name = target.getBlockState().getBlock().getName();
        if (!player.isShiftKeyDown()) {
            var data = MachineSettings.copy(target, kind);
            if (data.sizeInBytes() > 64 * 1024) {
                message(player, "large");
                return;
            }
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(SETTINGS, data));
            message(player, "copied", name);
            return;
        }
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(SETTINGS);
        if (data.isEmpty()) message(player, "empty");
        else if (!kind.equals(data.getString("kind"))) message(player, "incompatible");
        else {
            int skipped = MachineSettings.paste(target, data);
            if (skipped == 0) message(player, "pasted", name);
            else message(player, "skipped", name, skipped);
        }
    }

    private static void message(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.orionstech.clipboard." + key, args), true);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.orionstech.clipboard.notes").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.orionstech.clipboard.settings").withStyle(ChatFormatting.GRAY));
        TerminalLinks.tooltip(stack, lines);
        var saved = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(SETTINGS);
        var id = ResourceLocation.tryParse(saved.getString("source"));
        if (id != null) BuiltInRegistries.BLOCK.getOptional(id).ifPresent(block ->
                lines.add(Component.translatable("tooltip.orionstech.clipboard.source", block.getName()).withStyle(ChatFormatting.AQUA)));
    }
}
