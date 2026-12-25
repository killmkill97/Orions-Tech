package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.spacedcore.network.OrbitScenePayload;
import dev.spacedcore.rocket.OrbitScenes;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/** A passenger-only render world. No block entities or ticking blocks are instantiated. */
final class StationView implements BlockAndTintGetter, AutoCloseable {
    private static final Direction[] FACES = Direction.values();
    final ResourceLocation level;
    final BlockPos center;
    private final Long2ObjectOpenHashMap<BlockState> blocks = new Long2ObjectOpenHashMap<>();
    private final Map<Long, long[]> sections = new HashMap<>();
    private final Map<Long, VertexBuffer> opaque = new HashMap<>();
    private final Map<Long, VertexBuffer> glass = new HashMap<>();
    private final LinkedHashSet<Long> dirty = new LinkedHashSet<>();
    private Object generation;

    StationView(OrbitScenePayload part) {
        level = part.level();
        center = part.center();
        blocks.defaultReturnValue(Blocks.AIR.defaultBlockState());
    }

    void accept(OrbitScenePayload part) {
        long section = part.section();
        long[] previous = sections.remove(section);
        if (previous != null) for (long p : previous) blocks.remove(p);
        dirty.add(section);
        int sx = SectionPos.x(section), sy = SectionPos.y(section), sz = SectionPos.z(section);
        for (var face : FACES) {
            long next = SectionPos.asLong(sx + face.getStepX(), sy + face.getStepY(), sz + face.getStepZ());
            if (sections.containsKey(next)) dirty.add(next);
        }
        if (part.positions().length == 0 || blocks.size() + part.positions().length > OrbitScenes.MAX_BLOCKS) return;
        long[] keys = new long[part.positions().length];
        for (int i = 0; i < keys.length; i++) {
            int j = part.positions()[i];
            long p = BlockPos.asLong((sx << 4) + (j & 15), (sy << 4) + (j >> 8), (sz << 4) + ((j >> 4) & 15));
            blocks.put(p, Block.stateById(part.states()[i]));
            keys[i] = p;
        }
        sections.put(section, keys);
    }

    void prepare() {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Object current = mc.getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState());
        if (generation != current) {
            if (generation != null) {
                close();
                dirty.addAll(sections.keySet());
            }
            generation = current;
        }
        if (dirty.isEmpty()) return;
        int budget = 2048;
        long until = System.nanoTime() + 1_500_000;
        try {
            do {
                long key = dirty.removeFirst();
                long[] cells = sections.get(key);
                rebuild(opaque, key, cells, false);
                rebuild(glass, key, cells, true);
                if (cells != null) budget -= cells.length;
            } while (budget > 0 && !dirty.isEmpty() && System.nanoTime() < until);
        } finally {
            VertexBuffer.unbind();
        }
    }

    private void rebuild(Map<Long, VertexBuffer> meshes, long key, long[] cells, boolean transparent) {
        var old = meshes.remove(key);
        if (old != null) old.close();
        if (cells == null) return;
        var renderer = Minecraft.getInstance().getBlockRenderer();
        var random = RandomSource.create(42);
        var pose = new PoseStack();
        var builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        for (long index : cells) {
            BlockState state = blocks.get(index);
            if (state.getRenderShape() != RenderShape.MODEL) continue;
            BlockPos pos = BlockPos.of(index);
            boolean covered = true;
            for (Direction face : FACES) {
                var adjacent = pos.relative(face);
                if (!getBlockState(adjacent).isSolidRender(this, adjacent)) {
                    covered = false;
                    break;
                }
            }
            if (covered) continue;
            var model = renderer.getBlockModel(state);
            pose.pushPose();
            pose.translate(pos.getX() - center.getX(), pos.getY() - center.getY(), pos.getZ() - center.getZ());
            try {
                ModelData data = model.getModelData(this, pos, state, ModelData.EMPTY);
                long seed = state.getSeed(pos);
                random.setSeed(seed);
                for (var type : model.getRenderTypes(state, random, data)) {
                    if (transparent == type.sortOnUpload()) {
                        renderer.renderBatched(state, pos, this, pose, builder, true, random, data, type);
                    }
                }
            } catch (RuntimeException ex) {
                // Some third-party models require a live block entity. Never instantiate one for a preview.
                if (!transparent) {
                    renderer.renderBatched(Blocks.IRON_BLOCK.defaultBlockState(), pos, this, pose, builder,
                            true, random, ModelData.EMPTY, RenderType.solid());
                }
            } finally {
                pose.popPose();
            }
        }
        var mesh = builder.build();
        if (mesh == null) return;
        var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(mesh);
        meshes.put(key, buffer);
    }

    void draw(RenderLevelStageEvent event, Vec3 offset, double distance) {
        if (opaque.isEmpty() && glass.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        // Shrink both the relative displacement and geometry so a short render distance
        // cannot clip an otherwise visible station.
        float scale = (float) Math.min(1, 40.0 / distance);
        Matrix4f model = new Matrix4f(event.getModelViewMatrix()).scale(scale)
                .translate((float)offset.x, (float)offset.y, (float)offset.z);
        int previous = RenderSystem.getShaderTexture(0);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        try {
            for (var buffer : opaque.values()) {
                buffer.bind();
                buffer.drawWithShader(model, event.getProjectionMatrix(), GameRenderer.getRendertypeCutoutShader());
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            for (var buffer : glass.values()) {
                buffer.bind();
                buffer.drawWithShader(model, event.getProjectionMatrix(), GameRenderer.getRendertypeTranslucentShader());
            }
        } finally {
            VertexBuffer.unbind();
            mc.gameRenderer.lightTexture().turnOffLightLayer();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderTexture(0, previous);
        }
    }

    @Override public void close() {
        opaque.values().forEach(VertexBuffer::close);
        glass.values().forEach(VertexBuffer::close);
        opaque.clear();
        glass.clear();
    }

    @Override public BlockState getBlockState(BlockPos pos) { return blocks.get(pos.asLong()); }
    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getHeight() { return 2 * OrbitScenes.RADIUS + 1; }
    @Override public int getMinBuildHeight() { return center.getY() - OrbitScenes.RADIUS; }
    @Override public float getShade(Direction direction, boolean shade) {
        return Minecraft.getInstance().level.getShade(direction, shade);
    }
    @Override public LevelLightEngine getLightEngine() { return Minecraft.getInstance().level.getLightEngine(); }
    @Override public int getBrightness(LightLayer layer, BlockPos pos) { return layer == LightLayer.SKY ? 15 : 7; }
    @Override public int getRawBrightness(BlockPos pos, int darken) { return Math.max(7, 15 - darken); }
    @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return resolver == BiomeColors.WATER_COLOR_RESOLVER ? 0x3F76E4
                : resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER ? 0x77AB2F : 0x91BD59;
    }
}
