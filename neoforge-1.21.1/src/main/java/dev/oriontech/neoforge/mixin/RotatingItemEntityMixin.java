package dev.oriontech.neoforge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.neoforge.client.item.RotatingItemModels;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** 지정 재료만 바닐라 Y축 회전을 생략한다. 낙하·떠오름·스택 수·그림자는 기본 경로다. */
@Mixin(ItemEntityRenderer.class)
public abstract class RotatingItemEntityMixin {
    @Redirect(method="render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V"),remap=false)
    private void orionstech$skipVanillaSpin(PoseStack pose, Quaternionf rotation, ItemEntity entity, float yaw,
                                           float partial, PoseStack parent, MultiBufferSource buffers, int light) {
        if (!RotatingItemModels.rotatesGround(entity.getItem())) pose.mulPose(rotation);
    }
}
