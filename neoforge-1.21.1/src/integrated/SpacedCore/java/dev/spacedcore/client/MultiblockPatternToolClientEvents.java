package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.item.MultiblockAreaSelectorItem;
import dev.spacedcore.item.MultiblockConnectedSelectorItem;
import dev.spacedcore.item.MultiblockPatternToolItem;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class MultiblockPatternToolClientEvents {
    private static final float RED = 1.0F;
    private static final float GREEN = 0.0F;
    private static final float BLUE = 0.0F;
    private static final float ALPHA = 0.55F;

    private MultiblockPatternToolClientEvents() {
    }

    @SubscribeEvent
    public static void renderSelectedBlocks(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null || !isHoldingTool(player)) {
            return;
        }

        Set<BlockPos> positions = MultiblockPatternToolItem.clientSelectedPositions(
                player,
                minecraft.level.dimension()
        );
        if (positions.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.lines());

        for (BlockPos pos : positions) {
            AABB box = new AABB(pos).move(-camera.x, -camera.y, -camera.z);
            LevelRenderer.renderLineBox(poseStack, buffer, box, RED, GREEN, BLUE, ALPHA);
        }

        bufferSource.endBatch(RenderType.lines());
    }

    private static boolean isHoldingTool(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof MultiblockPatternToolItem
                    || stack.getItem() instanceof MultiblockAreaSelectorItem
                    || stack.getItem() instanceof MultiblockConnectedSelectorItem) {
                return true;
            }
        }
        return false;
    }
}
