package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.neoforge.isolator.CausalIsolator;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

import java.util.*;

// Bake the opaque horizon once with the frame for both the chunk and inventory models.
final class CausalIsolatorModel extends BakedModelWrapper<BakedModel> {
    private final List<BakedQuad> quads;
    private final List<BakedModel> passes = List.of(this);

    static void bake(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((key, model) -> key.id().equals(CausalIsolator.BLOCK.getId())
                ? new CausalIsolatorModel(model) : model);
    }

    private CausalIsolatorModel(BakedModel frame) {
        super(frame);
        var sprite = frame.getParticleIcon(ModelData.EMPTY);
        var faces = new ArrayList<>(frame.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null));
        int slices = 32, bands = 16;
        Vector3f[][] points = new Vector3f[bands + 1][slices];
        for (int j = 0; j <= bands; j++) {
            double lat = Math.PI * (j / (double)bands - .5);
            for (int i = 0; i < slices; i++) {
                double lon = 2 * Math.PI * i / slices;
                points[j][i] = new Vector3f((float)(Math.cos(lat) * Math.cos(lon)), (float)Math.sin(lat),
                        (float)(Math.cos(lat) * Math.sin(lon)));
            }
        }
        for (int j = 0; j < bands; j++) for (int i = 0; i < slices; i++) {
            int next = (i + 1) % slices;
            var corners = new Vector3f[]{points[j][i], points[j + 1][i], points[j + 1][next], points[j][next]};
            int[] data = new int[32];
            for (int n = 0; n < 4; n++) {
                var v = corners[n];
                int k = n * 8;
                for (int axis = 0; axis < 3; axis++) data[k + axis] = Float.floatToRawIntBits(.5F + .32F * v.get(axis));
                data[k + 3] = 0xFF000000;
                data[k + 4] = Float.floatToRawIntBits(sprite.getU(.5F));
                data[k + 5] = Float.floatToRawIntBits(sprite.getV(.5F));
                data[k + 7] = (Math.round(127 * v.x) & 255) | ((Math.round(127 * v.y) & 255) << 8)
                        | ((Math.round(127 * v.z) & 255) << 16);
            }
            var normal = new Vector3f(corners[0]).add(corners[2]);
            faces.add(new BakedQuad(data, 0, Direction.getNearest(normal.x, normal.y, normal.z), sprite, false, false));
        }
        quads = List.copyOf(faces);
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return side == null ? quads : List.of();
    }
    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        return getQuads(state, side, random);
    }
    @Override public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean left) {
        originalModel.applyTransform(context, poses, left);
        return this;
    }
    @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) { return passes; }
}
