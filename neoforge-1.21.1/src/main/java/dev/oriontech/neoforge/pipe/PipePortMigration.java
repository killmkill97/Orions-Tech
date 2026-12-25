package dev.oriontech.neoforge.pipe;

import dev.oriontech.neoforge.itempipe.ItemPipeBlock;
import dev.oriontech.neoforge.itempipe.ItemPipeConnectionData;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Recover pre-compaction modes before the first chunk watch, without loading neighbors. */
@EventBusSubscriber(modid = "orionstech")
public final class PipePortMigration {
    private static final Map<LevelChunk, Map<BlockPos,Integer>> PENDING =
            Collections.synchronizedMap(new WeakHashMap<>());

    private PipePortMigration() {}

    // Deserialization can run on a worker. Only inspect the incoming palette here.
    @SubscribeEvent
    public static void read(ChunkDataEvent.Load event) {
        if (!(event.getChunk() instanceof LevelChunk chunk)) return;
        Map<BlockPos,Integer> pending = null;
        for (var value : event.getData().getList("sections", Tag.TAG_COMPOUND)) {
            var section = (net.minecraft.nbt.CompoundTag)value;
            var states = section.getCompound("block_states");
            var palette = states.getList("palette", Tag.TAG_COMPOUND);
            int[] old = null;
            for (int i = 0; i < palette.size(); i++) {
                var entry = palette.getCompound(i);
                String name = entry.getString("Name");
                if (!name.startsWith("orionstech:") || !(name.endsWith("_fluid_pipe") || name.endsWith("_item_pipe"))) continue;
                var properties = entry.getCompound("Properties");
                int modes = 0;
                for (var face : Direction.values()) {
                    int mode = switch (properties.getString(face.getName())) {
                        case "input" -> PipePort.INPUT.ordinal();
                        case "output" -> PipePort.OUTPUT.ordinal();
                        default -> 0;
                    };
                    modes |= mode << (face.ordinal() * 2);
                }
                if (modes == 0) continue;
                if (old == null) old = new int[palette.size()];
                old[i] = modes;
            }
            if (old == null) continue;
            int bits = Math.max(4, Mth.ceillog2(old.length));
            long[] data = states.getLongArray("data");
            if (old.length > 1 && data.length != Mth.positiveCeilDiv(4096,64 / bits)) continue;
            var storage = old.length == 1 ? null : new SimpleBitStorage(bits, 4096, data);
            int y = section.getByte("Y") << 4;
            if (pending == null) pending = new HashMap<>();
            for (int i = 0; i < 4096; i++) {
                int id = storage == null ? 0 : storage.get(i);
                if (id < old.length && old[id] != 0)
                    pending.put(chunk.getPos().getBlockAt(i & 15, y + (i >> 8), (i >> 4) & 15), old[id]);
            }
        }
        if (pending != null) PENDING.put(chunk, pending);
    }

    @SubscribeEvent
    public static void restore(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        var entries = PENDING.remove(chunk);
        if (entries == null) return;
        entries.forEach((pos, modes) -> {
            var state = chunk.getBlockState(pos);
            boolean source = false;
            if (state.getBlock() instanceof PipeBlock) {
                var data = PipeConnectionData.get(level);
                var settings = data.at(pos);
                for (var d : Direction.values()) {
                    var mode = PipePort.decode(modes, d);
                    if (!settings.known(d) && mode != PipePort.NONE) settings = settings.withMode(d, mode).extended(d, true);
                    source |= settings.mode(d, PipePort.AUTO) == PipePort.INPUT && PipeBlock.port(state,d) != PipePort.NONE;
                }
                data.put(pos, settings);
                if (source) state = state.setValue(PipeBlock.BUFFERED, true);
            } else if (state.getBlock() instanceof ItemPipeBlock) {
                var data = ItemPipeConnectionData.get(level);
                var settings = data.at(pos);
                for (var d : Direction.values()) {
                    var mode = PipePort.decode(modes, d);
                    if (!settings.known(d) && mode != PipePort.NONE) settings = settings.withMode(d, mode).extended(d, true);
                    source |= settings.mode(d, PipePort.AUTO) == PipePort.INPUT && ItemPipeBlock.port(state,d) != PipePort.NONE;
                }
                data.put(pos, settings);
                if (source) state = state.setValue(ItemPipeBlock.CONTROL, true);
            } else return;
            // Preserve pending BE tags and avoid reentering world callbacks during load.
            if (source) chunk.getSection(chunk.getSectionIndex(pos.getY()))
                    .setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
            chunk.setUnsaved(true);
        });
    }
}
