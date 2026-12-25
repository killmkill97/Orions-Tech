package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.client.OrbitSceneClient;
import io.netty.handler.codec.DecoderException;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** One section of visible block states at most, with no block entity or player data. */
public record OrbitScenePayload(UUID flight, Kind kind, boolean arrival, ResourceLocation level,
                                BlockPos center, long section, short[] positions, int[] states) implements CustomPacketPayload {
    public enum Kind { SECTION, TRANSFER, BEACON, END }
    public static final Type<OrbitScenePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "orbit_scene"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OrbitScenePayload> CODEC =
            StreamCodec.of(OrbitScenePayload::write, OrbitScenePayload::read);

    public OrbitScenePayload(UUID flight, Kind kind, boolean arrival, ResourceLocation level, BlockPos center) {
        this(flight, kind, arrival, level, center, 0L, new short[0], new int[0]);
    }

    @Override public Type<OrbitScenePayload> type() { return TYPE; }

    private static void write(RegistryFriendlyByteBuf out, OrbitScenePayload scene) {
        out.writeUUID(scene.flight);
        out.writeEnum(scene.kind);
        out.writeBoolean(scene.arrival);
        out.writeResourceLocation(scene.level);
        out.writeBlockPos(scene.center);
        if (scene.kind != Kind.SECTION) return;
        out.writeLong(scene.section);
        out.writeShort(scene.positions.length);
        for (int i = 0; i < scene.positions.length; ++i) {
            out.writeShort(scene.positions[i]);
            out.writeInt(scene.states[i]);
        }
    }

    private static OrbitScenePayload read(RegistryFriendlyByteBuf in) {
        UUID flight = in.readUUID();
        Kind kind = in.readEnum(Kind.class);
        boolean arrival = in.readBoolean();
        ResourceLocation level = in.readResourceLocation();
        BlockPos center = in.readBlockPos();
        if (kind != Kind.SECTION) return new OrbitScenePayload(flight, kind, arrival, level, center);
        long section = in.readLong();
        int size = in.readUnsignedShort();
        if (size > 4096) throw new DecoderException("Oversized orbital section");
        short[] positions = new short[size];
        int[] states = new int[size];
        for (int i = 0; i < size; ++i) {
            positions[i] = in.readShort();
            if (positions[i] < 0 || positions[i] >= 4096) throw new DecoderException("Invalid orbital block index");
            states[i] = in.readInt();
        }
        return new OrbitScenePayload(flight, kind, arrival, level, center, section, positions, states);
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> OrbitSceneClient.receive(payload)));
    }
}
