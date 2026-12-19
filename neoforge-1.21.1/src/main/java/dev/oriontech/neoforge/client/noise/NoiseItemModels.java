package dev.oriontech.neoforge.client.noise;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.resources.model.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.event.ModelEvent;
import java.util.*;

/** 기존 UV/알파/명암·깊이를 그대로 유지하고 렌더 타입만 교체한다. */
public final class NoiseItemModels {
    private static final Map<ResourceLocation,String> PROFILES=new LinkedHashMap<>();
    static {for(String form:List.of("ingot","plate","foil","dust","ring","rotor","rod","block","frame"))register(ResourceLocation.parse("orionstech:magmatter_"+form),"magmatter");}
    public static void register(ResourceLocation item,String profile){PROFILES.put(item,profile);}
    public static void bake(ModelEvent.ModifyBakingResult event){
        PROFILES.forEach((id,profile)->event.getModels().computeIfPresent(new ModelResourceLocation(id,"inventory"),(key,model)->new NoiseModel(model,profile)));
    }
    private static final class NoiseModel extends BakedModelWrapper<BakedModel> {
        private final String profile;
        NoiseModel(BakedModel original,String profile){super(original);this.profile=profile;}
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack poses,boolean leftHand){originalModel.applyTransform(context,poses,leftHand);return this;}
        @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){return List.of(this);}
        @Override public List<RenderType> getRenderTypes(ItemStack stack,boolean fabulous){return List.of(ScreenNoise.type(profile));}
    }
    private NoiseItemModels(){}
}

