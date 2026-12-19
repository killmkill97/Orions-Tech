package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.spacedcore.block.entity.FluidTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** Renders the stored fluid inside the temporary fusion-glass tank shell. */
public final class FluidTankRenderer implements BlockEntityRenderer<FluidTankBlockEntity> {
    private static final ResourceLocation WATER_STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final float MIN = .18F;
    private static final float MAX = .82F;
    private static final int ALPHA = 255;

    public FluidTankRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(FluidTankBlockEntity tank, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        FluidTankBlockEntity.RenderContents contents = tank.renderContents();
        FluidStack stack = contents.fluid();
        if (stack.isEmpty()) return;
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(stack.getFluid());
        ResourceLocation texture = extensions.getStillTexture(stack);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(texture == null ? WATER_STILL : texture);
        int tint = extensions.getTintColor(stack);
        float height = MIN + (MAX - MIN) * Math.clamp(contents.fillRatio(), .02F, 1F);
        renderCube(poses.last(), buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)), sprite,
                (tint >> 16) & 255, (tint >> 8) & 255, tint & 255, light, overlay, height);
    }

    private static void renderCube(PoseStack.Pose pose, VertexConsumer c, TextureAtlasSprite s, int r, int g, int b, int light, int overlay, float top) {
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        quad(pose,c,r,g,b,light,overlay,0,-1,0, MIN,MIN,MAX, MAX,MIN,MAX, MAX,MIN,MIN, MIN,MIN,MIN,u0,v1,u1,v0);
        quad(pose,c,r,g,b,light,overlay,0,1,0, MIN,top,MIN, MAX,top,MIN, MAX,top,MAX, MIN,top,MAX,u0,v1,u1,v0);
        quad(pose,c,r,g,b,light,overlay,0,0,-1, MAX,MIN,MIN, MIN,MIN,MIN, MIN,top,MIN, MAX,top,MIN,u0,v1,u1,v0);
        quad(pose,c,r,g,b,light,overlay,0,0,1, MIN,MIN,MAX, MAX,MIN,MAX, MAX,top,MAX, MIN,top,MAX,u0,v1,u1,v0);
        quad(pose,c,r,g,b,light,overlay,-1,0,0, MIN,MIN,MIN, MIN,MIN,MAX, MIN,top,MAX, MIN,top,MIN,u0,v1,u1,v0);
        quad(pose,c,r,g,b,light,overlay,1,0,0, MAX,MIN,MAX, MAX,MIN,MIN, MAX,top,MIN, MAX,top,MAX,u0,v1,u1,v0);
    }
    private static void quad(PoseStack.Pose p, VertexConsumer c, int r,int g,int b,int l,int o,int nx,int ny,int nz,
                             float x0,float y0,float z0,float x1,float y1,float z1,float x2,float y2,float z2,float x3,float y3,float z3,float u0,float v0,float u1,float v1) {
        v(p,c,r,g,b,l,o,nx,ny,nz,x0,y0,z0,u0,v0); v(p,c,r,g,b,l,o,nx,ny,nz,x1,y1,z1,u1,v0);
        v(p,c,r,g,b,l,o,nx,ny,nz,x2,y2,z2,u1,v1); v(p,c,r,g,b,l,o,nx,ny,nz,x3,y3,z3,u0,v1);
    }
    private static void v(PoseStack.Pose p, VertexConsumer c, int r,int g,int b,int l,int o,int nx,int ny,int nz,float x,float y,float z,float u,float v) {
        c.addVertex(p,x,y,z).setColor(r,g,b,ALPHA).setUv(u,v).setOverlay(o).setLight(l).setNormal(p,nx,ny,nz);
    }
}
