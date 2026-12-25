package dev.oriontech.neoforge.battery;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;

import java.util.UUID;

public record BatteryPayload(InteractionHand hand, UUID id, String name) implements CustomPacketPayload {
    public static final int MAX_NAME = 32;
    public static final Type<BatteryPayload> TYPE = new Type<>(ResourceLocation.parse("orionstech:battery_settings"));
    private static final StreamCodec<RegistryFriendlyByteBuf, BatteryPayload> CODEC = StreamCodec.of(
            (buf, packet) -> buf.writeEnum(packet.hand).writeUUID(packet.id).writeUtf(packet.name, MAX_NAME),
            buf -> new BatteryPayload(buf.readEnum(InteractionHand.class), buf.readUUID(), buf.readUtf(MAX_NAME)));

    @Override public Type<?> type() { return TYPE; }

    public record Toggle(UUID id) implements CustomPacketPayload {
        public static final UUID ALL = new UUID(0, 0);
        private static final Type<Toggle> TYPE = new Type<>(ResourceLocation.parse("orionstech:battery_toggle"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Toggle> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeUUID(packet.id), buf -> new Toggle(buf.readUUID()));

        @Override public Type<?> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playBidirectional(TYPE, CODEC, new DirectionalPayloadHandler<>(
                (packet, context) -> context.enqueueWork(() -> dev.oriontech.neoforge.client.BatteryClient.open(packet)),
                (packet, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
                        packet.rename(player);
                    }
                })));
        registrar.playToServer(Toggle.TYPE, Toggle.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
                toggle(player, packet.id());
            }
        }));
    }

    private static boolean battery(ItemStack stack) {
        return stack.getCount() == 1 && stack.getItem() instanceof EnergyBatteryItem;
    }

    static void use(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!battery(stack) || !player.isAlive() || player.isSpectator()) return;
        if (player.isShiftKeyDown()) {
            toggleOne(player, stack);
            return;
        }

        // Assign identity only when configuring an item. A creative copy can be bound independently.
        UUID id = EnergyBatteryItem.id(stack);
        if (id == null || Toggle.ALL.equals(id) || matches(player, id, stack)) {
            id = UUID.randomUUID();
            stack.set(EnergyBatteryItem.ID, id);
            player.getInventory().setChanged();
        }
        var name = stack.get(DataComponents.CUSTOM_NAME);
        PacketDistributor.sendToPlayer(player, new BatteryPayload(hand, id, name == null ? "" : name.getString(MAX_NAME)));
    }

    public static boolean hasTarget(Player player, UUID id) {
        return matches(player, id, ItemStack.EMPTY);
    }

    private static boolean matches(Player player, UUID id, ItemStack exclude) {
        var inventory = new BatteryInventory(player);
        for (int i = 0; i < inventory.size(); i++) {
            var other = inventory.get(i);
            if (other != exclude && battery(other) && (Toggle.ALL.equals(id) || id.equals(EnergyBatteryItem.id(other)))) return true;
        }
        return false;
    }

    private void rename(ServerPlayer player) {
        ItemStack stack = player.getItemInHand(hand);
        if (!battery(stack) || !id.equals(EnergyBatteryItem.id(stack))) return;
        String cleaned = StringUtil.filterText(name).strip();
        if (cleaned.isEmpty()) stack.remove(DataComponents.CUSTOM_NAME);
        else stack.set(DataComponents.CUSTOM_NAME, Component.literal(cleaned));
        player.getInventory().setChanged();
    }

    static Component state(boolean enabled) {
        return Component.translatable(enabled ? "message.orionstech.battery.enabled" : "message.orionstech.battery.disabled")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static void toggleOne(ServerPlayer player, ItemStack stack) {
        boolean enabled = !EnergyBatteryItem.enabled(stack);
        EnergyBatteryItem.setEnabled(stack, enabled);
        player.getInventory().setChanged();
        var label = stack.has(DataComponents.CUSTOM_NAME)
                ? Component.translatable("message.orionstech.battery.named", stack.getHoverName()) : stack.getHoverName();
        player.displayClientMessage(Component.translatable("screen.orionstech.suspensor.toggle", label, state(enabled)), true);
    }

    static void toggle(ServerPlayer player, UUID target) {
        var inventory = new BatteryInventory(player);
        boolean all = Toggle.ALL.equals(target);
        boolean enable = false;
        int count = 0;
        ItemStack last = ItemStack.EMPTY;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!battery(stack)) continue;
            if (!all && target.equals(EnergyBatteryItem.id(stack))) {
                toggleOne(player, stack);
                return;
            }
            count++;
            last = stack;
            enable |= !EnergyBatteryItem.enabled(stack);
        }
        if (!all || count == 0) return;
        if (count == 1) {
            toggleOne(player, last);
            return;
        }
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (battery(stack)) EnergyBatteryItem.setEnabled(stack, enable);
        }
        player.getInventory().setChanged();
        player.displayClientMessage(Component.translatable("message.orionstech.battery.all", count, state(enable)), true);
    }
}
