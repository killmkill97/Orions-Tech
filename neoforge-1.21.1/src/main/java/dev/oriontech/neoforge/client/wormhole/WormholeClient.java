package dev.oriontech.neoforge.client.wormhole;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.oriontech.neoforge.wormhole.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.opengl.*;
import java.io.IOException;
import java.util.*;

/** 실제 원격 지형을 저해상도 화면에 렌더링한 뒤 구 표면에서 굴절시킨다. 재귀 렌더링은 하지 않는다. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class WormholeClient {
    private static ShaderInstance shader;
    private static WormholeScene scene;
    private static TextureTarget view;
    private static UUID requestedPair;
    private static BlockPos requestedCenter;
    private static long requestedAt,lastDraw;
    private static Object world;
    public static void shaders(RegisterShadersEvent event)throws IOException{
        close();WormholeView.client=WormholeClient::receive;
        event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.parse("orionstech:wormhole"),DefaultVertexFormat.POSITION_COLOR_NORMAL),s->shader=s);
    }
    private static void receive(WormholeView.Scene next){
        if(next.peer()==null||!next.pair().equals(requestedPair)||!next.center().equals(requestedCenter)||Minecraft.getInstance().level!=world)return;
        if(scene!=null&&scene.matches(next))return;if(scene!=null)scene.close();scene=new WormholeScene(next);lastDraw=0;
    }
    private static void close(){if(scene!=null){scene.close();scene=null;}if(view!=null){view.destroyBuffers();view=null;}requestedPair=null;requestedCenter=null;requestedAt=0;}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){close();world=null;}
    @SubscribeEvent public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||shader==null)return;
        if(world!=mc.level){close();world=mc.level;}
        var camera=event.getCamera().getPosition();var visible=WormholeBlockEntity.clientInstances().stream().filter(b->b.end()!=null&&!b.isRemoved()&&b.getLevel()==mc.level&&b.getBlockPos().distToCenterSqr(camera)<128*128&&event.getFrustum().isVisible(new AABB(b.getBlockPos()).inflate(2.0D))).sorted(Comparator.comparingDouble(b->b.getBlockPos().distToCenterSqr(camera))).limit(64).toList();
        if(visible.isEmpty())return;var nearest=visible.getFirst();long now=System.nanoTime();
        if(nearest.peer()!=null&&nearest.getBlockPos().distToCenterSqr(camera)<24*24&&(now-requestedAt>1_000_000_000L||!Objects.equals(requestedPair,nearest.end().pair())||!Objects.equals(requestedCenter,nearest.getBlockPos()))){
            if(!Objects.equals(requestedPair,nearest.end().pair())||!Objects.equals(requestedCenter,nearest.getBlockPos())){if(scene!=null){scene.close();scene=null;}}
            requestedAt=now;requestedPair=nearest.end().pair();requestedCenter=nearest.getBlockPos();PacketDistributor.sendToServer(new WormholeView.Request(requestedCenter,requestedPair));
        }
        mc.renderBuffers().bufferSource().endBatch();
        var oldShader=RenderSystem.getShader();int oldActive=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE),oldBinding=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);int texture0=RenderSystem.getShaderTexture(0),texture2=RenderSystem.getShaderTexture(2);
        int[] bindings=new int[3];for(int i=0;i<3;i++){RenderSystem.activeTexture(GL13.GL_TEXTURE0+i);bindings[i]=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);}RenderSystem.activeTexture(oldActive);
        int drawFbo=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),readFbo=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int blendSrc=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),blendDst=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),alphaSrc=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),alphaDst=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),blend=GL11.glIsEnabled(GL11.GL_BLEND),cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),mask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        var projection=new Matrix4f(RenderSystem.getProjectionMatrix());var sorting=RenderSystem.getVertexSorting();int[] viewport=new int[4];GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        try{
            boolean ready=scene!=null&&nearest.peer()!=null&&scene.data.peer().equals(nearest.peer())&&nearest.end().pair().equals(scene.data.pair())&&nearest.getBlockPos().equals(scene.data.center());
            if(ready&&(view==null||now-lastDraw>=33_333_333L)){drawRemote(event,nearest,camera);lastDraw=now;}
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,drawFbo);GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,readFbo);GL11.glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            RenderSystem.enableDepthTest();RenderSystem.depthMask(true);RenderSystem.disableCull();RenderSystem.disableBlend();RenderSystem.setShader(()->shader);
            shader.safeGetUniform("ScreenSize").set((float)mc.getMainRenderTarget().width,(float)mc.getMainRenderTarget().height);
            shader.safeGetUniform("Time").set((System.nanoTime()%120_000_000_000L)/1_000_000_000f);
            for(var be:visible){boolean show=ready&&be==nearest;float radius=2.0F;boolean inside=camera.distanceToSqr(Vec3.atCenterOf(be.getBlockPos()))<radius*radius;shader.safeGetUniform("HasView").set(show?1f:0f);shader.safeGetUniform("CameraInside").set(inside?1f:0f);shader.setSampler("RemoteScene",show?view.getColorTextureId():mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId());drawSphere(event,be,camera);}
        }finally{
            VertexBuffer.unbind();GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,drawFbo);GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,readFbo);GL11.glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);RenderSystem.setProjectionMatrix(projection,sorting);RenderSystem.setShader(()->oldShader);RenderSystem.depthMask(mask);
            if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
            RenderSystem.setShaderTexture(0,texture0);RenderSystem.setShaderTexture(2,texture2);for(int i=0;i<3;i++){RenderSystem.activeTexture(GL13.GL_TEXTURE0+i);com.mojang.blaze3d.platform.GlStateManager._bindTexture(bindings[i]);}RenderSystem.activeTexture(oldActive);com.mojang.blaze3d.platform.GlStateManager._bindTexture(oldBinding);com.mojang.blaze3d.platform.GlStateManager._blendFuncSeparate(blendSrc,blendDst,alphaSrc,alphaDst);
        }
        if(dev.oriontech.neoforge.pipe.PipeBlock.isWrench(mc.player.getMainHandItem())||dev.oriontech.neoforge.pipe.PipeBlock.isWrench(mc.player.getOffhandItem()))WormholeOverlay.draw(event,visible);
    }
    private static void drawRemote(RenderLevelStageEvent event,WormholeBlockEntity be,Vec3 camera){
        var mc=Minecraft.getInstance();int width=512,height=Math.max(128,Math.round(512f*mc.getMainRenderTarget().height/mc.getMainRenderTarget().width));
        if(view==null)view=new TextureTarget(width,height,true,Minecraft.ON_OSX);else if(view.width!=width||view.height!=height)view.resize(width,height,Minecraft.ON_OSX);
        int sky=scene.data.sky();view.setClearColor(((sky>>16)&255)/255f,((sky>>8)&255)/255f,(sky&255)/255f,1);view.clear(Minecraft.ON_OSX);view.bindWrite(true);
        RenderSystem.enableDepthTest();RenderSystem.depthMask(true);RenderSystem.disableCull();RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(0,TextureAtlas.LOCATION_BLOCKS);mc.gameRenderer.lightTexture().turnOnLightLayer();
        var sourceCenter=Vec3.atCenterOf(be.getBlockPos()).subtract(camera);float angle=(float)Math.toRadians(be.peer().front().toYRot()-be.end().front().toYRot());
        var matrix=new Matrix4f(event.getModelViewMatrix()).translate((float)sourceCenter.x,(float)sourceCenter.y,(float)sourceCenter.z).rotateY(angle);
        for(int i=0;i<scene.meshes.size();i++){var mesh=scene.meshes.get(i);if(mesh==null)continue;
            if(i==3){RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.depthMask(false);}
            mesh.bind();mesh.drawWithShader(matrix,event.getProjectionMatrix(),GameRenderer.getRendertypeCutoutShader());
        }
        VertexBuffer.unbind();mc.gameRenderer.lightTexture().turnOffLightLayer();
    }
    private static void drawSphere(RenderLevelStageEvent event,WormholeBlockEntity be,Vec3 camera){
        var center=Vec3.atCenterOf(be.getBlockPos()).subtract(camera);float radius=2.0F;var builder=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR_NORMAL);
        double distance=be.getBlockPos().distToCenterSqr(camera);int rings=distance<24*24?16:distance<64*64?10:6,slices=rings*2;
        for(int y=0;y<rings;y++)for(int x=0;x<slices;x++){
            sphereVertex(builder,center,radius,x,y,rings,slices);
            sphereVertex(builder,center,radius,x+1,y,rings,slices);
            sphereVertex(builder,center,radius,x+1,y+1,rings,slices);
            sphereVertex(builder,center,radius,x,y+1,rings,slices);
        }
        // 월드 이벤트의 행렬과 셰이더 전역 행렬을 혼용하지 않는다.
        var modelView=RenderSystem.getModelViewStack();modelView.pushMatrix();modelView.set(event.getModelViewMatrix());RenderSystem.applyModelViewMatrix();
        try{BufferUploader.drawWithShader(builder.buildOrThrow());}finally{modelView.popMatrix();RenderSystem.applyModelViewMatrix();}
    }
    private static void sphereVertex(BufferBuilder builder,Vec3 center,float radius,int x,int y,int rings,int slices){
        double latitude=-Math.PI/2+y*Math.PI/rings,longitude=x*Math.PI*2/slices;float nx=(float)(Math.cos(latitude)*Math.cos(longitude)),ny=(float)Math.sin(latitude),nz=(float)(Math.cos(latitude)*Math.sin(longitude));
        builder.addVertex((float)center.x+radius*nx,(float)center.y+radius*ny,(float)center.z+radius*nz).setColor(255,255,255,255).setNormal(nx,ny,nz);
    }
    private WormholeClient(){}
}
