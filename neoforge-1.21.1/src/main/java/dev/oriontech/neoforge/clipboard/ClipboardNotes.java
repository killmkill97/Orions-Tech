package dev.oriontech.neoforge.clipboard;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The trailing row is the unfinished draft. The client can edit only the text and check marks. */
public record ClipboardNotes(InteractionHand hand, UUID session, List<Line> lines) implements CustomPacketPayload {
    public record Line(String text, boolean checked) {}
    public static final int MAX_LINES = 64;
    public static final int MAX_LENGTH = 128;
    private static final String NOTES = "orionstech:notes";
    private static final String SESSION = "orionstech:clipboard_session";
    private static final Type<ClipboardNotes> TYPE = new Type<>(ResourceLocation.parse("orionstech:clipboard_notes"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ClipboardNotes> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeEnum(packet.hand).writeUUID(packet.session);
                buf.writeCollection(packet.lines, (b, line) -> b.writeUtf(line.text, MAX_LENGTH).writeBoolean(line.checked));
            },
            buf -> new ClipboardNotes(buf.readEnum(InteractionHand.class), buf.readUUID(),
                    buf.readCollection(net.minecraft.network.FriendlyByteBuf.limitValue(ArrayList<Line>::new, MAX_LINES),
                            b -> new Line(b.readUtf(MAX_LENGTH), b.readBoolean()))));

    @Override public Type<?> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playBidirectional(TYPE, CODEC, new DirectionalPayloadHandler<>(
                (packet, context) -> context.enqueueWork(() -> dev.oriontech.neoforge.client.ClipboardScreen.open(packet)),
                (packet, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator())
                        packet.save(player);
                })));
    }

    static void open(ServerPlayer player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        var saved = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getList(NOTES, Tag.TAG_COMPOUND);
        var lines = new ArrayList<Line>();
        for (int i = 0; i < Math.min(saved.size(), MAX_LINES); i++) {
            var line = saved.getCompound(i);
            String text = StringUtil.filterText(line.getString("text"));
            lines.add(new Line(text.substring(0, Math.min(text.length(), MAX_LENGTH)), line.getBoolean("checked")));
        }
        if (lines.isEmpty()) lines.add(new Line("", false));
        UUID session = UUID.randomUUID();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID(SESSION, session));
        PacketDistributor.sendToPlayer(player, new ClipboardNotes(hand, session, lines));
    }

    private void save(ServerPlayer player) {
        var stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof ClipboardItem) || lines.isEmpty() || lines.size() > MAX_LINES) return;
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!data.hasUUID(SESSION) || !session.equals(data.getUUID(SESSION))) return;
        var notes = new ListTag();
        for (var line : lines) {
            var entry = new CompoundTag();
            entry.putString("text", StringUtil.filterText(line.text));
            entry.putBoolean("checked", line.checked && notes.size() < lines.size() - 1);
            notes.add(entry);
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(SESSION);
            tag.put(NOTES, notes);
        });
    }
}
