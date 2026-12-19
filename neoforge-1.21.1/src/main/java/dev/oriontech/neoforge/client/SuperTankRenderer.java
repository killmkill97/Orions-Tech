package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oriontech.neoforge.superstorage.SuperTankBlock;
import dev.oriontech.neoforge.superstorage.SuperTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

public final class SuperTankRenderer implements net.minecraft.client.renderer.blockentity.BlockEntityRenderer<SuperTankBlockEntity> {
    // 전면 패널과 유체 사이에 모델 기준 1/32픽셀 간격을 둔다.
    private static final float FRONT_INSET = 1F / 512F;
    private static final float[][][] FACES = {
            {{0,0,1},{1,0,1},{1,0,0},{0,0,0}},
            {{0,1,0},{1,1,0},{1,1,1},{0,1,1}},
            {{1,0,0},{0,0,0},{0,1,0},{1,1,0}},
            {{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
            {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},
            {{1,0,1},{1,0,0},{1,1,0},{1,1,1}}
    };

    public SuperTankRenderer(net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context context) {}

    @Override public void render(SuperTankBlockEntity tank, float partialTick, PoseStack poses,
                                 MultiBufferSource buffers, int light, int overlay) {
        SuperStorageLabel.render(tank, tank.amount(), poses, buffers);
        FluidStack fluid = tank.storedFluid();
        if (fluid.isEmpty() || tank.capacity() <= 0) return;
        var extension = IClientFluidTypeExtensions.of(fluid.getFluid());
        ResourceLocation texture = extension.getStillTexture(fluid);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(texture == null ? ResourceLocation.withDefaultNamespace("block/water_still") : texture);
        int color = extension.getTintColor(fluid);
        if ((color >>> 24) == 0) color |= 0xFF000000;
        float min = .0625F, max = .9375F;
        Direction front = tank.getBlockState().getValue(SuperTankBlock.FACING);
        float minX = front == Direction.WEST ? min + FRONT_INSET : min;
        float maxX = front == Direction.EAST ? max - FRONT_INSET : max;
        float minZ = front == Direction.NORTH ? min + FRONT_INSET : min;
        float maxZ = front == Direction.SOUTH ? max - FRONT_INSET : max;
        float top = min + (max - min) * Math.clamp(tank.amount() / (float)tank.capacity(), .001F, 1F);
        VertexConsumer vertex = buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        if (fluid.getFluidType().getLightLevel(fluid) > 0) light = LightTexture.FULL_BRIGHT;
        for (Direction direction : Direction.values()) {
            float[][] points = FACES[direction.ordinal()];
            for (int i = 0; i < 4; i++) vertex.addVertex(poses.last(), points[i][0] == 0 ? minX : maxX,
                            min + (top - min) * points[i][1], points[i][2] == 0 ? minZ : maxZ)
                    .setColor(color).setUv(i == 0 || i == 3 ? sprite.getU0() : sprite.getU1(), i < 2 ? sprite.getV1() : sprite.getV0())
                    .setOverlay(overlay == 0 ? OverlayTexture.NO_OVERLAY : overlay).setLight(light)
                    .setNormal(poses.last(), direction.getStepX(), direction.getStepY(), direction.getStepZ());
        }
    }
}
