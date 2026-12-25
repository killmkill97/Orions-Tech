package dev.oriontech.neoforge.pipe;

import dev.oriontech.neoforge.itempipe.ItemPipeConnectionData;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Sparse marker data. Chunk meshes are built on worker threads, updates run on the client thread. */
@EventBusSubscriber(modid = "orionstech")
public record PipePortSync(long[] positions, int[] modes) implements CustomPacketPayload {
    private static final int LIMIT = 1024;
    private static final Type<PipePortSync> TYPE = new Type<>(ResourceLocation.parse("orionstech:pipe_ports"));
    private static final Map<Long,Map<Long,Integer>> CLIENT = new ConcurrentHashMap<>();
    private static final StreamCodec<RegistryFriendlyByteBuf,PipePortSync> CODEC = StreamCodec.of((buf, packet) -> {
        buf.writeLongArray(packet.positions);
        for (int bits : packet.modes) buf.writeShort(bits);
    }, buf -> {
        long[] positions = buf.readLongArray(null, LIMIT);
        int[] modes = new int[positions.length];
        for (int i = 0; i < modes.length; i++) modes[i] = buf.readUnsignedShort();
        return new PipePortSync(positions, modes);
    });

    @Override public Type<PipePortSync> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, CODEC, (packet, context) -> context.enqueueWork(() -> {
            var level = context.player().level();
            for (int i = 0; i < packet.positions.length; i++) {
                var pos = BlockPos.of(packet.positions[i]);
                long chunk = ChunkPos.asLong(pos);
                if (PipePort.marked(packet.modes[i])) {
                    CLIENT.computeIfAbsent(chunk, key -> new ConcurrentHashMap<>()).put(pos.asLong(), packet.modes[i]);
                } else {
                    var ports = CLIENT.get(chunk);
                    if (ports != null) ports.remove(pos.asLong());
                }
                if (level.hasChunkAt(pos)) {
                    var state = level.getBlockState(pos);
                    level.sendBlockUpdated(pos, state, state, 8);
                }
            }
        }));
    }

    public static int clientModes(BlockPos pos) {
        var ports = CLIENT.get(ChunkPos.asLong(pos));
        return ports == null ? 0 : ports.getOrDefault(pos.asLong(), 0);
    }

    public static void changed(ServerLevel level, BlockPos pos, int modes) {
        if (level.getChunkSource() == null) return;
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos),
                new PipePortSync(new long[]{pos.asLong()}, new int[]{modes}));
    }

    @SubscribeEvent
    public static void sent(ChunkWatchEvent.Sent event) {
        var level = event.getLevel();
        long chunk = event.getPos().toLong();
        send(event, PipeConnectionData.get(level).markers(chunk));
        send(event, ItemPipeConnectionData.get(level).markers(chunk));
        send(event, PipeConnectionData.forOptical(level).markers(chunk));
    }

    private static void send(ChunkWatchEvent.Sent event, Map<Long,Integer> markers) {
        if (markers.isEmpty()) return;
        var entries = markers.entrySet().iterator();
        for (int remaining = markers.size(); remaining > 0; remaining -= LIMIT) {
            int size = Math.min(LIMIT, remaining);
            long[] positions = new long[size];
            int[] modes = new int[size];
            for (int i = 0; i < size; i++) {
                var entry = entries.next();
                positions[i] = entry.getKey();
                modes[i] = entry.getValue();
            }
            PacketDistributor.sendToPlayer(event.getPlayer(), new PipePortSync(positions, modes));
        }
    }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) CLIENT.remove(event.getChunk().getPos().toLong());
    }

    @SubscribeEvent
    public static void unloadLevel(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) CLIENT.clear();
    }
}
