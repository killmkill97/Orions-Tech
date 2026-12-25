package dev.oriontech.neoforge.heat;

import dev.oriontech.neoforge.registry.ModMenus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class HeatMonitor extends Item {
    private static final String SETTINGS = "orionstech:heat_plan";

    public HeatMonitor() { super(new Properties().stacksTo(1)); }

    private void open(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer server)) return;
        ItemStack stack = server.getItemInHand(hand);
        var catalog = new java.util.TreeMap<String, Coolants.Properties>();
        Coolants.entries().forEach((fluid, stats) -> catalog.put(BuiltInRegistries.FLUID.getKey(fluid).toString(), stats));
        if (catalog.isEmpty() || catalog.size() > 1024) {
            server.displayClientMessage(net.minecraft.network.chat.Component.translatable("monitor.orionstech.catalog_error"), true);
            return;
        }
        String fallback = catalog.containsKey("minecraft:water") ? "minecraft:water" : catalog.firstKey();
        var saved = HeatPlan.decode(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString(SETTINGS));
        HeatPlan plan = saved == null ? HeatPlan.initial(fallback) : catalog.containsKey(saved.fluid()) ? saved
                : new HeatPlan(fallback, saved.pipes(), saved.sources(), saved.sinks());
        UUID session = UUID.randomUUID();
        server.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, hand, session, stack, plan, catalog),
                stack.getHoverName()), buffer -> {
            buffer.writeEnum(hand);
            buffer.writeUUID(session);
            buffer.writeUtf(plan.encode(), HeatPlan.MAX_LENGTH);
            buffer.writeVarInt(catalog.size());
            catalog.forEach((key, stats) -> {
                buffer.writeUtf(key, 256);
                buffer.writeDouble(stats.conductivity()).writeDouble(stats.specificHeat());
                buffer.writeDouble(stats.minimum()).writeDouble(stats.maximum()).writeDouble(stats.failure());
            });
        });
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        open(player, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() == null) return InteractionResult.PASS;
        open(context.getPlayer(), context.getHand());
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    public static final class Menu extends AbstractContainerMenu {
        private final InteractionHand hand;
        private final UUID session;
        private final ItemStack stack;
        final Map<String, Coolants.Properties> catalog;
        final List<String> fluids;
        HeatPlan plan;

        public Menu(int id, Inventory inv, RegistryFriendlyByteBuf buffer) {
            this(id, buffer.readEnum(InteractionHand.class), buffer.readUUID(), null,
                    HeatPlan.decode(buffer.readUtf(HeatPlan.MAX_LENGTH)), readCatalog(buffer));
        }

        private static Map<String, Coolants.Properties> readCatalog(RegistryFriendlyByteBuf b) {
            int count = b.readVarInt();
            if (count <= 0 || count > 1024) throw new IllegalArgumentException("Invalid coolant catalog");
            var result = new LinkedHashMap<String, Coolants.Properties>();
            for (int i = 0; i < count; i++)
                result.put(b.readUtf(256), new Coolants.Properties(b.readDouble(), b.readDouble(),
                        b.readDouble(), b.readDouble(), b.readDouble()));
            return result;
        }

        private Menu(int id, InteractionHand hand, UUID session, ItemStack stack, HeatPlan plan,
                     Map<String, Coolants.Properties> catalog) {
            super(ModMenus.HEAT_MONITOR.get(), id);
            this.hand = hand;
            this.session = session;
            this.stack = stack;
            this.plan = plan;
            this.catalog = catalog;
            fluids = List.copyOf(catalog.keySet());
        }

        void update(HeatPlan next) {
            if (!next.equals(plan)) {
                plan = next;
                PacketDistributor.sendToServer(new Edit(containerId, session, plan.encode()));
            }
        }

        @Override public boolean stillValid(Player player) {
            var held = player.getItemInHand(hand);
            return held.getItem() instanceof HeatMonitor && (stack == null || stack == held);
        }
        @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    }

    private record Edit(int menu, UUID session, String settings) implements CustomPacketPayload {
        static final Type<Edit> TYPE = new Type<>(ResourceLocation.parse("orionstech:heat_monitor_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.menu);
            b.writeUUID(p.session);
            b.writeUtf(p.settings, HeatPlan.MAX_LENGTH);
        }, b -> new Edit(b.readVarInt(), b.readUUID(), b.readUtf(HeatPlan.MAX_LENGTH)));

        @Override public Type<?> type() { return TYPE; }

        void apply(Player player) {
            if (player.isSpectator() || !(player.containerMenu instanceof Menu opened) || opened.containerId != menu
                    || !opened.session.equals(session) || !opened.stillValid(player)) return;
            HeatPlan next = HeatPlan.decode(settings);
            if (next == null || !opened.catalog.containsKey(next.fluid()) || next.equals(opened.plan)) return;
            opened.plan = next;
            CustomData.update(DataComponents.CUSTOM_DATA, opened.stack, tag -> tag.putString(SETTINGS, next.encode()));
            player.getInventory().setChanged();
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Edit.TYPE, Edit.CODEC,
                (packet, context) -> context.enqueueWork(() -> packet.apply(context.player())));
    }
}
