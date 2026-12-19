package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.*;
import dev.gridengineering.wire.WireConnectionGrid;
import dev.oriontech.neoforge.pipe.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** 고정 GE JAR의 면 격자/아이콘을 공유하고 OT 파이프 상태만 표시한다. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class PipeConnectionOverlay {
    private static final ResourceLocation ON=ResourceLocation.parse("gridengineering:textures/ux/wire_conection_true.png");
    private static final ResourceLocation OFF=ResourceLocation.parse("gridengineering:textures/ux/wire_conection_false.png");
    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||mc.player.isShiftKeyDown()
            ||!(PipeBlock.isWrench(mc.player.getMainHandItem())||PipeBlock.isWrench(mc.player.getOffhandItem()))
            ||!(mc.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK)return;
        var pos=hit.getBlockPos();var state=mc.level.getBlockState(pos);if(!(state.getBlock() instanceof PipeBlock)&&!(state.getBlock() instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock))return;
        var pose=event.getPoseStack();var buffers=mc.renderBuffers().bufferSource();var camera=event.getCamera().getPosition();
        for(var face:Direction.values()){
            var axes=WireConnectionGrid.axes(face,mc.player.getDirection());
            region(pose,buffers,camera,pos,state,axes,axes.back(),0,0,1,1);
            region(pose,buffers,camera,pos,state,axes,axes.back(),5,0,6,1);
            region(pose,buffers,camera,pos,state,axes,axes.back(),0,5,1,6);
            region(pose,buffers,camera,pos,state,axes,axes.back(),5,5,6,6);
            region(pose,buffers,camera,pos,state,axes,axes.up(),1,0,5,1);
            region(pose,buffers,camera,pos,state,axes,axes.down(),1,5,5,6);
            region(pose,buffers,camera,pos,state,axes,axes.left(),0,1,1,5);
            region(pose,buffers,camera,pos,state,axes,axes.right(),5,1,6,5);
            region(pose,buffers,camera,pos,state,axes,axes.front(),1,1,5,5);
            var lines=buffers.getBuffer(RenderType.lines());
            for(int i:new int[]{0,1,5,6}){
                double n=i/6D;
                line(pose,lines,point(pos,axes,n,0,.516,camera),point(pos,axes,n,1,.516,camera),face);
                line(pose,lines,point(pos,axes,0,n,.516,camera),point(pos,axes,1,n,.516,camera),face);
            }
        }
    }
    private static Vec3 point(BlockPos pos,WireConnectionGrid.Axes axes,double x,double y,double offset,Vec3 camera){return WireConnectionGrid.point(pos,axes,x,y,offset).subtract(camera);}
    private static void region(PoseStack pose,MultiBufferSource buffers,Vec3 camera,BlockPos pos,BlockState state,
                               WireConnectionGrid.Axes axes,Direction d,int left,int top,int right,int bottom){
        var vertices=buffers.getBuffer(RenderType.entityTranslucent(PipeBlock.port(state,d)!=PipePort.NONE?ON:OFF));
        double minX=left/6D,maxX=right/6D,minY=1-bottom/6D,maxY=1-top/6D;
        double size=Math.min(Math.min(maxX-minX,maxY-minY)*.75,2.25/6);
        double x=(minX+maxX)/2,y=(minY+maxY)/2,h=size/2;
        quadVertex(pose,vertices,point(pos,axes,x-h,y-h,.515,camera),0,1,axes.front());
        quadVertex(pose,vertices,point(pos,axes,x+h,y-h,.515,camera),1,1,axes.front());
        quadVertex(pose,vertices,point(pos,axes,x+h,y+h,.515,camera),1,0,axes.front());
        quadVertex(pose,vertices,point(pos,axes,x-h,y+h,.515,camera),0,0,axes.front());
    }
    private static void quadVertex(PoseStack pose,VertexConsumer v,Vec3 p,float u,float w,Direction normal){
        v.addVertex(pose.last(),(float)p.x,(float)p.y,(float)p.z).setColor(255,255,255,210).setUv(u,w)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
            .setNormal(pose.last(),normal.getStepX(),normal.getStepY(),normal.getStepZ());
    }
    private static void line(PoseStack pose,VertexConsumer v,Vec3 start,Vec3 end,Direction normal){
        for(var p:new Vec3[]{start,end})v.addVertex(pose.last(),(float)p.x,(float)p.y,(float)p.z).setColor(0,0,0,185)
            .setNormal(pose.last(),normal.getStepX(),normal.getStepY(),normal.getStepZ());
    }
    private PipeConnectionOverlay(){}
}
