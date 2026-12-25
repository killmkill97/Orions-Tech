package dev.spacedcore.snet;

import dev.oriontech.neoforge.drone.DispatchRules;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.rocket.RocketStructure;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** A station supplies a route, while each ship owns its cargo and arrival phase. */
public final class Logistics {
    private static long revision;
    public static long revision() { return revision; }
    static void invalidate() { revision++; }

    public final MissionStation host;
    public final DispatchRules departure = new DispatchRules(), unload = new DispatchRules();
    public final Set<BlockPos> selected = new HashSet<>();
    public boolean alwaysReturn;
    public int minFuel;
    public final SimpleContainer linker = new SimpleContainer(1) {
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return validLinker(stack); }
    };

    Logistics(MissionStation station) {
        host = station;
        linker.addListener(c -> host.setChanged());
    }

    public static boolean validLinker(ItemStack stack) {
        return stack.is(NFContent.ROCKET_LINKER.get()) && RocketLinkerItem.station(stack).isPresent();
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("Departure", departure.save());
        tag.put("Unloading", unload.save());
        tag.putBoolean("AlwaysReturn", alwaysReturn);
        tag.putInt("MinFuel", minFuel);
        tag.putLongArray("Docks", selected.stream().mapToLong(BlockPos::asLong).toArray());
        if (!linker.isEmpty()) tag.put("DestinationLinker", linker.getItem(0).save(registries));
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        departure.load(tag.getCompound("Departure"));
        unload.load(tag.getCompound("Unloading"));
        alwaysReturn = tag.getBoolean("AlwaysReturn");
        minFuel = Math.max(0, tag.getInt("MinFuel"));
        selected.clear();
        for (long pos : tag.getLongArray("Docks")) selected.add(BlockPos.of(pos));
        linker.setItem(0, ItemStack.parseOptional(registries, tag.getCompound("DestinationLinker")));
    }

    public CompoundTag view() {
        var tag = new CompoundTag();
        tag.put("Unloading", unload.save());
        tag.putBoolean("Enabled", host.enabled);
        tag.putBoolean("Force", host.force);
        tag.putBoolean("AlwaysReturn", alwaysReturn);
        tag.putInt("Priority", host.priority);
        tag.putInt("MinFuel", minFuel);
        var docks = new ListTag();
        if (host.getLevel() instanceof ServerLevel server) {
            for (var dock : MissionStation.fleet(server, SNet.at(server, host.getBlockPos()))) {
                var row = new CompoundTag();
                row.putLong("Pos", dock.pos().asLong());
                row.putString("Name", dock.name().isBlank() ? dock.pos().toShortString() : dock.name());
                row.putBoolean("Selected", selected.contains(dock.pos()));
                docks.add(row);
            }
        }
        tag.put("Docks", docks);
        return tag;
    }

    public void edit(int action, CompoundTag data) {
        if (!(host.getLevel() instanceof ServerLevel server)) return;
        switch (action) {
            case -4 -> host.enabled = data.getBoolean("Enabled");
            case -5 -> host.force = data.getBoolean("Enabled");
            case -6 -> alwaysReturn = data.getBoolean("Enabled");
            case -7 -> host.priority = Math.clamp(data.getInt("Priority"), -999, 999);
            case -8 -> minFuel = Math.max(0, data.getInt("MinFuel"));
            case -9 -> {
                BlockPos pos = BlockPos.of(data.getLong("Pos"));
                if (!data.getBoolean("Selected")) selected.remove(pos);
                else if (SNet.at(server, host.getBlockPos()).assemblers.contains(pos)) selected.add(pos);
            }
            default -> { return; }
        }
        invalidate();
        host.setChanged();
    }

    // Look up the policy before the first loader tick, including after a chunk reload.
    public static Logistics at(ServerLevel level, RocketStructure.Pad pad) {
        if (pad == null) return null;
        Logistics best = null;
        for (var side : Direction.Plane.HORIZONTAL) {
            boolean x = side.getAxis() == Direction.Axis.X;
            int fixed = x ? (side == Direction.EAST ? pad.maxX() : pad.minX())
                    : (side == Direction.SOUTH ? pad.maxZ() : pad.minZ());
            for (int i = x ? pad.minZ() : pad.minX(); i <= (x ? pad.maxZ() : pad.maxX()); i++) {
                var pos = new BlockPos(x ? fixed : i, pad.y(), x ? i : fixed).relative(side);
                if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(NFContent.ROCKET_ASSEMBLER.get())) continue;
                for (var station : MissionStation.ordered(level, SNet.at(level, pos))) {
                    var candidate = station.logistics;
                    if (candidate == null || !candidate.selected.contains(pos)) continue;
                    if (!pad.equals(RocketStructure.findPad(level, pos, false).pad())) continue;
                    if (best == null || station.priority > best.host.priority) best = candidate;
                    break;
                }
            }
        }
        return best;
    }

    void run(ServerLevel level, SNet net) {
        if (selected.isEmpty()) return;
        for (var dock : MissionStation.fleet(level, net)) {
            RocketEntity rocket = dock.rocket();
            if (!selected.contains(dock.pos()) || rocket == null || rocket.flying() || rocket.isVehicle()
                    || rocket.freight.station() != this || !rocket.freight.ready(this)) continue;
            var route = linker.getItem(0);
            if (validLinker(route)) rocket.launchFreight(route, host.force);
        }
    }
}
