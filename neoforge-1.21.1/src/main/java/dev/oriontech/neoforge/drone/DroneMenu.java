package dev.oriontech.neoforge.drone;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
import dev.spacedcore.snet.MissionStation;
import dev.spacedcore.snet.Logistics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.IContainerFactory;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class DroneMenu extends AbstractContainerMenu {
    public static final DeferredHolder<MenuType<?>,MenuType<DroneMenu>> TYPE =
            ModMenus.MENUS.register("drone_port", () -> new MenuType<>(
                    (IContainerFactory<DroneMenu>) DroneMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static void initialize() {}

    static final int INVENTORY_X = 26, INVENTORY_Y = 133;
    static final int MODE_ALL = -1, MODE_EXACT = -2, MODE_ONBOARD = -3;
    static final int UPGRADE = 36, BATTERY_CLICK = 1, BATTERY_HALF = 2, BATTERY_SHIFT = 3;
    private final DataSlot locked = DataSlot.standalone(), warning = DataSlot.standalone();
    private ItemStack confirmation = ItemStack.EMPTY;
    private long confirmUntil;
    boolean locked() { return locked.get() != 0; }
    boolean confirming() { return warning.get() != 0; }
    boolean editing;
    final BlockEntity host;
    final DispatchRules rules;
    final Logistics logistics;
    final DispatchRules unload = new DispatchRules();
    CompoundTag settings;

    public static void open(ServerPlayer player, BlockEntity host) {
        if (player.isSpectator() || !player.mayBuild()) return;
        var config = host instanceof ConfigurationHatch.Entity hatch ? hatch.rules
                : host instanceof MissionStation station && station.logistics != null ? station.logistics.departure : null;
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new DroneMenu(id, inv, host, config),
                host.getBlockState().getBlock().getName()), buf -> {
            buf.writeBlockPos(host.getBlockPos());
            buf.writeBoolean(config != null);
            if (config != null) {
                var data = config.save();
                if (host instanceof MissionStation station) data.put("Logistics", station.logistics.view());
                buf.writeNbt(data);
            }
        });
    }
    private DroneMenu(int id, Inventory inv, BlockEntity host, DispatchRules rules) {
        super(TYPE.get(), id);
        this.host = host;
        this.rules = rules;
        logistics = host instanceof MissionStation station ? station.logistics : null;
        if (rules != null) {
            for (int i = 0; i < 36; i++) {
                int x = INVENTORY_X + (i % 9) * 18;
                int y = INVENTORY_Y + (i < 27 ? i / 9 * 18 : 58);
                addSlot(new Slot(inv, (i + 9) % 36, x, y) {
                    @Override public boolean isActive() { return !editing; }
                });
            }
            if (logistics != null) {
                addSlot(new Slot(inv.player.level().isClientSide ? new SimpleContainer(1) : logistics.linker, 0, 190, 43) {
                    @Override public boolean isActive() { return !editing; }
                    @Override public int getMaxStackSize() { return 1; }
                    @Override public boolean mayPlace(ItemStack stack) { return Logistics.validLinker(stack); }
                });
                return;
            }
            var inventory = host instanceof ConfigurationHatch.Entity hatch && !inv.player.level().isClientSide
                    ? hatch.upgrade : new SimpleContainer(1);
            // Mutations go through the server button handler, including shift removal.
            addSlot(new Slot(inventory, 0, 190, 43) {
                @Override public boolean isActive() { return !editing; }
                @Override public boolean mayPickup(Player player) { return false; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
            addDataSlot(locked);
            addDataSlot(warning);
        }
    }
    private DroneMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, inv.player.level().getBlockEntity(buf.readBlockPos()), buf.readBoolean() ? new DispatchRules() : null);
        if (rules != null) {
            var data = buf.readNbt();
            rules.load(data);
            if (data.contains("Logistics")) {
                settings = data.getCompound("Logistics");
                unload.load(settings.getCompound("Unloading"));
            }
        }
    }
    @Override public boolean stillValid(Player player) {
        return host != null && player.mayBuild() && !player.isSpectator() && !host.isRemoved()
                && host.getLevel() == player.level() && player.canInteractWithBlock(host.getBlockPos(), 4)
                && player.level().getBlockEntity(host.getBlockPos()) == host;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || index == UPGRADE && logistics == null || !stillValid(player)) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var source = slot.getItem();
        var original = source.copy();
        if (logistics != null && (index == UPGRADE || Logistics.validLinker(source))) {
            if (!(index == UPGRADE ? moveItemStackTo(source, 0, UPGRADE, true)
                    : moveItemStackTo(source, UPGRADE, UPGRADE + 1, false))) return ItemStack.EMPTY;
        } else if (ConfigurationHatch.Entity.battery(source)) {
            if (!(host instanceof ConfigurationHatch.Entity hatch) || hatch.locked() || locked()
                    || !install(hatch, source, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(source, index < 27 ? 27 : 0, index < 27 ? 36 : 27, false)) return ItemStack.EMPTY;
        if (source.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, source);
        return original;
    }

    private void cancelConfirmation() {
        confirmation = ItemStack.EMPTY;
        warning.set(0);
    }

    @Override public void broadcastChanges() {
        if (host instanceof ConfigurationHatch.Entity hatch && hatch.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            locked.set(hatch.locked() ? 1 : 0);
            if (confirming() && (locked() || level.getGameTime() > confirmUntil
                    || !ItemStack.matches(confirmation, hatch.upgrade.getItem(0)))) cancelConfirmation();
        }
        super.broadcastChanges();
    }

    private boolean install(ConfigurationHatch.Entity hatch, ItemStack stack, boolean one) {
        if (!ConfigurationHatch.Entity.battery(stack)) return false;
        var slot = getSlot(UPGRADE);
        var old = slot.getItem();
        if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, stack)) return false;
        int moved = Math.min(one ? 1 : stack.getCount(), 64 - old.getCount());
        if (moved <= 0) return false;
        slot.set(stack.copyWithCount(old.getCount() + moved));
        stack.shrink(moved);
        if (hatch.getLevel() instanceof net.minecraft.server.level.ServerLevel) {
            cancelConfirmation();
            hatch.batteryChanged();
        }
        return true;
    }

    private boolean batteryClick(ServerPlayer player, ConfigurationHatch.Entity hatch, int button) {
        if (hatch.locked()) {
            cancelConfirmation();
            player.displayClientMessage(Component.translatable("drone.orionstech.locked"), true);
            return false;
        }
        if (!getCarried().isEmpty()) return install(hatch, getCarried(), button == BATTERY_HALF);
        var stack = hatch.upgrade.getItem(0);
        if (stack.isEmpty()) return false;
        long time = player.level().getGameTime();
        if (warning.get() != button || time > confirmUntil || !ItemStack.matches(stack, confirmation)) {
            confirmation = stack.copy();
            confirmUntil = time + 100;
            warning.set(button);
            return true;
        }
        cancelConfirmation();
        if (button == BATTERY_SHIFT) {
            if (!moveItemStackTo(stack, 0, UPGRADE, true)) return false;
            if (stack.isEmpty()) hatch.upgrade.setItem(0, ItemStack.EMPTY);
        } else {
            int count = button == BATTERY_HALF ? (stack.getCount() + 1) / 2 : stack.getCount();
            setCarried(hatch.upgrade.removeItem(0, count));
        }
        hatch.batteryChanged();
        return true;
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (player instanceof ServerPlayer server && button >= BATTERY_CLICK && button <= BATTERY_SHIFT
                && stillValid(server) && host instanceof ConfigurationHatch.Entity hatch) {
            boolean result = batteryClick(server, hatch, button);
            broadcastChanges();
            return result;
        }
        if (player instanceof ServerPlayer server && button == 0 && stillValid(player)
                && host instanceof ApiMachineControllerBlockEntity port && port.drone != null) {
            DroneLinks.message(server, port.drone.unlink(server.serverLevel()) ? "unlinked" : "busy");
            return true;
        }
        return false;
    }

    // Wheel and text edits replace just one ghost slot, never another player's other edits.
    record Edit(int id, int slot, CompoundTag data) implements CustomPacketPayload {
        static final Type<Edit> TYPE = new Type<>(ResourceLocation.parse("orionstech:drone_config"));
        static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC = StreamCodec.of(
                (buf,p) -> {buf.writeVarInt(p.id); buf.writeByte(p.slot); buf.writeNbt(p.data);},
                buf -> new Edit(buf.readVarInt(), buf.readByte(), buf.readNbt()));
        @Override public Type<Edit> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Edit.TYPE, Edit.CODEC, (p,ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player().containerMenu instanceof DroneMenu menu && menu.containerId == p.id
                    && menu.stillValid(ctx.player()) && menu.rules != null && p.data != null && p.data.sizeInBytes() <= 4096) {
                if (menu.logistics != null && p.slot <= -4) {
                    menu.logistics.edit(p.slot, p.data);
                    return;
                }
                if (p.slot == MODE_ALL) menu.rules.requireAll = p.data.getBoolean("Enabled");
                else if (p.slot == MODE_EXACT) menu.rules.exact = p.data.getBoolean("Enabled");
                else if (p.slot == MODE_ONBOARD) menu.rules.onboard = p.data.getBoolean("Enabled");
                else {
                    boolean unloading = menu.logistics != null && p.slot >= DispatchRules.SIZE;
                    int index = unloading ? p.slot - DispatchRules.SIZE : p.slot;
                    if (index < 0 || index >= DispatchRules.SIZE) return;
                    var rule = DispatchRules.Rule.read(p.data);
                    if (!p.data.isEmpty() && (rule == null || !rule.resource().valid())) return;
                    (unloading ? menu.logistics.unload : menu.rules).slots[index] = rule;
                }
                menu.host.setChanged();
            }
        }));
    }
}
