package dev.spacedcore.rocket;

import dev.oriontech.neoforge.drone.DispatchRules.*;
import dev.spacedcore.snet.Logistics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RocketFreight {
    private final RocketEntity rocket;
    private Logistics cached;
    private long checkAt, revision;
    private long energy;
    long capacity;
    ItemStack route = ItemStack.EMPTY;
    boolean forced;
    private boolean arriving, unloaded;
    private int unloadTicks;
    private long idleAfter;

    // Keep the dock ticking through handoff. Blocked shipments must not pin an empty dimension forever.
    void activity() {
        if (arriving && rocket.level() instanceof ServerLevel server) {
            long now = server.getGameTime();
            if (idleAfter - now <= 80) {
                idleAfter = now + 120;
                OrbitalFlights.prepare(server, net.minecraft.core.GlobalPos.of(server.dimension(), rocket.blockPosition()), rocket.getUUID());
            }
        }
    }

    boolean docking() {
        return arriving && idleAfter > rocket.level().getGameTime();
    }

    RocketFreight(RocketEntity rocket) { this.rocket = rocket; }

    public Logistics station() {
        if (rocket.flying() || !(rocket.level() instanceof ServerLevel level) || !rocket.dockedAt(rocket.pad())) return null;
        if (revision != Logistics.revision() || level.getGameTime() >= checkAt || cached != null && (cached.host.isRemoved() || !cached.host.enabled)) {
            cached = Logistics.at(level, rocket.pad());
            revision = Logistics.revision();
            checkAt = level.getGameTime() + 20;
        }
        return cached;
    }

    boolean active() { return !route.isEmpty(); }

    void landed() {
        forced = false;
        if (!active()) return;
        route = ItemStack.EMPTY;
        arriving = true;
        unloaded = false;
        unloadTicks = 0;
        activity();
        checkAt = 0;
    }

    void departed() {
        arriving = unloaded = false;
        cached = null;
        checkAt = 0;
    }

    private long count(Resource key) {
        if (key.energy()) return energy;
        long total = 0;
        if (key.fluid()) {
            for (int i = 0; i < rocket.fluidTankGroupCount(); i++) {
                var fluid = rocket.fluidTankGroupFluid(i);
                if (key.matches(fluid)) total += fluid.getAmount();
            }
        } else {
            for (int i = 0; i < rocket.cargoSlotCount(); i++) {
                var stack = rocket.cargoItem(i);
                if (key.matches(stack)) total += stack.getCount();
            }
        }
        return total;
    }

    private boolean pending(Logistics station, ItemStack item, FluidStack fluid) {
        return switch (station.unload.remainder(item, fluid)) {
            case WAIT -> true;
            case RETRY -> unloadTicks < 40;
            case RETURN -> false;
        };
    }

    private boolean unloadPending(Logistics station) {
        if (energy > 0 && pending(station, null, null)) return true;
        for (int i = 0; i < rocket.cargoSlotCount(); i++) {
            var stack = rocket.cargoItem(i);
            if (!stack.isEmpty() && pending(station, stack, null)) return true;
        }
        for (int i = 0; i < rocket.fluidTankGroupCount(); i++) {
            var fluid = rocket.fluidTankGroupFluid(i);
            if (!fluid.isEmpty() && pending(station, null, fluid)) return true;
        }
        return false;
    }

    public boolean ready(Logistics station) {
        if (arriving && !unloaded) {
            if (unloadPending(station)) {
                unloadTicks = Math.min(40, unloadTicks + 20);
                return false;
            }
            unloaded = true;
        }
        if (arriving && station.alwaysReturn) return true;
        if (!station.host.force && !rocket.hasInfiniteFuel() && rocket.fuelUnits() / 2 < station.minFuel) return false;
        boolean specified = false, any = false;
        for (var rule : station.departure.slots) {
            if (rule == null) continue;
            specified = true;
            boolean enough = count(rule.resource()) >= rule.amount();
            if (!enough && station.departure.requireAll) return false;
            any |= enough;
        }
        if (specified) return any;
        if (energy > 0) return true;
        for (int i = 0; i < rocket.cargoSlotCount(); i++) if (!rocket.cargoItem(i).isEmpty()) return true;
        for (int i = 0; i < rocket.fluidTankGroupCount(); i++) if (!rocket.fluidTankGroupFluid(i).isEmpty()) return true;
        return false;
    }

    long allow(ItemStack item, FluidStack fluid, long requested) {
        if (rocket.flying()) return 0;
        var station = station();
        if (station == null) return requested;
        if (arriving && (!unloaded || station.alwaysReturn)) return 0;
        if (!station.departure.exact) return requested;
        long allowed = requested;
        boolean matched = false;
        for (var rule : station.departure.slots) {
            if (rule == null) continue;
            var key = rule.resource();
            if (!(item != null ? key.matches(item) : fluid != null ? key.matches(fluid) : key.energy())) continue;
            matched = true;
            allowed = Math.min(allowed, Math.max(0, rule.amount() - count(key)));
        }
        return matched ? allowed : 0;
    }

    boolean mayUnload(ItemStack item, FluidStack fluid) {
        if (rocket.flying()) return false;
        var station = station();
        return station == null || arriving && !unloaded && station.unload.remainder(item, fluid) != Remainder.RETURN;
    }

    public long energy() { return energy; }
    public long capacity() { return capacity; }
    public long transfer(boolean load, long amount, boolean simulate) {
        if (amount <= 0 || rocket.flying() || rocket.level().isClientSide) return 0;
        long delta = load ? allow(null, null, Math.min(amount, capacity - energy))
                : mayUnload(null, null) ? Math.min(energy, amount) : 0;
        if (!simulate && delta > 0) {
            energy += load ? delta : -delta;
            activity();
        }
        return delta;
    }

    void save(CompoundTag tag) {
        tag.putLong("CargoFE", energy);
        if (active()) tag.put("Route", route.save(rocket.registryAccess()));
        tag.putBoolean("Forced", forced);
        tag.putBoolean("Arriving", arriving);
        tag.putBoolean("Unloaded", unloaded);
        tag.putInt("UnloadTicks", unloadTicks);
        if (docking()) tag.putLong("DockUntil", idleAfter);
    }

    void read(CompoundTag tag) {
        energy = Math.clamp(tag.getLong("CargoFE"), 0L, capacity);
        route = ItemStack.parseOptional(rocket.registryAccess(), tag.getCompound("Route"));
        forced = tag.getBoolean("Forced");
        arriving = tag.getBoolean("Arriving");
        unloaded = tag.getBoolean("Unloaded");
        unloadTicks = tag.getInt("UnloadTicks");
        idleAfter = Math.min(tag.getLong("DockUntil"), rocket.level().getGameTime() + 120);
        checkAt = 0;
        cached = null;
    }
}
