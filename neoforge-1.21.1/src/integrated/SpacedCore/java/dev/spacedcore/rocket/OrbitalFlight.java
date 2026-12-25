package dev.spacedcore.rocket;

import dev.spacedcore.space.OrbitDimensions;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Immutable itinerary shared with tracking clients. Never contains cargo or player data. */
record OrbitalFlight(UUID id, int lane, GlobalPos home, GlobalPos target, boolean building,
                     boolean station, boolean homePad, boolean returning, boolean emergency) {
    boolean orbital() {
        return OrbitDimensions.isOrbit(home.dimension()) || OrbitDimensions.isOrbit(target.dimension())
                || returning || emergency;
    }

    OrbitalFlight divert(GlobalPos to, boolean emergency) {
        return new OrbitalFlight(id, lane, home, to, false, false, homePad, true, emergency);
    }

    Vec3 staging() {
        // Adjacent journeys cannot share a tracking area or a chunk ticket.
        return new Vec3((lane % 4096) * 2048 + 0.5, 480, (lane / 4096) * 2048 + 0.5);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Flight", id);
        tag.putInt("Lane", lane);
        put(tag, "Home", home);
        put(tag, "Target", target);
        tag.putBoolean("Building", building);
        tag.putBoolean("Station", station);
        tag.putBoolean("Pad", homePad);
        tag.putBoolean("Return", returning);
        tag.putBoolean("Emergency", emergency);
        return tag;
    }

    static OrbitalFlight load(CompoundTag tag) {
        if (!tag.hasUUID("Flight")) return null;
        var home = get(tag, "Home");
        var target = get(tag, "Target");
        if (home == null || target == null) return null;
        return new OrbitalFlight(tag.getUUID("Flight"), tag.getInt("Lane"), home, target,
                tag.getBoolean("Building"), tag.getBoolean("Station"), tag.getBoolean("Pad"),
                tag.getBoolean("Return"), tag.getBoolean("Emergency"));
    }

    static void put(CompoundTag tag, String key, GlobalPos pos) {
        tag.putString(key, pos.dimension().location().toString());
        tag.putLong(key + "Pos", pos.pos().asLong());
    }

    static GlobalPos get(CompoundTag tag, String key) {
        var id = ResourceLocation.tryParse(tag.getString(key));
        return id == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, id),
                BlockPos.of(tag.getLong(key + "Pos")));
    }
}
