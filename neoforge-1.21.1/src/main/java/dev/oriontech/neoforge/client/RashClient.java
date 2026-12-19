package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.rash.SurrealRash;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.extensions.common.*;

@EventBusSubscriber(modid="orionstech",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class RashClient {
    @SubscribeEvent public static void bucket(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event){
        event.register(new net.neoforged.neoforge.client.model.DynamicFluidContainerModel.Colors(),SurrealRash.BUCKET.get());
    }
    @SubscribeEvent public static void fluid(RegisterClientExtensionsEvent event){
        event.registerFluidType(new IClientFluidTypeExtensions(){
            @Override public ResourceLocation getStillTexture(){return ResourceLocation.parse("orionstech:block/fluid/molten_metal");}
            @Override public ResourceLocation getFlowingTexture(){return getStillTexture();}
            @Override public int getTintColor(){return 0xFFFFC88A;}
        },SurrealRash.MOLTEN_TYPE.get());
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event){event.enqueueWork(()->{
        ItemBlockRenderTypes.setRenderLayer(SurrealRash.MOLTEN.get(),RenderType.translucent());
        ItemBlockRenderTypes.setRenderLayer(SurrealRash.FLOWING.get(),RenderType.translucent());
    });}
    @SubscribeEvent public static void sky(RegisterDimensionSpecialEffectsEvent event){
        event.register(ResourceLocation.parse("orionstech:surreal_rash"),new DimensionSpecialEffects(Float.NaN,true,DimensionSpecialEffects.SkyType.NORMAL,true,false){
            @Override public Vec3 getBrightnessDependentFogColor(Vec3 color,float brightness){return color;}
            @Override public boolean isFoggyAt(int x,int z){return false;}
        });
    }
}
