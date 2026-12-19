package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oriontech.neoforge.superstorage.SuperStorageEntity;
import dev.oriontech.neoforge.superstorage.SuperTankBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.WeakHashMap;

final class SuperStorageLabel {
    private static final DecimalFormat NUMBER = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private record Label(int amount, boolean buckets, String text) {}
    private static final WeakHashMap<SuperStorageEntity, Label> labels = new WeakHashMap<>();

    private SuperStorageLabel() {}

    static String number(int amount, boolean buckets) {
        return buckets ? NUMBER.format(amount / 1000.0) : NUMBER.format(amount);
    }

    static String unit(boolean buckets) { return buckets ? "B" : "mB"; }

    static void render(SuperStorageEntity storage, int amount, PoseStack poses, MultiBufferSource buffers) {
        var mc = Minecraft.getInstance();
        var front = storage.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var camera = mc.gameRenderer.getMainCamera().getPosition();
        var pos = storage.getBlockPos();
        if ((camera.x - pos.getX() - .5) * front.getStepX() + (camera.z - pos.getZ() - .5) * front.getStepZ() <= .44) return;

        boolean buckets = storage instanceof SuperTankBlockEntity tank && tank.displayBuckets();
        var label = labels.get(storage);
        if (label == null || label.amount != amount || label.buckets != buckets) {
            String suffix = storage instanceof SuperTankBlockEntity ? " " + unit(buckets) : "";
            label = new Label(amount, buckets, number(amount, buckets) + suffix);
            labels.put(storage, label);
        }

        int width = mc.font.width(label.text);
        float scale = Math.min(.014F, .70F / (width + 2));
        poses.pushPose();
        try {
            poses.translate(.5, .205, .5);
            poses.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
            // The inset panel is 0.99 model pixels behind the outer face.
            poses.translate(0, 0, .445);
            poses.scale(scale, -scale, scale);
            // Keep a distinct depth gap even when the text is scaled down for a full tank.
            var pose = poses.last().pose();
            var background = buffers.getBuffer(RenderType.textBackground());
            float half = width / 2F + 1;
            background.addVertex(pose, -half, -5, -.25F).setColor(0xD010151A).setLight(LightTexture.FULL_BRIGHT);
            background.addVertex(pose, -half, 5, -.25F).setColor(0xD010151A).setLight(LightTexture.FULL_BRIGHT);
            background.addVertex(pose, half, 5, -.25F).setColor(0xD010151A).setLight(LightTexture.FULL_BRIGHT);
            background.addVertex(pose, half, -5, -.25F).setColor(0xD010151A).setLight(LightTexture.FULL_BRIGHT);
            mc.font.drawInBatch(label.text, -width / 2F, -4, 0xFFFFFFFF, false, pose,
                    buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        } finally {
            poses.popPose();
        }
    }
}
