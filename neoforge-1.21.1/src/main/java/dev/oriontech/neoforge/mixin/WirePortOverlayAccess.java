package dev.oriontech.neoforge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.gridengineering.client.WirePortOverlayRenderer;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value=WirePortOverlayRenderer.class,remap=false)
public interface WirePortOverlayAccess {
    @Invoker("renderArmLayer")
    static void orionstech$drawPort(PoseStack.Pose pose, VertexConsumer vertices, Direction face, float halfWidth, int color) {
        throw new AssertionError();
    }
}
