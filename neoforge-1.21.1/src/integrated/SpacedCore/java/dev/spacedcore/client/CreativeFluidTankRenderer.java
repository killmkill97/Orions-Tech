package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.spacedcore.block.entity.CreativeFluidTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** Renders the selected creative-tank fluid inside the translucent glass shell. */
public final class CreativeFluidTankRenderer implements BlockEntityRenderer<CreativeFluidTankBlockEntity> {
    private static final ResourceLocation WATER_STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final float MIN = 0.18F;
    private static final float MAX = 0.82F;
    private static final int ALPHA = 190;

    public CreativeFluidTankRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(
            CreativeFluidTankBlockEntity tank,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        Fluid fluid = tank.selectedFluid();
        if (fluid == Fluids.EMPTY) {
            return;
        }
        FluidStack stack = new FluidStack(fluid, 1_000);
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
        ResourceLocation texture = extensions.getStillTexture(stack);
        if (texture == null) {
            texture = WATER_STILL;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(texture);
        int tint = extensions.getTintColor(stack);
        int red = (tint >> 16) & 0xFF;
        int green = (tint >> 8) & 0xFF;
        int blue = tint & 0xFF;
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        PoseStack.Pose pose = poseStack.last();
        renderCube(pose, consumer, sprite, red, green, blue, packedLight, packedOverlay);
    }

    private static void renderCube(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            TextureAtlasSprite sprite,
            int red,
            int green,
            int blue,
            int packedLight,
            int packedOverlay
    ) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        quad(pose, consumer, red, green, blue, packedLight, packedOverlay, 0, -1, 0,
                MIN, MIN, MAX, MAX, MIN, MAX, MAX, MIN, MIN, MIN, MIN, MIN, u0, v1, u1, v0);
        quad(pose, consumer, red, green, blue, packedLight, packedOverlay, 0, 1, 0,
                MIN, MAX, MIN, MAX, MAX, MIN, MAX, MAX, MAX, MIN, MAX, MAX, u0, v1, u1, v0);
        quad(pose, consumer, red, green, blue, packedLight, packedOverlay, 0, 0, -1,
                MAX, MIN, MIN, MIN, MIN, MIN, MIN, MAX, MIN, MAX, MAX, MIN, u0, v1, u1, v0);
        quad(pose, consumer, red, green, blue, packedLight, packedOverlay, 0, 0, 1,
                MIN, MIN, MAX, MAX, MIN, MAX, MAX, MAX, MAX, MIN, MAX, MAX, u0, v1, u1, v0);
        quad(pose, consumer, red, green, blue, packedLight, packedOverlay, -1, 0, 0,
                MIN, MIN, MIN, MIN, MIN, MAX, MIN, MAX, MAX, MIN, MAX, MIN, u0, v1, u1, v0);
        quad(pose, consumer, red, green, blue, packedLight, packedOverlay, 1, 0, 0,
                MAX, MIN, MAX, MAX, MIN, MIN, MAX, MAX, MIN, MAX, MAX, MAX, u0, v1, u1, v0);
    }

    private static void quad(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            int red,
            int green,
            int blue,
            int packedLight,
            int packedOverlay,
            int normalX,
            int normalY,
            int normalZ,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            float x2,
            float y2,
            float z2,
            float x3,
            float y3,
            float z3,
            float u0,
            float v0,
            float u1,
            float v1
    ) {
        vertex(pose, consumer, red, green, blue, packedLight, packedOverlay, normalX, normalY, normalZ, x0, y0, z0, u0, v0);
        vertex(pose, consumer, red, green, blue, packedLight, packedOverlay, normalX, normalY, normalZ, x1, y1, z1, u1, v0);
        vertex(pose, consumer, red, green, blue, packedLight, packedOverlay, normalX, normalY, normalZ, x2, y2, z2, u1, v1);
        vertex(pose, consumer, red, green, blue, packedLight, packedOverlay, normalX, normalY, normalZ, x3, y3, z3, u0, v1);
    }

    private static void vertex(
            PoseStack.Pose pose,
            VertexConsumer consumer,
            int red,
            int green,
            int blue,
            int packedLight,
            int packedOverlay,
            int normalX,
            int normalY,
            int normalZ,
            float x,
            float y,
            float z,
            float u,
            float v
    ) {
        consumer.addVertex(pose, x, y, z)
                .setColor(red, green, blue, ALPHA)
                .setUv(u, v)
                .setOverlay(packedOverlay)
                .setLight(packedLight)
                .setNormal(pose, normalX, normalY, normalZ);
    }
}
