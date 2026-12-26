package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.*;
import dev.gridengineering.wire.WireConnectionGrid;
import dev.oriontech.neoforge.pipe.*;
import dev.oriontech.neoforge.redstone.SignalCable;
import dev.oriontech.neoforge.pipe.NetworkPipe;
import dev.oriontech.neoforge.optical.OpticalDataCable;
import dev.oriontech.neoforge.tool.MachineRotation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Rotation and connection controls use the same GE hit regions as the server. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class PipeConnectionOverlay {
    private static final ResourceLocation ON=ResourceLocation.parse("gridengineering:textures/ux/wire_conection_true.png");
    private static final ResourceLocation OFF=ResourceLocation.parse("gridengineering:textures/ux/wire_conection_false.png");
    private static final ResourceLocation ROTATE=ResourceLocation.parse("orionstech:textures/ui/rotation.png");
    private static final int[] LINES={0,1,5,6};
    private record RotationGrid(DirectionProperty facing, Direction target) {}
    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||!(mc.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK)return;
        var pos=hit.getBlockPos();var state=mc.level.getBlockState(pos);
        boolean placing=PipePlacementItem.showsGrid(state.getBlock(),mc.player);
        boolean rotating=!placing && MachineRotation.showing(mc.player);
        if(!placing && !rotating && !(state.getBlock() instanceof OpticalDataCable
                ? OpticalDataCable.showGrid(mc.player) : PipeBlock.showsConnectionGrid(mc.player)))return;
        RotationGrid grid=null;
        if(rotating){
            var facing=MachineRotation.facing(state);
            if(facing==null)return;
            grid=new RotationGrid(facing,PipeBlock.gridDirection(pos,hit,mc.player));
        }else if(!(state.getBlock() instanceof PipeBlock)&&!(state.getBlock() instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock)
                &&!(state.getBlock() instanceof SignalCable)&&!(state.getBlock() instanceof NetworkPipe))return;
        var pose=event.getPoseStack();var buffers=mc.renderBuffers().bufferSource();var camera=event.getCamera().getPosition();
        for(var face:Direction.values()){
            if(rotating&&face!=hit.getDirection())continue;
            var axes=WireConnectionGrid.axes(face,mc.player.getDirection());
            region(pose,buffers,camera,pos,state,grid,axes,axes.back(),0,0,1,1);
            region(pose,buffers,camera,pos,state,grid,axes,axes.back(),5,0,6,1);
            region(pose,buffers,camera,pos,state,grid,axes,axes.back(),0,5,1,6);
            region(pose,buffers,camera,pos,state,grid,axes,axes.back(),5,5,6,6);
            region(pose,buffers,camera,pos,state,grid,axes,axes.up(),1,0,5,1);
            region(pose,buffers,camera,pos,state,grid,axes,axes.down(),1,5,5,6);
            region(pose,buffers,camera,pos,state,grid,axes,axes.left(),0,1,1,5);
            region(pose,buffers,camera,pos,state,grid,axes,axes.right(),5,1,6,5);
            region(pose,buffers,camera,pos,state,grid,axes,axes.front(),1,1,5,5);
            var lines=buffers.getBuffer(RenderType.lines());
            for(int i:LINES){
                double n=i/6D;
                line(pose,lines,point(pos,axes,n,0,.516,camera),point(pos,axes,n,1,.516,camera),face);
                line(pose,lines,point(pos,axes,0,n,.516,camera),point(pos,axes,1,n,.516,camera),face);
            }
        }
    }
    private static Vec3 point(BlockPos pos,WireConnectionGrid.Axes axes,double x,double y,double offset,Vec3 camera){return WireConnectionGrid.point(pos,axes,x,y,offset).subtract(camera);}
    private static void region(PoseStack pose,MultiBufferSource buffers,Vec3 camera,BlockPos pos,BlockState state,RotationGrid grid,
                               WireConnectionGrid.Axes axes,Direction d,int left,int top,int right,int bottom){
        ResourceLocation icon;
        int color=0xD2FFFFFF;
        if(grid!=null){
            if(!grid.facing.getPossibleValues().contains(d))return;
            icon=ROTATE;
            if(state.getValue(grid.facing)==d)color=0xFF60FF94;
            else if(grid.target==d)color=0xFFFFDB50;
        }else{
            boolean connected=state.getBlock() instanceof SignalCable?SignalCable.connected(state,d):state.getBlock() instanceof NetworkPipe?NetworkPipe.connected(state,d):PipeBlock.port(state,d)!=PipePort.NONE;
            icon=connected?ON:OFF;
        }
        var vertices=buffers.getBuffer(RenderType.entityTranslucent(icon));
        double minX=left/6D,maxX=right/6D,minY=1-bottom/6D,maxY=1-top/6D;
        double size=Math.min(Math.min(maxX-minX,maxY-minY)*.75,2.25/6);
        double x=(minX+maxX)/2,y=(minY+maxY)/2,h=size/2;
        // Offset the same mask by one texel so white arrows stay legible on bright casings.
        if(grid!=null)icon(pose,vertices,camera,pos,axes,x+size/16,y-size/16,h,.513,0xCD000000);
        icon(pose,vertices,camera,pos,axes,x,y,h,.515,color);
    }
    private static void icon(PoseStack pose,VertexConsumer vertices,Vec3 camera,BlockPos pos,WireConnectionGrid.Axes axes,
                             double x,double y,double h,double depth,int color){
        quadVertex(pose,vertices,point(pos,axes,x-h,y-h,depth,camera),0,1,axes.front(),color);
        quadVertex(pose,vertices,point(pos,axes,x+h,y-h,depth,camera),1,1,axes.front(),color);
        quadVertex(pose,vertices,point(pos,axes,x+h,y+h,depth,camera),1,0,axes.front(),color);
        quadVertex(pose,vertices,point(pos,axes,x-h,y+h,depth,camera),0,0,axes.front(),color);
    }
    private static void quadVertex(PoseStack pose,VertexConsumer v,Vec3 p,float u,float w,Direction normal,int color){
        v.addVertex(pose.last(),(float)p.x,(float)p.y,(float)p.z).setColor(color).setUv(u,w)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
            .setNormal(pose.last(),normal.getStepX(),normal.getStepY(),normal.getStepZ());
    }
    private static void line(PoseStack pose,VertexConsumer v,Vec3 start,Vec3 end,Direction normal){
        for(var p:new Vec3[]{start,end})v.addVertex(pose.last(),(float)p.x,(float)p.y,(float)p.z).setColor(0,0,0,185)
            .setNormal(pose.last(),normal.getStepX(),normal.getStepY(),normal.getStepZ());
    }
    private PipeConnectionOverlay(){}
}
