package dev.oriontech.neoforge.battery;

import dev.oriontech.neoforge.registry.ModMenus;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import static dev.oriontech.neoforge.battery.BatteryBufferBlockEntity.SLOTS;

public final class BatteryBufferMenu extends AbstractContainerMenu {
    private static final int STORED = 0, CAPACITY = 4, RESERVE = 8, VOLTAGE = 12, AMPS = 13, PAUSED = 14;
    private final SimpleContainerData data = new SimpleContainerData(15);
    private final BatteryBufferBlockEntity buffer;
    private final Container storage;

    public BatteryBufferMenu(int id, Inventory player) {
        this(id, player, null);
    }

    BatteryBufferMenu(int id, Inventory player, BatteryBufferBlockEntity buffer) {
        super(ModMenus.BATTERY_BUFFER.get(), id);
        this.buffer = buffer;
        storage = buffer == null ? new SimpleContainer(SLOTS) : buffer.inventory();
        for (int i = 0; i < SLOTS; i++) {
            addSlot(new Slot(storage, i, 71 + 18 * (i % 2), 20 + 18 * (i / 2)) {
                @Override public int getMaxStackSize() { return 1; }
                @Override public boolean mayPlace(ItemStack stack) { return BatteryBufferBlockEntity.accepts(stack); }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(player, 9 + row * 9 + col, 8 + 18 * col, 128 + 18 * row));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(player, col, 8 + 18 * col, 186));
        refresh();
        addDataSlots(data);
    }

    private void refresh() {
        if (buffer == null) return;
        write(STORED, buffer.stored());
        write(CAPACITY, buffer.capacity());
        write(RESERVE, buffer.reserve());
        data.set(VOLTAGE, (int)buffer.getOutputVoltage());
        data.set(AMPS, buffer.amps());
        data.set(PAUSED, MachineWorkControl.paused(buffer) ? 1 : 0);
    }

    private void write(int start, long value) {
        for (int i = 0; i < 4; i++) data.set(start + i, (int)(value >>> (16 * i)) & 0xffff);
    }

    private long read(int start) {
        long value = 0;
        for (int i = 0; i < 4; i++) value |= (data.get(start + i) & 0xffffL) << (16 * i);
        return value;
    }

    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    public long stored() { return read(STORED); }
    public long capacity() { return read(CAPACITY); }
    public long reserve() { return read(RESERVE); }
    public int voltage() { return data.get(VOLTAGE) & 0xffff; }
    public int amps() { return data.get(AMPS); }
    public boolean paused() { return data.get(PAUSED) != 0; }
    @Override public boolean stillValid(Player player) { return storage.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        if (index < SLOTS) {
            if (!moveItemStackTo(stack, SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, SLOTS, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return before;
    }
}
