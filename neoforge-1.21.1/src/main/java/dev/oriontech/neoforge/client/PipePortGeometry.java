package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oriontech.neoforge.mixin.WirePortOverlayAccess;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.QuadTransformers;
import net.neoforged.neoforge.client.model.geometry.*;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import java.util.function.Function;

/** GE 막을 모델 로드 때 한 번만 구워 다른 반투명 블록과 같은 정렬 단계에서 그린다. */
public record PipePortGeometry(Direction face, float radius, int rgb) implements IUnbakedGeometry<PipePortGeometry> {
    public static void register(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.parse("orionstech:pipe_port"), (IGeometryLoader<PipePortGeometry>)(json, context) ->
                new PipePortGeometry(Direction.byName(json.get("face").getAsString()),
                        json.get("pixels").getAsInt()/32F, json.get("export").getAsBoolean()?0xFF6666:0x66FF66));
    }

    @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
            Function<Material,TextureAtlasSprite> textures, ModelState state, ItemOverrides overrides) {
        var sprite=textures.apply(context.getMaterial("marker"));
        var model=new SimpleBakedModel.Builder(false,false,false,context.getTransforms(),overrides).particle(sprite);
        var sink=new QuadBakingVertexConsumer() {
            private int vertices;
            @Override public VertexConsumer setColor(int red,int green,int blue,int alpha) {
                super.setColor(red,green,blue,alpha);
                setUv(sprite.getU(.5F),sprite.getV(.5F));
                if(++vertices==4) {
                    vertices=0;
                    var data=bakeQuad().getVertices();
                    var quad=new BakedQuad(data,-1,FaceBakery.calculateFacing(data),sprite,false,false);
                    QuadTransformers.settingEmissivity(15).processInPlace(quad);
                    model.addUnculledFace(quad);
                }
                return this;
            }
        };
        WirePortOverlayAccess.orionstech$drawPort(new PoseStack().last(),sink,face,radius,rgb);
        return model.build(context.getRenderType(ResourceLocation.withDefaultNamespace("translucent")));
    }
}
