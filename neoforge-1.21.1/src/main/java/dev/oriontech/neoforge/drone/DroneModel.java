package dev.oriontech.neoforge.drone;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

/** Blockbench drone and flight clip. The controller supplies the animation clock. */
public final class DroneModel extends HierarchicalModel<Entity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.parse("orionstech:drone"), "main");
    private static final String[] ROTORS = {"rotor1", "rotor2", "rotor3", "rotor4"};
    private static final AnimationDefinition FLIGHT = flight();
    private static final float RAMP_TICKS = 20;
    private final ModelPart root;
    private final Vector3f scratch = new Vector3f();

    DroneModel(ModelPart root) { this.root = root; }
    @Override public ModelPart root() { return root; }
    @Override public void setupAnim(Entity entity, float swing, float amount, float age, float yaw, float pitch) {}

    private static AnimationDefinition flight() {
        var clip = AnimationDefinition.Builder.withLength(0.25F).looping();
        for (String rotor : ROTORS) {
            clip.addAnimation(rotor, new AnimationChannel(AnimationChannel.Targets.ROTATION,
                    new Keyframe(0, KeyframeAnimations.degreeVec(0, 0, 0), AnimationChannel.Interpolations.LINEAR),
                    new Keyframe(0.25F, KeyframeAnimations.degreeVec(0, 360, 0), AnimationChannel.Interpolations.LINEAR)));
        }
        return clip.build();
    }

    // Integral of smoothstep speed from standstill to the clip's native 4 revolutions/s.
    private static float spinTime(float ticks) {
        if (ticks >= RAMP_TICKS) return ticks - RAMP_TICKS * 0.5F;
        float u = ticks / RAMP_TICKS;
        return RAMP_TICKS * u * u * u * (1 - 0.5F * u);
    }

    void poseRotors(float elapsed, int duration, boolean landing) {
        // The same baked model renders both pads. Never carry a previous drone's pose over.
        for (String rotor : ROTORS) root.getChild(rotor).resetPose();
        if (duration <= 0) return;
        float time = landing ? spinTime(duration) - spinTime(duration - elapsed) : spinTime(elapsed);
        KeyframeAnimations.animate(this, FLIGHT, Math.round(time * 50), 1, scratch);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("rotor1", CubeListBuilder.create()
                .texOffs(28, 46).addBox(-1.0F, -0.5F, -3.0F, 2.0F, 1.0F, 6.0F),
                PartPose.offset(11.0F, 13.5F, -5.0F));

        root.addOrReplaceChild("rotor2", CubeListBuilder.create()
                .texOffs(44, 29).addBox(-3.0F, -0.5F, -1.0F, 6.0F, 1.0F, 2.0F),
                PartPose.offset(-11.0F, 13.5F, -5.0F));

        root.addOrReplaceChild("rotor3", CubeListBuilder.create()
                .texOffs(44, 46).addBox(-3.0F, -0.5F, -1.0F, 6.0F, 1.0F, 2.0F),
                PartPose.offset(11.0F, 13.5F, 5.0F));

        root.addOrReplaceChild("rotor4", CubeListBuilder.create()
                .texOffs(44, 22).addBox(-1.0F, -0.5F, -3.0F, 2.0F, 1.0F, 6.0F),
                PartPose.offset(-11.0F, 13.5F, 5.0F));

        root.addOrReplaceChild("box", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-5.0F, 3.0F, 3.0F, 10.0F, 2.0F, 8.0F),
                PartPose.offset(0.0F, 17.0F, -7.0F));

        root.addOrReplaceChild("bb_main", CubeListBuilder.create()
                .texOffs(36, 32).addBox(-6.0F, -2.0F, -6.0F, 2.0F, 2.0F, 12.0F)
                .texOffs(56, 0).addBox(-6.0F, -5.0F, 4.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(56, 5).addBox(-6.0F, -5.0F, -6.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(0, 0).addBox(-7.0F, -10.0F, -7.0F, 14.0F, 5.0F, 14.0F)
                .texOffs(44, 49).addBox(-12.0F, -9.0F, 4.0F, 5.0F, 2.0F, 2.0F)
                .texOffs(56, 10).addBox(4.0F, -5.0F, -6.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(0, 42).addBox(4.0F, -2.0F, -6.0F, 2.0F, 2.0F, 12.0F)
                .texOffs(14, 56).addBox(4.0F, -5.0F, 4.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(28, 53).addBox(-12.0F, -9.0F, -6.0F, 5.0F, 2.0F, 2.0F)
                .texOffs(42, 53).addBox(7.0F, -9.0F, -6.0F, 5.0F, 2.0F, 2.0F)
                .texOffs(0, 56).addBox(7.0F, -9.0F, 4.0F, 5.0F, 2.0F, 2.0F)
                .texOffs(28, 42).addBox(-11.5F, -12.0F, 4.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(32, 42).addBox(-11.5F, -12.0F, -5.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(56, 15).addBox(10.5F, -12.0F, -5.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(22, 56).addBox(10.5F, -12.0F, 4.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(0, 19).addBox(-5.0F, -11.0F, -6.0F, 10.0F, 1.0F, 12.0F)
                .texOffs(44, 19).addBox(-5.0F, -9.0F, -8.0F, 10.0F, 2.0F, 1.0F),
                PartPose.offset(0.0F, 24.0F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }
}
