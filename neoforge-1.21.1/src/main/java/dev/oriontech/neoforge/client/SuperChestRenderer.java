package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oriontech.neoforge.client.item.RotatingItemModels;
import dev.oriontech.neoforge.superstorage.SuperChestBlockEntity;
import dev.oriontech.neoforge.superstorage.SuperChestBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** A single display copy, rendered through the same model/custom-renderer path as dropped items. */
public final class SuperChestRenderer implements BlockEntityRenderer<SuperChestBlockEntity> {
    public SuperChestRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(SuperChestBlockEntity chest,float partial,PoseStack poses,
                                 MultiBufferSource buffers,int light,int overlay) {
        var level=chest.getLevel();if(level==null)return;
        SuperStorageLabel.render(chest,chest.storedCount(),poses,buffers);
        var stack=chest.storedItem();if(stack.isEmpty())return;
        var renderer=Minecraft.getInstance().getItemRenderer();
        var model=renderer.getModel(stack,level,null,0);
        var ground=model.getTransforms().getTransform(ItemDisplayContext.GROUND);
        float largest=Math.max(Math.abs(ground.scale.x),Math.max(Math.abs(ground.scale.y),Math.abs(ground.scale.z)));
        float scale=.40F/Math.max(.01F,largest*RotatingItemModels.groundScale(stack));
        float angle=((level.getGameTime()%160)+partial)*2.25F;
        var front=chest.getBlockState().getValue(SuperChestBlock.FACING);
        double x=.5+front.getStepX()*.15,z=.5+front.getStepZ()*.15;
        poses.pushPose();
        try {
            poses.translate(x,.5,z);
            poses.mulPose(Axis.YP.rotationDegrees(angle));
            poses.scale(scale,scale,scale);
            // Keep the ground model's animation and scale, but cancel its dropped-item height offset.
            poses.translate(-ground.translation.x,-ground.translation.y,-ground.translation.z);
            renderer.renderStatic(stack,ItemDisplayContext.GROUND,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,
                    poses,buffers,level,0);
        } finally {poses.popPose();}
        VoidBubbleDistortion.storedItem(stack,Vec3.atLowerCornerOf(chest.getBlockPos()).add(x,.5,z),.20F);
    }
}
