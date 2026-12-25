package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.pipe.*;
import java.util.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.*;

/** Share marker geometry by diameter. Modes never enter the block state product. */
final class PipePortModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> MODES = new ModelProperty<>();
    static final String OPTICAL = "optical";
    private static final List<String> SIZES = java.util.stream.Stream.concat(
            Arrays.stream(PipeSize.values()).map(size -> size.id), java.util.stream.Stream.of(OPTICAL)).toList();
    private static final Direction[] FACES = Direction.values();
    private static final List<PipePort> MARKERS = List.of(PipePort.INPUT, PipePort.OUTPUT);
    private final BakedModel[][] markers;

    private PipePortModel(BakedModel base, BakedModel[][] markers) {
        super(base);
        this.markers = markers;
    }

    private static ModelResourceLocation id(String size, Direction face, PipePort mode) {
        return ModelResourceLocation.standalone(ResourceLocation.parse("orionstech:block/pipe/"
                + size + "_" + face.getName() + "_" + mode.getSerializedName()));
    }

    static void register(ModelEvent.RegisterAdditional event) {
        for (var size : SIZES) for (var face : FACES) for (var mode : MARKERS)
            event.register(id(size, face, mode));
    }

    static final class Bakery {
        private final Map<String,BakedModel[][]> markers = new HashMap<>();
        private final Map<String,Map<BakedModel,PipePortModel>> wrappers = new HashMap<>();

        Bakery(ModelEvent.ModifyBakingResult event) {
            for (var size : SIZES) {
                var models = new BakedModel[6][4];
                for (var face : FACES) for (var mode : MARKERS)
                    models[face.ordinal()][mode.ordinal()] = event.getModels().get(id(size, face, mode));
                markers.put(size, models);
                wrappers.put(size, new IdentityHashMap<>());
            }
        }

        BakedModel wrap(String size, BakedModel base) {
            return wrappers.get(size).computeIfAbsent(base, model -> new PipePortModel(model, markers.get(size)));
        }
    }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var base = super.getModelData(level, pos, state, data);
        int modes = PipePortSync.clientModes(pos);
        if (state.getBlock() instanceof dev.oriontech.neoforge.optical.OpticalDataCable) {
            // Show the selected direction even if the hatch cannot transfer that way.
            int visible = 0;
            for (var face : FACES) {
                if (!NetworkPipe.connected(state, face)) continue;
                var neighbor = level.getBlockState(pos.relative(face));
                var port = dev.oriontech.neoforge.optical.OpticalDataCable.explicitPort(neighbor, PipePort.decode(modes, face));
                visible |= port.ordinal() << (2 * face.ordinal());
            }
            modes = visible;
        }
        return modes == 0 ? base : base.derive().with(MODES, modes).build();
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        var base = super.getRenderTypes(state, random, data);
        return data.has(MODES) ? ChunkRenderTypeSet.union(base, ChunkRenderTypeSet.of(RenderType.translucent())) : base;
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                               ModelData data, RenderType layer) {
        var base = super.getQuads(state, side, random, data, layer);
        if (state == null || side != null || layer != null && layer != RenderType.translucent()) return base;
        var modes = data.get(MODES);
        if (modes == null) return base;
        var result = new ArrayList<>(base);
        for (var face : FACES) {
            var marker = markers[face.ordinal()][PipePort.decode(modes, face).ordinal()];
            if (marker != null && (state.getBlock() instanceof NetworkPipe || PipeBlock.port(state, face) != PipePort.NONE))
                result.addAll(marker.getQuads(null, null, random));
        }
        return result;
    }
}
