package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.neoforge.itempipe.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.oriontech.neoforge.pipe.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

/** 파이프 부착 장치 표시. 일반 파이프에는 렌더 호출/BE가 없다. */
public final class ItemPipeArmRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    private static final ResourceLocation MARKER=ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");
    public ItemPipeArmRenderer(BlockEntityRendererProvider.Context context){}
    @Override public void render(T be,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var mc=Minecraft.getInstance();
        var state=be.getBlockState();
        PipeSize size;
        if(state.getBlock() instanceof ItemPipeBlock item)size=item.size;
        else if(state.getBlock() instanceof PipeBlock fluid)size=fluid.size;
        else return;
        for(var face:Direction.values()){
            var arm=be instanceof ItemPipeBlockEntity items?items.arm(face):((PipeBlockEntity)be).pump(face);
            if(arm==null || PipeBlock.port(state,face)==PipePort.NONE)continue;
            var box=ArmMarkerGeometry.band(size,face);var vertices=buffers.getBuffer(RenderType.entityCutoutNoCull(MARKER));
            for(var side:Direction.values())if(side.getAxis()!=face.getAxis())quad(pose,vertices,box,side);
            // 가지의 사방 표면에 그려 카메라 각도/파이프 굵기와 무관하게 외부에서 보이게 한다.
            for(var side:Direction.values())if(side.getAxis()!=face.getAxis()){
                var point=ArmMarkerGeometry.icon(size,face,side);
                pose.pushPose();pose.translate(point.x,point.y,point.z);
                switch(side){case NORTH->pose.mulPose(Axis.YP.rotationDegrees(180));case WEST->pose.mulPose(Axis.YP.rotationDegrees(-90));case EAST->pose.mulPose(Axis.YP.rotationDegrees(90));case UP->pose.mulPose(Axis.XP.rotationDegrees(-90));case DOWN->pose.mulPose(Axis.XP.rotationDegrees(90));default->{}}
                float scale=(float)Math.min(.17,(.5-size.pixels/32D)*.75);pose.scale(scale,scale,.015F);
                mc.getItemRenderer().renderStatic(arm.arm(),ItemDisplayContext.FIXED,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,pose,buffers,be.getLevel(),face.ordinal());pose.popPose();
            }
        }
    }
    private static void quad(PoseStack pose,VertexConsumer v,AABB b,Direction side){
        double x0=b.minX,y0=b.minY,z0=b.minZ,x1=b.maxX,y1=b.maxY,z1=b.maxZ;
        switch(side){
            case DOWN->{vertex(pose,v,side,x0,y0,z0,0,1);vertex(pose,v,side,x1,y0,z0,1,1);vertex(pose,v,side,x1,y0,z1,1,0);vertex(pose,v,side,x0,y0,z1,0,0);}
            case UP->{vertex(pose,v,side,x0,y1,z1,0,1);vertex(pose,v,side,x1,y1,z1,1,1);vertex(pose,v,side,x1,y1,z0,1,0);vertex(pose,v,side,x0,y1,z0,0,0);}
            case NORTH->{vertex(pose,v,side,x1,y0,z0,0,1);vertex(pose,v,side,x0,y0,z0,1,1);vertex(pose,v,side,x0,y1,z0,1,0);vertex(pose,v,side,x1,y1,z0,0,0);}
            case SOUTH->{vertex(pose,v,side,x0,y0,z1,0,1);vertex(pose,v,side,x1,y0,z1,1,1);vertex(pose,v,side,x1,y1,z1,1,0);vertex(pose,v,side,x0,y1,z1,0,0);}
            case WEST->{vertex(pose,v,side,x0,y0,z0,0,1);vertex(pose,v,side,x0,y0,z1,1,1);vertex(pose,v,side,x0,y1,z1,1,0);vertex(pose,v,side,x0,y1,z0,0,0);}
            case EAST->{vertex(pose,v,side,x1,y0,z1,0,1);vertex(pose,v,side,x1,y0,z0,1,1);vertex(pose,v,side,x1,y1,z0,1,0);vertex(pose,v,side,x1,y1,z1,0,0);}
        }
    }
    private static void vertex(PoseStack pose,VertexConsumer v,Direction side,double x,double y,double z,float u,float w){v.addVertex(pose.last(),(float)x,(float)y,(float)z).setColor(64,230,255,255).setUv(u,w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(),side.getStepX(),side.getStepY(),side.getStepZ());}
}
