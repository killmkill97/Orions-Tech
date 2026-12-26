package dev.spacedcore.rocket;

import dev.oriontech.neoforge.drone.DispatchRules;
import dev.oriontech.neoforge.drone.DispatchRules.*;
import dev.spacedcore.block.RocketLoaderBlock;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.snet.Logistics;
import net.minecraft.world.level.block.Block;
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

    // A relay can forward cargo without unloading it. Inspect only loaded block entities
    // around this pad, and wait if any relevant chunk is not yet available.
    private Remainder unlistedCargo(Logistics station, Block loader) {
        if (!station.alwaysReturn || !(rocket.level() instanceof ServerLevel level)) return Remainder.WAIT;
        var pad = rocket.pad();
        if (pad == null) return Remainder.WAIT;
        for (int cx = (pad.minX() - 1) >> 4; cx <= (pad.maxX() + 1) >> 4; cx++) {
            for (int cz = (pad.minZ() - 1) >> 4; cz <= (pad.maxZ() + 1) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) return Remainder.WAIT;
                for (var be : chunk.getBlockEntities().values()) {
                    var state = be.getBlockState();
                    if (!state.is(loader) || RocketLoaderBlock.isLoading(state)) continue;
                    var pos = be.getBlockPos();
                    int dx = Math.max(pad.minX() - pos.getX(), pos.getX() - pad.maxX());
                    int dz = Math.max(pad.minZ() - pos.getZ(), pos.getZ() - pad.maxZ());
                    if (Math.max(0, dx) + Math.max(0, dz) + Math.abs(pos.getY() - pad.y()) != 1
                            || pos.getY() < pad.y()) continue;
                    var result = RocketStructure.findPad(level, pos, true);
                    if (result.status() == RocketStructure.Status.UNLOADED || pad.equals(result.pad())) return Remainder.WAIT;
                }
            }
        }
        return Remainder.RETURN;
    }

    private boolean pending(Logistics station, ItemStack item, FluidStack fluid, Remainder fallback) {
        return switch (station.unload.remainder(item, fluid, fallback)) {
            case WAIT -> true;
            case RETRY -> unloadTicks < 40;
            case RETURN -> false;
        };
    }

    // An ion ship's cells power its engines. Only explicit FE rules treat them as freight.
    private boolean energyIsCargo(DispatchRules rules) {
        if (!rocket.ionPowered()) return true;
        for (var rule : rules.slots) {
            if (rule != null && rule.resource().energy()) return true;
        }
        return false;
    }

    private boolean unloadPending(Logistics station) {
        if (energy > 0 && energyIsCargo(station.unload) && pending(station, null, null, Remainder.WAIT)) return true;
        Remainder items = null, fluids = null;
        for (int i = 0; i < rocket.cargoSlotCount(); i++) {
            var stack = rocket.cargoItem(i);
            if (stack.isEmpty()) continue;
            if (items == null) items = unlistedCargo(station, NFContent.ROCKET_ITEM_LOADER.get());
            if (pending(station, stack, null, items)) return true;
        }
        for (int i = 0; i < rocket.fluidTankGroupCount(); i++) {
            var fluid = rocket.fluidTankGroupFluid(i);
            if (fluid.isEmpty()) continue;
            if (fluids == null) fluids = unlistedCargo(station, NFContent.ROCKET_FLUID_LOADER.get());
            if (pending(station, null, fluid, fluids)) return true;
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
        if (!station.host.force && !rocket.hasInfiniteFuel() && rocket.fuelMillibuckets() < station.minFuel) return false;
        boolean specified = false, any = false;
        for (var rule : station.departure.slots) {
            if (rule == null) continue;
            specified = true;
            boolean enough = count(rule.resource()) >= rule.amount();
            if (!enough && station.departure.requireAll) return false;
            any |= enough;
        }
        if (specified) return any;
        if (energy > 0 && !rocket.ionPowered()) return true;
        for (int i = 0; i < rocket.cargoSlotCount(); i++) if (!rocket.cargoItem(i).isEmpty()) return true;
        for (int i = 0; i < rocket.fluidTankGroupCount(); i++) if (!rocket.fluidTankGroupFluid(i).isEmpty()) return true;
        return false;
    }

    long allow(ItemStack item, FluidStack fluid, long requested) {
        if (rocket.flying()) return 0;
        var station = station();
        if (station == null) return requested;
        if (item == null && fluid == null && rocket.ionPowered()) {
            // Never refill a cell while the receiving dock is trying to drain it.
            if (arriving && !unloaded && energyIsCargo(station.unload)) return 0;
            if (!energyIsCargo(station.departure) || arriving && station.alwaysReturn) return requested;
        }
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
        if (station == null) return true;
        if (item == null && fluid == null && !energyIsCargo(station.unload)) return false;
        return arriving && !unloaded && station.unload.remainder(item, fluid) != Remainder.RETURN;
    }

    void consumeDriveEnergy(long amount) {
        if (amount <= 0 || energy < amount) throw new IllegalStateException("Invalid ion drive energy debit");
        energy -= amount;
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
