package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.oriontech.neoforge.bubble.VoidBubbleBlockEntity;
import dev.oriontech.neoforge.registry.ModBubbles;
import dev.oriontech.neoforge.registry.ModS7Core;
import dev.oriontech.neoforge.voidstorage.VoidStorage;
import dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorage;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.oriontech.neoforge.registry.ModWormholes;
import dev.oriontech.neoforge.wormhole.WormholeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.joml.*;
import java.lang.Math;
import org.lwjgl.opengl.*;
import java.io.IOException;
import java.util.*;

/** 별도 물체 아이콘 없이 현재 화면 배경을 굴절시키는 한 장짜리 임시 렌즈. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class VoidBubbleDistortion {
    private static final float EMI_ICON_RADIUS = 10F;
    private static boolean drawingEmiIcon;
    private record LensKey(int x,int y,int radius,int innerRadius,boolean wormhole){}
    private record Lens(float x,float y,float radius,boolean wormhole,float innerRadius,
                        boolean depthTest,float centerDepth,float worldRadius,float nearPlane,float farPlane,boolean slotIcon) {
        private Lens(float x,float y,float radius,boolean wormhole) {
            this(x,y,radius,wormhole,0F,false,0F,0F,.05F,1024F,false);
        }
    }
    private static ShaderInstance shader;
    private static TextureTarget scene;
    private static final List<Lens> GUI_LENSES=new ArrayList<>();
    private record StoredLens(Vec3 center,float radius,boolean wormhole){}
    private static final List<StoredLens> STORED_LENSES=new ArrayList<>();
    @SubscribeEvent public static void frameStart(RenderFrameEvent.Pre event){STORED_LENSES.clear();}
    /** These items have empty baked models: retain their normal screen-space effect in display blocks. */
    public static void storedItem(net.minecraft.world.item.ItemStack stack,Vec3 center,float radius){
        if(STORED_LENSES.size()>=64)return;
        boolean wormhole=stack.is(ModWormholes.ITEM.get());
        if(wormhole||stack.is(ModBubbles.BUBBLE_ITEM.get()))STORED_LENSES.add(new StoredLens(center,radius,wormhole));
        else if(isFramedBubble(stack))
            STORED_LENSES.add(new StoredLens(center,radius*.38F,false));
    }
    private VoidBubbleDistortion(){}
    public static void withEmiIcon(Runnable draw) {
        boolean previous = drawingEmiIcon;
        drawingEmiIcon = true;
        try {
            draw.run();
        } finally {
            drawingEmiIcon = previous;
        }
    }
    public static void shaders(RegisterShadersEvent event)throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.parse("orionstech:void_distortion"),
                DefaultVertexFormat.POSITION_TEX_COLOR),loaded->shader=loaded);
    }
    public static void guiItem(net.minecraft.client.gui.GuiGraphics graphics,int x,int y) {
        guiItem(graphics,x,y,false);
    }
    public static void guiWormholeItem(net.minecraft.client.gui.GuiGraphics graphics,int x,int y) {
        guiItem(graphics,x,y,true);
    }
    private static void guiItem(net.minecraft.client.gui.GuiGraphics graphics,int x,int y,boolean wormhole) {
        if(GUI_LENSES.size()>=256)return;
        Vector4f center=graphics.pose().last().pose().transform(new Vector4f(x+8,y+8,0,1));
        GUI_LENSES.add(drawingEmiIcon
                ? new Lens(center.x,center.y,EMI_ICON_RADIUS,wormhole,0F,false,0F,0F,.05F,1024F,true)
                : new Lens(center.x,center.y,29,wormhole));
    }
    @SubscribeEvent public static void screenStart(ScreenEvent.Render.Pre event){GUI_LENSES.clear();}
    @SubscribeEvent public static void hudStart(RenderGuiEvent.Pre event){GUI_LENSES.clear();}
    @SubscribeEvent public static void screen(ScreenEvent.Render.Post event) {
        List<Lens> lenses=new ArrayList<>(GUI_LENSES);GUI_LENSES.clear();
        if(event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            for(var slot:screen.getMenu().slots)if(slot.isActive()){
                if(slot.getItem().is(ModBubbles.BUBBLE_ITEM.get()))lenses.add(new Lens(screen.getGuiLeft()+slot.x+8,screen.getGuiTop()+slot.y+8,29,false));
            else if(slot.getItem().is(ModWormholes.ITEM.get()))lenses.add(new Lens(screen.getGuiLeft()+slot.x+8,screen.getGuiTop()+slot.y+8,24,true));
            else if(isFramedBubble(slot.getItem()))lenses.add(new Lens(screen.getGuiLeft()+slot.x+8,screen.getGuiTop()+slot.y+8,5,false));
            }
            if(screen.getMenu().getCarried().is(ModBubbles.BUBBLE_ITEM.get()))lenses.add(new Lens(event.getMouseX(),event.getMouseY(),29,false));
            else if(screen.getMenu().getCarried().is(ModWormholes.ITEM.get()))lenses.add(new Lens(event.getMouseX(),event.getMouseY(),24,true));
            else if(isFramedBubble(screen.getMenu().getCarried()))lenses.add(new Lens(event.getMouseX(),event.getMouseY(),5,false));
        }
        if(lenses.isEmpty())return;
        event.getGuiGraphics().flush();draw(lenses);
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        Minecraft mc=Minecraft.getInstance();if(mc.screen!=null||mc.player==null)return;
        List<Lens> lenses=new ArrayList<>(GUI_LENSES);GUI_LENSES.clear();
        for(int i=0;i<9;i++){
            var stack=mc.player.getInventory().getItem(i);float x=mc.getWindow().getGuiScaledWidth()/2F-90+i*20+10,y=mc.getWindow().getGuiScaledHeight()-13;
            if(stack.is(ModBubbles.BUBBLE_ITEM.get()))lenses.add(new Lens(x,y,25,false));
            else if(stack.is(ModWormholes.ITEM.get()))lenses.add(new Lens(x,y,21,true));
            else if(isFramedBubble(stack))lenses.add(new Lens(x,y,5,false));
        }
        if(!lenses.isEmpty()){event.getGuiGraphics().flush();draw(lenses);}
    }
    @SubscribeEvent public static void world(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        Minecraft mc=Minecraft.getInstance();if(mc.level==null)return;
        List<Lens> lenses=new ArrayList<>();
        Matrix4f projection=new Matrix4f(event.getProjectionMatrix());
        Matrix4f modelView=new Matrix4f(event.getModelViewMatrix());
        Matrix4f transform=new Matrix4f(projection).mul(modelView);
        Vec3 camera=event.getCamera().getPosition();
        Vector3f right=event.getCamera().rotation().transform(new Vector3f(.5F,0,0));
        float near=nearPlane(projection),far=farPlane(projection);
        for(var wormhole:WormholeBlockEntity.clientInstances()) {
            var end=wormhole.end();
            if(end==null||wormhole.isRemoved()||wormhole.getLevel()!=mc.level)continue;
            float holeRadius=2.0F;
            float influenceRadius=holeRadius*3F;
            BlockPos pos=wormhole.getBlockPos();Vec3 center=Vec3.atCenterOf(pos);
            if(center.distanceToSqr(camera)>128*128||!event.getFrustum().isVisible(new AABB(pos).inflate(influenceRadius)))continue;
            BlockHitResult hit=mc.level.clip(new ClipContext(camera,center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
            if(hit.getType()!=HitResult.Type.MISS&&!hit.getBlockPos().equals(pos))continue;
            Vector3f relative=new Vector3f((float)(center.x-camera.x),(float)(center.y-camera.y),(float)(center.z-camera.z));
            float centerDepth=-modelView.transformPosition(new Vector3f(relative)).z;
            addWorldWormhole(lenses,transform,new Vec3(relative.x,relative.y,relative.z),right,holeRadius,influenceRadius,centerDepth,near,far);
            if(lenses.size()>=64)break;
        }
        if(lenses.size()<64)
        for(var bubble:VoidBubbleBlockEntity.clientInstances()) {
            if(bubble.isRemoved()||bubble.getLevel()!=mc.level)continue;
            BlockPos pos=bubble.getBlockPos();Vec3 center=Vec3.atCenterOf(pos);
            if(center.distanceToSqr(camera)>128*128||!event.getFrustum().isVisible(new AABB(pos)))continue;
            BlockHitResult hit=mc.level.clip(new ClipContext(camera,center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
            if(hit.getType()!=HitResult.Type.MISS&&!hit.getBlockPos().equals(pos))continue;
            addProjected(lenses,transform,center.subtract(camera),right,false);
            if(lenses.size()>=64)break;
        }
        if(lenses.size()<64)for(var entity:mc.level.entitiesForRendering()) {
            if(entity instanceof ItemEntity item&&entity.distanceToSqr(camera)<128*128){
                if(item.getItem().is(ModBubbles.BUBBLE_ITEM.get())&&entity.distanceToSqr(camera)<64*64)addProjected(lenses,transform,entity.position().add(0,.15,0).subtract(camera),new Vector3f(right).mul(.6F),false);
                else if(item.getItem().is(ModWormholes.ITEM.get()))addProjected(lenses,transform,entity.position().add(0,.15,0).subtract(camera),new Vector3f(right).mul(.6F),true);
            }
            if(lenses.size()>=64)break;
        }
        addCoreLenses(lenses,VoidStorage.Entity.clientInstances(),event,mc,camera,transform,right);
        addCoreLenses(lenses,VoidFluidStorage.Entity.clientInstances(),event,mc,camera,transform,right);
        addCoreLenses(lenses,ModS7Core.CoreEntity.clientInstances(),event,mc,camera,transform,right);
        for(var stored:STORED_LENSES){
            if(lenses.size()>=64)break;
            Vec3 relative=stored.center.subtract(camera);
            float depth=-modelView.transformPosition(new Vector3f((float)relative.x,(float)relative.y,(float)relative.z)).z;
            addProjected(lenses,transform,relative,new Vector3f(right).mul(stored.radius/.5F),stored.wormhole,
                    true,depth,stored.radius,near,far);
        }
        draw(lenses);
    }
    private static boolean isFramedBubble(ItemStack stack) {
        return stack.is(VoidStorage.ITEM.get()) || stack.is(VoidFluidStorage.ITEM.get()) || stack.is(ModS7Core.ITEM.get());
    }
    private static void addCoreLenses(List<Lens> lenses,Iterable<? extends BlockEntity> cores,RenderLevelStageEvent event,
                                      Minecraft mc,Vec3 camera,Matrix4f transform,Vector3f right) {
        for(var storage:cores){
            if(lenses.size()>=64)break;
            if(storage.isRemoved()||storage.getLevel()!=mc.level)continue;
            var pos=storage.getBlockPos();var center=Vec3.atCenterOf(pos);
            if(center.distanceToSqr(camera)>128*128||!event.getFrustum().isVisible(new AABB(pos)))continue;
            var hit=mc.level.clip(new ClipContext(camera,center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
            if(hit.getType()!=HitResult.Type.MISS&&!hit.getBlockPos().equals(pos))continue;
            addProjected(lenses,transform,center.subtract(camera),new Vector3f(right).mul(.62F),false);
        }
    }
    private static void addProjected(List<Lens> result,Matrix4f transform,Vec3 point,Vector3f right,boolean wormhole) {
        addProjected(result,transform,point,right,wormhole,false,0,0,.05F,1024F);
    }
    private static void addProjected(List<Lens> result,Matrix4f transform,Vec3 point,Vector3f right,boolean wormhole,
                                     boolean depthTest,float centerDepth,float worldRadius,float near,float far) {
        Minecraft mc=Minecraft.getInstance();int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
        Vector4f p=transform.transform(new Vector4f((float)point.x,(float)point.y,(float)point.z,1));
        Vector4f edge=transform.transform(new Vector4f((float)point.x+right.x,(float)point.y+right.y,(float)point.z+right.z,1));
        if(p.w<=.01F||edge.w<=.01F)return;
        float x=(p.x/p.w+1)*w*.5F,y=(1-p.y/p.w)*h*.5F;
        float r=Math.abs(edge.x/edge.w-p.x/p.w)*w*.5F;
        if(r<1||x+r<0||x-r>w||y+r<0||y-r>h)return;
        result.add(new Lens(x,y,Math.min(r,Math.max(w,h)),wormhole,0,depthTest,centerDepth,worldRadius,near,far,false));
    }
    private static void addWorldWormhole(List<Lens> result,Matrix4f transform,Vec3 point,Vector3f right,
                                         float holeRadius,float influenceRadius,float centerDepth,float near,float far) {
        Minecraft mc=Minecraft.getInstance();int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
        Vector4f p=transform.transform(new Vector4f((float)point.x,(float)point.y,(float)point.z,1));
        if(p.w<=.01F||centerDepth<=0)return;
        Vector4f outer=transform.transform(new Vector4f((float)point.x+right.x*(influenceRadius/.5F),
                (float)point.y+right.y*(influenceRadius/.5F),(float)point.z+right.z*(influenceRadius/.5F),1));
        Vector4f inner=transform.transform(new Vector4f((float)point.x+right.x*(holeRadius/.5F),
                (float)point.y+right.y*(holeRadius/.5F),(float)point.z+right.z*(holeRadius/.5F),1));
        if(outer.w<=.01F||inner.w<=.01F)return;
        float x=(p.x/p.w+1)*w*.5F,y=(1-p.y/p.w)*h*.5F;
        float radius=Math.abs(outer.x/outer.w-p.x/p.w)*w*.5F;
        float innerRadius=Math.abs(inner.x/inner.w-p.x/p.w)*w*.5F;
        if(radius<1||x+radius<0||x-radius>w||y+radius<0||y-radius>h)return;
        result.add(new Lens(x,y,Math.min(radius,Math.max(w,h)),true,
                Math.min(.95F,innerRadius/Math.max(radius,.001F)),true,centerDepth,influenceRadius,near,far,false));
    }
    private static float nearPlane(Matrix4f projection) {
        float denominator=projection.m22()-1F;
        return Math.max(.001F,Math.abs(projection.m32()/denominator));
    }
    private static float farPlane(Matrix4f projection) {
        float denominator=projection.m22()+1F;
        if(Math.abs(denominator)<1.0E-6F)return 100000F;
        return Math.max(nearPlane(projection)+.001F,Math.abs(projection.m32()/denominator));
    }
    private static void draw(List<Lens> lenses) {
        if(lenses.isEmpty()||shader==null)return;
        Minecraft mc=Minecraft.getInstance();RenderTarget main=mc.getMainRenderTarget();
        if(scene==null)scene=new TextureTarget(main.width,main.height,true,Minecraft.ON_OSX);
        else if(scene.width!=main.width||scene.height!=main.height)scene.resize(main.width,main.height,Minecraft.ON_OSX);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,main.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,scene.frameBufferId);
        boolean depthNeeded=lenses.stream().anyMatch(Lens::depthTest);
        int copyMask=GL11.GL_COLOR_BUFFER_BIT|(depthNeeded?GL11.GL_DEPTH_BUFFER_BIT:0);
        GL30.glBlitFramebuffer(0,0,main.width,main.height,0,0,scene.width,scene.height,copyMask,GL11.GL_NEAREST);
        main.bindWrite(false);
        int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
        Matrix4f projection=new Matrix4f(RenderSystem.getProjectionMatrix());var sorting=RenderSystem.getVertexSorting();
        ShaderInstance previous=RenderSystem.getShader();
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),blend=GL11.glIsEnabled(GL11.GL_BLEND),cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean depthMask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int blendSrc=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),blendDst=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int blendAlphaSrc=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),blendAlphaDst=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        var modelView=RenderSystem.getModelViewStack();modelView.pushMatrix();
        try {
            modelView.identity().translate(0,0,-11000);RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0,w,h,0,1000,21000),VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.disableDepthTest();RenderSystem.depthMask(false);RenderSystem.disableCull();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(()->shader);shader.setSampler("Scene",scene.getColorTextureId());
            shader.setSampler("SceneDepth",scene.getDepthTextureId());
            shader.safeGetUniform("Time").set((System.nanoTime()%120_000_000_000L)/1_000_000_000F);
            Set<LensKey> drawn=new HashSet<>();
            for(Lens lens:lenses) {
                LensKey key=new LensKey(Math.round(lens.x),Math.round(lens.y),Math.round(lens.radius),Math.round(lens.innerRadius*1000F),lens.wormhole);
                if(!drawn.add(key))continue;
                shader.safeGetUniform("Center").set(lens.x/w,1-lens.y/h);
                shader.safeGetUniform("Radius").set(lens.radius/w,lens.radius/h);
                shader.safeGetUniform("Wormhole").set(lens.wormhole?1F:0F);
                shader.safeGetUniform("SlotIcon").set(lens.slotIcon?1F:0F);
                shader.safeGetUniform("InnerRadius").set(lens.innerRadius);
                shader.safeGetUniform("DepthTest").set(lens.depthTest?1F:0F);
                shader.safeGetUniform("CenterDepth").set(lens.centerDepth);
                shader.safeGetUniform("WorldRadius").set(lens.worldRadius);
                shader.safeGetUniform("NearPlane").set(lens.nearPlane);
                shader.safeGetUniform("FarPlane").set(lens.farPlane);
                float x0=Math.max(0,lens.x-lens.radius),x1=Math.min(w,lens.x+lens.radius);
                float y0=Math.max(0,lens.y-lens.radius),y1=Math.min(h,lens.y+lens.radius);
                if(x0>=x1||y0>=y1)continue;
                BufferBuilder buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                buffer.addVertex(x0,y0,0).setUv(x0/w,1-y0/h).setColor(-1);
                buffer.addVertex(x0,y1,0).setUv(x0/w,1-y1/h).setColor(-1);
                buffer.addVertex(x1,y1,0).setUv(x1/w,1-y1/h).setColor(-1);
                buffer.addVertex(x1,y0,0).setUv(x1/w,1-y0/h).setColor(-1);
                BufferUploader.drawWithShader(buffer.buildOrThrow());
            }
        } finally {
            modelView.popMatrix();RenderSystem.applyModelViewMatrix();RenderSystem.setProjectionMatrix(projection,sorting);
            RenderSystem.setShader(()->previous);RenderSystem.depthMask(depthMask);
            com.mojang.blaze3d.platform.GlStateManager._blendFuncSeparate(blendSrc,blendDst,blendAlphaSrc,blendAlphaDst);
            if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
            if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
        }
    }
}

