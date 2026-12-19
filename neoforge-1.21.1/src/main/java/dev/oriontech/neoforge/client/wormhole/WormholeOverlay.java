package dev.oriontech.neoforge.client.wormhole;

import com.mojang.blaze3d.vertex.*;
import dev.oriontech.neoforge.wormhole.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.util.List;

@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class WormholeOverlay {
    private static String target;
    static void draw(RenderLevelStageEvent event,List<WormholeBlockEntity> visible){
        var mc=Minecraft.getInstance();var camera=event.getCamera().getPosition();var pose=event.getPoseStack();var buffers=mc.renderBuffers().bufferSource();target=null;
        // 선 버퍼와 글꼴 버퍼를 번갈아 쓰면 BufferSource가 선 버퍼를 flush한다.
        // 기존 VertexConsumer를 계속 사용하지 않도록 격자를 먼저 전부 그리고 명시적으로 끝낸다.
        var lines=buffers.getBuffer(RenderType.lines());
        for(var be:visible){
            if(be.getBlockPos().distToCenterSqr(camera)>12*12)continue;var frame=be.end().frame();double half=frame.size()/2D+.015;
            for(var face:WormholeFrame.Face.values()){
                for(int i=0;i<=frame.size();i++){line(pose,lines,point(frame,face,i,0,half,camera),point(frame,face,i,frame.size(),half,camera),face.color);line(pose,lines,point(frame,face,0,i,half,camera),point(frame,face,frame.size(),i,half,camera),face.color);}
            }
            if(mc.hitResult instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK&&mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof WormholeBlock&&WormholeBlock.center(mc.level.getBlockState(hit.getBlockPos()),hit.getBlockPos()).equals(be.getBlockPos())){
                var port=frame.port(hit.getBlockPos(),hit.getDirection());
                if(port!=null){int index=port.face().ordinal()*frame.size()*frame.size()+port.u()*frame.size()+port.v();String status=be.peer()==null?"미연결":!be.ready()?"반대편 미로드":(be.portMask()&(1L<<index))==0?"대응 접점 미연결":"대응 접점 연결됨";
                    target=port.face().name()+" ["+port.u()+", "+port.v()+"] · "+status;
                    double u=port.u(),v=port.v();int color=0xFFFFFF;
                    line(pose,lines,point(frame,port.face(),u,v,half+.01,camera),point(frame,port.face(),u+1,v,half+.01,camera),color);
                    line(pose,lines,point(frame,port.face(),u+1,v,half+.01,camera),point(frame,port.face(),u+1,v+1,half+.01,camera),color);
                    line(pose,lines,point(frame,port.face(),u+1,v+1,half+.01,camera),point(frame,port.face(),u,v+1,half+.01,camera),color);
                    line(pose,lines,point(frame,port.face(),u,v+1,half+.01,camera),point(frame,port.face(),u,v,half+.01,camera),color);
                }
            }
        }
        buffers.endBatch(RenderType.lines());
        for(var be:visible){
            if(be.getBlockPos().distToCenterSqr(camera)>12*12)continue;var frame=be.end().frame();double half=frame.size()/2D+.015;
            for(var face:WormholeFrame.Face.values()){
                var p=point(frame,face,frame.size()/2D,frame.size()+.2,half,camera);pose.pushPose();pose.translate(p.x,p.y,p.z);pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());pose.scale(-.018f,-.018f,.018f);
                String name=face.name();mc.font.drawInBatch(name,-mc.font.width(name)/2f,0,0xFF000000|face.color,true,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0x50000000,LightTexture.FULL_BRIGHT);pose.popPose();
            }
        }
        buffers.endBatch();
    }
    private static Vec3 point(WormholeFrame f,WormholeFrame.Face face,double u,double v,double half,Vec3 camera){return Vec3.atCenterOf(f.center()).add(Vec3.atLowerCornerOf(f.normal(face).getNormal()).scale(half)).add(Vec3.atLowerCornerOf(f.horizontal(face).getNormal()).scale(u-f.size()/2D)).add(Vec3.atLowerCornerOf(f.vertical(face).getNormal()).scale(v-f.size()/2D)).subtract(camera);}
    private static void line(PoseStack pose,VertexConsumer builder,Vec3 a,Vec3 b,int color){var normal=b.subtract(a).normalize();for(var p:List.of(a,b))builder.addVertex(pose.last(),(float)p.x,(float)p.y,(float)p.z).setColor(0xD0000000|color).setNormal(pose.last(),(float)normal.x,(float)normal.y,(float)normal.z);}
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event){var mc=Minecraft.getInstance();if(target==null||mc.player==null||!(dev.oriontech.neoforge.pipe.PipeBlock.isWrench(mc.player.getMainHandItem())||dev.oriontech.neoforge.pipe.PipeBlock.isWrench(mc.player.getOffhandItem()))||!(mc.hitResult instanceof BlockHitResult hit)||!(mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof WormholeBlock))return;event.getGuiGraphics().drawCenteredString(mc.font,target,mc.getWindow().getGuiScaledWidth()/2,mc.getWindow().getGuiScaledHeight()/2+18,0xFFFFFF);}
    private WormholeOverlay(){}
}
