package dev.kmutliblock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kmutliblock.Kmutliblock;
import dev.kmutliblock.item.MultiblockAreaSelectorItem;
import dev.kmutliblock.item.MultiblockConnectedSelectorItem;
import dev.kmutliblock.item.MultiblockPatternToolItem;
import dev.kmutliblock.item.MultiblockSelection;
import dev.kmutliblock.item.PatternCopyPayload;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = Kmutliblock.MOD_ID, value = Dist.CLIENT)
public final class MultiblockToolClientEvents {
    private static final float SELECTION_ALPHA = 100.0F / 255.0F;
    private static IncomingPattern incoming;

    private record IncomingPattern(UUID transfer, int total, ByteArrayOutputStream bytes) { }

    private MultiblockToolClientEvents() { }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        MultiblockSelection.clearClient();
        incoming = null;
    }

    /** Parts arrive in send order. Only a fully assembled pattern gets a local copy button. */
    public static void receivePattern(PatternCopyPayload part) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || part.total() <= 0 || part.total() > PatternCopyPayload.MAX_BYTES
                || part.offset() < 0 || part.offset() >= part.total()
                || part.bytes().length != Math.min(PatternCopyPayload.CHUNK_BYTES, part.total() - part.offset())) {
            incoming = null;
            return;
        }
        if (part.offset() == 0) {
            incoming = new IncomingPattern(part.transfer(), part.total(), new ByteArrayOutputStream(part.bytes().length));
        }
        if (incoming == null || !incoming.transfer.equals(part.transfer()) || incoming.total != part.total()
                || incoming.bytes.size() != part.offset()) return;

        incoming.bytes.writeBytes(part.bytes());
        if (incoming.bytes.size() != incoming.total) return;
        String json = incoming.bytes.toString(StandardCharsets.UTF_8);
        incoming = null;

        // Vanilla handles COPY_TO_CLIPBOARD only when this particular chat line is clicked.
        minecraft.gui.getChat().addMessage(Component.translatable("message.kmutliblock.pattern.copy")
                .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, json))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("message.kmutliblock.pattern.copy")))));
    }

    @SubscribeEvent
    public static void renderSelection(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null || !isHoldingSelector(player)) return;

        Set<BlockPos> positions = MultiblockPatternToolItem.clientSelectedPositions(player, minecraft.level.dimension());
        if (positions.isEmpty()) return;

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (BlockPos pos : positions) {
            double x = pos.getX() - camera.x, y = pos.getY() - camera.y, z = pos.getZ() - camera.z;
            LevelRenderer.renderLineBox(pose, lines, x, y, z, x + 1, y + 1, z + 1,
                    1.0F, 0.0F, 0.0F, SELECTION_ALPHA);
        }
        buffers.endBatch(RenderType.lines());
    }

    private static boolean isHoldingSelector(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof MultiblockPatternToolItem
                    || stack.getItem() instanceof MultiblockAreaSelectorItem
                    || stack.getItem() instanceof MultiblockConnectedSelectorItem) return true;
        }
        return false;
    }
}
