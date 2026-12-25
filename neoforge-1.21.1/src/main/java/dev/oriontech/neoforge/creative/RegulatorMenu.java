package dev.oriontech.neoforge.creative;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class RegulatorMenu extends AbstractContainerMenu {
    private final CreativeRegulator.Entity device;
    private final SimpleContainerData data = new SimpleContainerData(24);
    final boolean heat;

    RegulatorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, null, buffer.readBoolean(), buffer.readInt(), buffer.readBoolean());
    }
    public RegulatorMenu(int id, CreativeRegulator.Entity device) {
        this(id, device, device.heat, device.amount(), device.absorbing());
    }
    private RegulatorMenu(int id, CreativeRegulator.Entity device, boolean heat, int amount, boolean reverse) {
        super(CreativeRegulator.MENU.get(), id);
        this.device = device;
        this.heat = heat;
        put(0, amount);
        put(1, reverse ? 1 : 0);
        put(2, 5);
        update();
        addDataSlots(data);
    }

    private void put(int index, long number) {
        for (int i = 0; i < 4; i++) data.set(index * 4 + i, (int)(number >>> (16 * i)) & 65535);
    }
    long value(int index) {
        long number = 0;
        for (int i = 0; i < 4; i++) number |= (data.get(index * 4 + i) & 65535L) << (16 * i);
        return number;
    }
    private void update() {
        if (device == null) return;
        put(0, device.amount());
        put(1, device.absorbing() ? 1 : 0);
        put(2, device.status);
        put(3, device.transfer);
        put(4, device.contact == null ? 0 : device.contact.heat());
        put(5, Double.doubleToLongBits(device.contact == null ? 0 : device.contact.temperature()));
    }
    @Override public void broadcastChanges() { update(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player player) {
        return device == null || !device.isRemoved() && player.level() == device.getLevel()
                && player.canInteractWithBlock(device.getBlockPos(), 4.0)
                && player.level().getBlockEntity(device.getBlockPos()) == device;
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    void edit(int amount, boolean reverse) {
        PacketDistributor.sendToServer(new Edit(containerId, amount, reverse));
    }
    private record Edit(int menu, int amount, boolean reverse) implements CustomPacketPayload {
        private static final Type<Edit> TYPE = new Type<>(ResourceLocation.parse("orionstech:creative_regulator_edit"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeVarInt(packet.menu);
            buf.writeVarInt(packet.amount);
            buf.writeBoolean(packet.reverse);
        }, buf -> new Edit(buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
        @Override public Type<?> type() { return TYPE; }
        void apply(Player player) {
            if (!player.isSpectator() && player.containerMenu instanceof RegulatorMenu opened && opened.containerId == menu
                    && opened.device != null && amount >= 0 && opened.stillValid(player))
                opened.device.configure(amount, reverse);
        }
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Edit.TYPE, Edit.CODEC,
                (packet, context) -> context.enqueueWork(() -> packet.apply(context.player())));
    }
}
