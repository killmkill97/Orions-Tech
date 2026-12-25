package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.spacedcore.block.entity.RocketFuelTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.RenderShape;

/** Ordinary camo is part of the chunk mesh. Only special animated models need a renderer. */
public final class RocketFuelTankRenderer implements BlockEntityRenderer<RocketFuelTankBlockEntity> {
    public RocketFuelTankRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(RocketFuelTankBlockEntity tank, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int light, int overlay) {
        if (!tank.hasCamo()) return;
        var displayed = tank.displayedState();
        if (displayed.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED) {
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(displayed, poseStack, buffers, light, overlay);
        }
    }
}
