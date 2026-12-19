package dev.oriontech.neoforge.drone;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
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
    static final int MODE_ALL = -1, MODE_EXACT = -2;
    boolean editing;
    final BlockEntity host;
    final DispatchRules rules;

    public static void open(ServerPlayer player, BlockEntity host) {
        if (player.isSpectator() || !player.mayBuild()) return;
        var config = host instanceof ConfigurationHatch.Entity hatch ? hatch.rules : null;
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new DroneMenu(id, inv, host, config),
                host.getBlockState().getBlock().getName()), buf -> {
            buf.writeBlockPos(host.getBlockPos());
            buf.writeBoolean(config != null);
            if (config != null) buf.writeNbt(config.save());
        });
    }
    private DroneMenu(int id, Inventory inv, BlockEntity host, DispatchRules rules) {
        super(TYPE.get(), id);
        this.host = host;
        this.rules = rules;
        if (rules != null) {
            for (int i = 0; i < 36; i++) {
                int x = INVENTORY_X + (i % 9) * 18;
                int y = INVENTORY_Y + (i < 27 ? i / 9 * 18 : 58);
                addSlot(new Slot(inv, (i + 9) % 36, x, y) {
                    @Override public boolean isActive() { return !editing; }
                });
            }
        }
    }
    private DroneMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, inv.player.level().getBlockEntity(buf.readBlockPos()), buf.readBoolean() ? new DispatchRules() : null);
        if (rules != null) rules.load(buf.readNbt());
    }
    @Override public boolean stillValid(Player player) {
        return host != null && player.mayBuild() && !player.isSpectator() && !host.isRemoved()
                && host.getLevel() == player.level() && player.canInteractWithBlock(host.getBlockPos(), 4)
                && player.level().getBlockEntity(host.getBlockPos()) == host;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var source = slot.getItem();
        var original = source.copy();
        if (!moveItemStackTo(source, index < 27 ? 27 : 0, index < 27 ? 36 : 27, false)) return ItemStack.EMPTY;
        if (source.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, source);
        return original;
    }

    @Override public boolean clickMenuButton(Player player, int button) {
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
                if (p.slot == MODE_ALL) menu.rules.requireAll = p.data.getBoolean("Enabled");
                else if (p.slot == MODE_EXACT) menu.rules.exact = p.data.getBoolean("Enabled");
                else {
                    if (p.slot < 0 || p.slot >= DispatchRules.SIZE) return;
                    var rule = DispatchRules.Rule.read(p.data);
                    if (!p.data.isEmpty() && (rule == null || !rule.resource().valid())) return;
                    menu.rules.slots[p.slot] = rule;
                }
                menu.host.setChanged();
            }
        }));
    }
}
