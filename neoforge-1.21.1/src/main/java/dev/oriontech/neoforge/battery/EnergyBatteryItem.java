package dev.oriontech.neoforge.battery;

import com.mojang.serialization.Codec;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.LongSupplier;

public final class EnergyBatteryItem extends Item {
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(OrionTech.MOD_ID);
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> ENERGY =
            COMPONENTS.registerComponentType("battery_energy", builder -> builder
                    .persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> ID =
            COMPONENTS.registerComponentType("battery_id", builder -> builder
                    .persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> DISCHARGE =
            COMPONENTS.registerComponentType("battery_discharge", builder -> builder
                    .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    private final LongSupplier capacity;

    public EnergyBatteryItem(LongSupplier capacity) {
        super(new Properties().stacksTo(1));
        this.capacity = capacity;
    }

    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, context) -> new Storage(stack, (EnergyBatteryItem) stack.getItem()),
                ModItems.ENERGY_BATTERY.get(), ModItems.LARGE_ENERGY_BATTERY.get(), ModItems.ENERGY_ORB.get());
    }

    public long capacity() { return capacity.getAsLong(); }

    static long stored(ItemStack stack) {
        return Math.max(0L, stack.getOrDefault(ENERGY, 0L));
    }

    public static UUID id(ItemStack stack) { return stack.get(ID); }

    public static boolean enabled(ItemStack stack) {
        return stack.getItem() instanceof EnergyBatteryItem && stack.getOrDefault(DISCHARGE, false);
    }

    static void setEnabled(ItemStack stack, boolean enabled) {
        if (enabled) stack.set(DISCHARGE, true);
        else stack.remove(DISCHARGE);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) BatteryPayload.use(server, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() == null) return InteractionResult.PASS;
        if (context.getPlayer() instanceof ServerPlayer server) BatteryPayload.use(server, context.getHand());
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override public void inventoryTick(ItemStack stack, Level level, Entity owner, int slot, boolean selected) {
        if (owner instanceof ServerPlayer player && enabled(stack) && player.isAlive() && !player.isSpectator()) {
            BatteryDischarge.tick(player.getInventory(), slot, stack);
        }
    }

    public double charge(ItemStack stack) {
        return Math.min(1.0, (double) stored(stack) / capacity());
    }

    private static int chargePercent(long amount, long limit) {
        return amount >= limit ? 100 : Math.min(99, (int) (amount * 100.0 / limit));
    }

    public int textureStage(ItemStack stack) {
        int percent = chargePercent(stored(stack), capacity());
        if (percent <= 25) return 0;
        if (percent <= 50) return 1;
        if (percent <= 75) return 2;
        return percent < 100 ? 3 : 4;
    }

    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return (int) Math.round(13 * charge(stack)); }
    @Override public int getBarColor(ItemStack stack) { return Mth.hsvToRgb((float) charge(stack) / 3, 1, 1); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        var format = NumberFormat.getIntegerInstance(Locale.ROOT);
        long amount = stored(stack);
        long limit = capacity();
        int percent = chargePercent(amount, limit);
        lines.add(Component.translatable("tooltip.orionstech.battery.charge",
                format.format(amount), format.format(limit), percent)
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.orionstech.battery.mode", BatteryPayload.state(enabled(stack))));
        lines.add(Component.translatable("tooltip.orionstech.battery.controls").withStyle(ChatFormatting.GRAY));
    }

    private record Storage(ItemStack stack, EnergyBatteryItem item) implements IEnergyStorage {
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return true; }
        @Override public int getEnergyStored() { return (int) Math.min(Integer.MAX_VALUE, stored(stack)); }
        @Override public int getMaxEnergyStored() { return (int) Math.min(Integer.MAX_VALUE, item.capacity()); }

        @Override public int receiveEnergy(int requested, boolean simulate) {
            if (requested <= 0 || stack.getCount() != 1) return 0;
            long before = stored(stack);
            int accepted = (int) Math.min(requested, Math.max(0L, item.capacity() - before));
            if (!simulate && accepted > 0) stack.set(ENERGY, before + accepted);
            return accepted;
        }

        @Override public int extractEnergy(int requested, boolean simulate) {
            if (requested <= 0 || stack.getCount() != 1) return 0;
            long before = stored(stack);
            int extracted = (int) Math.min(requested, before);
            if (!simulate && extracted > 0) {
                if (before == extracted) stack.remove(ENERGY);
                else stack.set(ENERGY, before - extracted);
            }
            return extracted;
        }
    }
}
