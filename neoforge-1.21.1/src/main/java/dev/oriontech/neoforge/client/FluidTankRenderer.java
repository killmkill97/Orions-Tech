package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.*;
import dev.oriontech.neoforge.tank.FluidTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

public final class FluidTankRenderer implements BlockEntityRenderer<FluidTankBlockEntity> {
    private static final float[][][] FACES = {
            {{0,0,1},{1,0,1},{1,0,0},{0,0,0}},
            {{0,1,0},{1,1,0},{1,1,1},{0,1,1}},
            {{1,0,0},{0,0,0},{0,1,0},{1,1,0}},
            {{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
            {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},
            {{1,0,1},{1,0,0},{1,1,0},{1,1,1}}
    };
    public FluidTankRenderer(BlockEntityRendererProvider.Context context) {}
    @Override public void render(FluidTankBlockEntity tank, float partialTick, PoseStack poses,
                                 MultiBufferSource buffers, int light, int overlay) {
        var fluid = tank.displayedFluid();
        if (fluid.isEmpty()) return;
        var extension = IClientFluidTypeExtensions.of(fluid.getFluid());
        var texture = extension.getStillTexture(fluid);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(texture == null ? ResourceLocation.withDefaultNamespace("block/water_still") : texture);
        int color = extension.getTintColor(fluid);
        if ((color >>> 24) == 0) color |= 0xFF000000;
        float min=.0625F, max=.9375F;
        float top = FluidTankItemModels.surface(tank.amount(),tank.capacity());
        VertexConsumer vertex = buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        if (fluid.getFluidType().getLightLevel(fluid) > 0) light = LightTexture.FULL_BRIGHT;
        for(Direction direction:Direction.values()) {
            float[][] points = FACES[direction.ordinal()];
            for(int i=0;i<4;i++) vertex.addVertex(poses.last(),min+(max-min)*points[i][0],
                            min+(top-min)*points[i][1],min+(max-min)*points[i][2])
                    .setColor(color).setUv(i==0||i==3?sprite.getU0():sprite.getU1(),i<2?sprite.getV1():sprite.getV0())
                    .setOverlay(overlay).setLight(light).setNormal(poses.last(),direction.getStepX(),direction.getStepY(),direction.getStepZ());
        }
    }
}
