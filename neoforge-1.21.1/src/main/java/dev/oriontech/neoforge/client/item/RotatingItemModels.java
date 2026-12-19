package dev.oriontech.neoforge.client.item;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.joml.Quaternionf;
import java.util.*;
import java.util.function.LongSupplier;

/** item/generated 모델의 두께/틴트/버퍼를 유지하며 변환만 추가하는 공용 등록부. */
public final class RotatingItemModels {
    private static final long START = System.nanoTime();
    private static final ItemSpin Q_BALL = new ItemSpin(4_000_000_000L, .3F, .5F, .2F, .65F * 1.5F, 1.5F);
    private static final Map<ResourceLocation, ItemSpin> PROFILES = new LinkedHashMap<>();
    static {
        for (String form : List.of("ingot", "plate", "foil", "dust", "ring", "rotor", "rod"))
            register(ResourceLocation.fromNamespaceAndPath("orionstech", "q_ball_"+form), Q_BALL);
        register(ResourceLocation.parse("orionstech:q_ball_block"),new ItemSpin(4_000_000_000L,.3F,.5F,.2F,.9F,1F,false));
    }
    private RotatingItemModels() {}
    /** 모델 리로드 전에 클라이언트 초기화에서 등록한다. 기본 모델은 중앙 기준 item/generated를 사용한다. */
    public static void register(ResourceLocation item, ItemSpin profile) { PROFILES.put(Objects.requireNonNull(item), Objects.requireNonNull(profile)); }
    public static boolean contains(ItemStack stack) { return PROFILES.containsKey(BuiltInRegistries.ITEM.getKey(stack.getItem())); }
    public static boolean rotatesGround(ItemStack stack) {
        var profile=PROFILES.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));return profile!=null&&profile.rotateGround();
    }
    /** Display bounds only; the existing special model remains responsible for its own rotation. */
    public static float groundScale(ItemStack stack) {
        var profile=PROFILES.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        return profile==null||!profile.rotateGround()?1F:profile.groundScale();
    }
    public static void bake(ModelEvent.ModifyBakingResult event) {
        PROFILES.forEach((id, profile) -> event.getModels().computeIfPresent(new ModelResourceLocation(id, "inventory"),
                (key, model) -> new SpinningModel(model, profile)));
    }
    public static final class SpinningModel extends BakedModelWrapper<BakedModel> {
        private final ItemSpin profile;
        private final LongSupplier elapsed;
        public SpinningModel(BakedModel model, ItemSpin profile) { this(model, profile, () -> System.nanoTime()-START); }
        public SpinningModel(BakedModel model, ItemSpin profile, LongSupplier elapsed) { super(model); this.profile = profile; this.elapsed = elapsed; }
        @Override public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean leftHand) {
            BakedModel transformed = originalModel.applyTransform(context, poses, leftHand);
            if (context != ItemDisplayContext.GUI && context != ItemDisplayContext.GROUND) return transformed;
            if (context == ItemDisplayContext.GROUND && !profile.rotateGround()) return transformed;
            float scale = context == ItemDisplayContext.GUI ? profile.guiScale() : profile.groundScale();
            poses.scale(scale, scale, scale);
            poses.mulPose(new Quaternionf().rotationAxis(profile.radians(elapsed.getAsLong()), profile.axisX(), profile.axisY(), profile.axisZ()));
            return this;
        }
        @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) { return List.of(this); }
    }
}

