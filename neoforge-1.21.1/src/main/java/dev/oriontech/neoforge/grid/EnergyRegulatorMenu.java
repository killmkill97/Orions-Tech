package dev.oriontech.neoforge.grid;

import dev.oriontech.neoforge.registry.ModMenus;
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

import static dev.oriontech.neoforge.pipe.SignalPortBlock.PROFILES;

public final class EnergyRegulatorMenu extends AbstractContainerMenu {
    public enum Field { ENABLE, RANGE, TIER, CURRENT, MAINTAIN, TARGET, FALLBACK }
    private final PrecisionEnergyRegulator.Unit device;
    private final SimpleContainerData data = new SimpleContainerData(4 + PROFILES * 7);

    public EnergyRegulatorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, null); }
    public EnergyRegulatorMenu(int id, PrecisionEnergyRegulator.Unit device) {
        super(ModMenus.ENERGY_REGULATOR.get(), id);
        this.device = device;
        update();
        addDataSlots(data);
    }

    public int signal() { return data.get(0); }
    public int active() { return data.get(1) - 1; }
    public boolean fallback() { return data.get(2) != 0; }
    public boolean direct() { return data.get(3) != 0; }
    public long watts(int index) {
        return PrecisionEnergyRegulator.Unit.powerLimit(PrecisionEnergyRegulator.TIERS[(int)value(index, Field.TIER)],
                value(index, Field.CURRENT));
    }
    public long value(int i, Field field) {
        int base = 4 + 7 * i;
        return switch (field) {
            case ENABLE -> data.get(base) >> 8 & 1;
            case MAINTAIN -> data.get(base) >> 9 & 1;
            case RANGE -> data.get(base) & 255;
            case TIER -> data.get(base) >> 10 & 7;
            case CURRENT -> read(base + 1, 2);
            case TARGET -> read(base + 3, 4);
            case FALLBACK -> data.get(2);
        };
    }
    private long read(int start, int size) {
        long result = 0;
        for (int j = 0; j < size; j++) result |= (data.get(start + j) & 65535L) << (16 * j);
        return result;
    }
    private void write(int start, int size, long value) {
        for (int j = 0; j < size; j++) data.set(start + j, (int)(value >>> (16 * j)) & 65535);
    }
    private void update() {
        if (device == null) return;
        data.set(0, device.signal);
        data.set(1, device.active() + 1);
        data.set(2, device.defaultOpen ? 1 : 0);
        data.set(3, device.directCharge() >= 0 ? 1 : 0);
        for (int i = 0; i < PROFILES; i++) {
            var p = device.profiles[i];
            int base = 4 + 7 * i;
            data.set(base, p.min | p.max << 4 | (p.enabled ? 256 : 0) | (p.maintain ? 512 : 0) | p.tier.ordinal() << 10);
            write(base + 1, 2, p.milliAmps);
            write(base + 3, 4, p.target);
        }
    }
    @Override public void broadcastChanges() { update(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player player) {
        return device == null || !device.isRemoved() && player.level() == device.getLevel()
                && player.canInteractWithBlock(device.getBlockPos(), 4.0)
                && player.level().getBlockEntity(device.getBlockPos()) == device;
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    public void edit(int index, Field field, long value) {
        PacketDistributor.sendToServer(new Edit(containerId, index, field, value));
    }
    private record Edit(int menu, int index, Field field, long value) implements CustomPacketPayload {
        private static final Type<Edit> TYPE = new Type<>(ResourceLocation.parse("orionstech:energy_regulator_edit"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeVarInt(packet.menu);
            buf.writeVarInt(packet.index);
            buf.writeEnum(packet.field);
            buf.writeVarLong(packet.value);
        }, buf -> new Edit(buf.readVarInt(), buf.readVarInt(), buf.readEnum(Field.class), buf.readVarLong()));
        @Override public Type<?> type() { return TYPE; }
        void apply(Player player) {
            if (!(player.containerMenu instanceof EnergyRegulatorMenu opened) || opened.containerId != menu
                    || opened.device == null || !opened.stillValid(player) || !player.mayBuild() || player.isSpectator()
                    || index < 0 || index >= PROFILES || value < 0) return;
            var unit = opened.device;
            var p = unit.profiles[index];
            switch (field) {
                case ENABLE -> p.enabled = value == 1;
                case FALLBACK -> unit.defaultOpen = value == 1;
                case MAINTAIN -> p.maintain = value == 1;
                case RANGE -> {
                    if (value > 255 || (value & 15) > (value >> 4)) return;
                    p.min = (int)value & 15;
                    p.max = (int)value >> 4;
                }
                case TIER -> {
                    if (value >= PrecisionEnergyRegulator.TIERS.length) return;
                    p.tier = PrecisionEnergyRegulator.TIERS[(int)value];
                }
                case CURRENT -> {
                    if (value > Integer.MAX_VALUE) return;
                    p.milliAmps = (int)value;
                }
                case TARGET -> p.target = value;
            }
            unit.setChanged();
            opened.broadcastChanges();
        }
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Edit.TYPE, Edit.CODEC,
                (packet, context) -> context.enqueueWork(() -> packet.apply(context.player())));
    }
}
