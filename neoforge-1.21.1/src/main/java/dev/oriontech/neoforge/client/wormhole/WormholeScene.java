package dev.oriontech.neoforge.client.wormhole;

import com.mojang.blaze3d.vertex.*;
import dev.oriontech.neoforge.wormhole.WormholeView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import java.util.*;

/** 원격 지형 스냅샷의 공유 GPU 메시. 카메라 이동마다 월드를 다시 굽지 않는다. */
final class WormholeScene implements BlockAndTintGetter,AutoCloseable {
    final WormholeView.Scene data;
    final List<VertexBuffer> meshes=new ArrayList<>();
    WormholeScene(WormholeView.Scene data){this.data=data;build();}
    boolean matches(WormholeView.Scene next){return Objects.equals(data.peer(),next.peer())&&Arrays.equals(data.blocks(),next.blocks())&&Arrays.equals(data.lights(),next.lights())&&data.grass()==next.grass()&&data.foliage()==next.foliage()&&data.water()==next.water();}
    private int index(BlockPos pos){var c=data.peer().address().center();int x=pos.getX()-c.getX()+WormholeView.RADIUS,y=pos.getY()-c.getY()+WormholeView.RADIUS,z=pos.getZ()-c.getZ()+WormholeView.RADIUS;return x<0||y<0||z<0||x>=WormholeView.SIDE||y>=WormholeView.SIDE||z>=WormholeView.SIDE?-1:(y*WormholeView.SIDE+z)*WormholeView.SIDE+x;}
    @Override public BlockState getBlockState(BlockPos pos){int i=index(pos);return i<0?Blocks.AIR.defaultBlockState():Block.stateById(data.blocks()[i]);}
    @Override public FluidState getFluidState(BlockPos pos){return getBlockState(pos).getFluidState();}
    @Override public BlockEntity getBlockEntity(BlockPos pos){return null;}
    @Override public int getHeight(){return WormholeView.SIDE;}
    @Override public int getMinBuildHeight(){return data.peer().address().center().getY()-WormholeView.RADIUS;}
    @Override public float getShade(Direction d,boolean shade){return !shade?1:switch(d){case DOWN->.5f;case UP->1;case NORTH,SOUTH->.8f;default->.6f;};}
    @Override public LevelLightEngine getLightEngine(){return Minecraft.getInstance().level.getLightEngine();}
    @Override public int getBrightness(LightLayer layer,BlockPos pos){int i=index(pos);return i<0?15:layer==LightLayer.SKY?(data.lights()[i]>>>4)&15:data.lights()[i]&15;}
    @Override public int getRawBrightness(BlockPos pos,int darken){return Math.max(getBrightness(LightLayer.SKY,pos)-darken,getBrightness(LightLayer.BLOCK,pos));}
    @Override public int getBlockTint(BlockPos pos,ColorResolver resolver){return resolver==BiomeColors.WATER_COLOR_RESOLVER?data.water():resolver==BiomeColors.FOLIAGE_COLOR_RESOLVER?data.foliage():data.grass();}
    private void build(){
        var renderer=Minecraft.getInstance().getBlockRenderer();var random=RandomSource.create(0);var center=data.peer().address().center();var pose=new PoseStack();
        // 한 번의 장면 갱신에만 임시 버퍼를 할당하고 이후 카메라 프레임은 VBO를 재사용한다.
        for(var layer:List.of(RenderType.solid(),RenderType.cutoutMipped(),RenderType.cutout(),RenderType.translucent())){
            var builder=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.BLOCK);
            for(int y=-WormholeView.RADIUS;y<=WormholeView.RADIUS;y++)for(int z=-WormholeView.RADIUS;z<=WormholeView.RADIUS;z++)for(int x=-WormholeView.RADIUS;x<=WormholeView.RADIUS;x++){
                var pos=center.offset(x,y,z);var state=getBlockState(pos);if(state.isAir())continue;
                if(state.getRenderShape()==RenderShape.MODEL&&renderer.getBlockModel(state).getRenderTypes(state,random,ModelData.EMPTY).contains(layer)){
                    pose.pushPose();pose.translate(x-.5,y-.5,z-.5);
                    renderer.renderBatched(state,pos,this,pose,builder,true,random,ModelData.EMPTY,layer);pose.popPose();
                }
                if(layer==RenderType.translucent()&&!state.getFluidState().isEmpty()){
                    float dx=(pos.getX()&~15)-center.getX()-.5f,dy=(pos.getY()&~15)-center.getY()-.5f,dz=(pos.getZ()&~15)-center.getZ()-.5f;
                    renderer.renderLiquid(pos,this,new VertexConsumerWrapper(builder){@Override public VertexConsumer addVertex(float px,float py,float pz){parent.addVertex(px+dx,py+dy,pz+dz);return this;}},state,state.getFluidState());
                }
            }
            var mesh=builder.build();if(mesh==null){meshes.add(null);continue;}var vbo=new VertexBuffer(VertexBuffer.Usage.STATIC);vbo.bind();vbo.upload(mesh);VertexBuffer.unbind();meshes.add(vbo);
        }
    }
    @Override public void close(){for(var mesh:meshes)if(mesh!=null)mesh.close();meshes.clear();}
}
