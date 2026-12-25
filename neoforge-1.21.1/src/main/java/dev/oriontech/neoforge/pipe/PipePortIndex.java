package dev.oriontech.neoforge.pipe;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Lazy server index for chunk watches. Other cable networks don't need this data. */
public final class PipePortIndex {
    private Map<Long, Map<Long,Integer>> chunks;

    public <T> Map<Long,Integer> get(long chunk, Map<Long,T> settings, ToIntFunction<T> modes) {
        if (chunks == null) {
            chunks = new HashMap<>();
            settings.forEach((key, value) -> {
                int bits = modes.applyAsInt(value);
                if (PipePort.marked(bits)) update(BlockPos.of(key), bits);
            });
        }
        return chunks.getOrDefault(chunk, Map.of());
    }

    public void update(BlockPos pos, int modes) {
        if (chunks == null) return;
        long chunk = ChunkPos.asLong(pos);
        if (PipePort.marked(modes)) {
            chunks.computeIfAbsent(chunk, unused -> new HashMap<>()).put(pos.asLong(), modes);
        } else {
            var entries = chunks.get(chunk);
            if (entries != null && entries.remove(pos.asLong()) != null && entries.isEmpty()) chunks.remove(chunk);
        }
    }
}
