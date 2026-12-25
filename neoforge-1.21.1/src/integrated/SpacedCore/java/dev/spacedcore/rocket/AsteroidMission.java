package dev.spacedcore.rocket;

import dev.spacedcore.space.AsteroidBelt;
import dev.spacedcore.space.SpaceSavedData;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;

/** Runs between the normal orbital ascent and the return to the launch pad. */
public final class AsteroidMission {
    // Only the first three stages are stored in the orbital mission NBT.
    public enum Stage { OUTBOUND, MINING, RETURN, ASCENT, LANDING }
    private final UUID target;
    private UUID flightId = UUID.randomUUID();
    private final double routeMetres;
    private long travelTicks;
    private Stage stage;
    private long ticks;
    private AsteroidCargo cargo;

    AsteroidMission(UUID target, long travelTicks, double routeMetres) {
        this.routeMetres = routeMetres;
        this.target = target;
        this.travelTicks = travelTicks;
        this.stage = Stage.OUTBOUND;
        this.ticks = travelTicks;
    }

    public record Flight(UUID id, UUID target, Stage stage, long travelTicks, long distance, ResourceKey<Level> origin) {
        public boolean canRecall() { return stage != Stage.RETURN && stage != Stage.LANDING; }
        public double progress(long elapsed) {
            double ticks = switch (stage) {
                case ASCENT, LANDING -> 0;
                case MINING -> travelTicks;
                case OUTBOUND -> (double) distance + elapsed;
                case RETURN -> (double) distance - elapsed;
            };
            return Math.clamp(ticks / travelTicks, 0.0, 1.0);
        }
    }

    Flight flight(Stage visibleStage, ResourceKey<Level> origin) {
        long distance = switch (visibleStage) {
            case ASCENT, LANDING -> 0;
            case MINING -> travelTicks;
            case OUTBOUND -> travelTicks - ticks;
            case RETURN -> ticks;
        };
        return new Flight(flightId, target, visibleStage, travelTicks, distance, origin);
    }

    void recall() {
        long travelled = stage == Stage.OUTBOUND ? travelTicks - ticks : travelTicks;
        startReturn();
        ticks = Math.max(1, travelled);
    }

    UUID target() { return target; }
    int targetCode() { return (int) (target.getMostSignificantBits() >>> 32); }
    Stage stage() { return stage; }
    long secondsLeft() { return Math.ceilDiv(ticks, 20L); }

    void updateSpeed(RocketEntity rocket) {
        // Legacy saves and conventional engines use the original fixed duration.
        if (!(routeMetres > 0)) return;
        long duration = rocket.travelTicks(routeMetres, travelTicks);
        if (duration == travelTicks) return;
        if (stage != Stage.MINING) {
            ticks = Math.clamp((long) Math.ceil((double) ticks * duration / travelTicks), 1L, duration);
        }
        travelTicks = duration;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Target", target);
        tag.putUUID("Flight", flightId);
        tag.putDouble("RouteMetres", routeMetres);
        tag.putLong("Travel", travelTicks);
        tag.putInt("Stage", stage.ordinal());
        tag.putLong("Ticks", ticks);
        return tag;
    }

    static AsteroidMission load(CompoundTag tag) {
        if (!tag.hasUUID("Target")) return null;
        var mission = new AsteroidMission(tag.getUUID("Target"), Math.max(1L, tag.getLong("Travel")),
                tag.getDouble("RouteMetres"));
        if (tag.hasUUID("Flight")) mission.flightId = tag.getUUID("Flight");
        mission.stage = Stage.values()[Math.clamp(tag.getInt("Stage"), 0, Stage.RETURN.ordinal())];
        mission.ticks = Math.max(1L, tag.getLong("Ticks"));
        return mission;
    }

    boolean prepare(Collection<? extends List<ItemStack>> bays, AsteroidBelt.Body body) {
        cargo = new AsteroidCargo(bays, body.type());
        return !cargo.full();
    }

    boolean tick(ServerLevel level, RocketEntity rocket, int drills, Collection<? extends List<ItemStack>> bays) {
        if (--ticks > 0) return false;
        if (stage == Stage.RETURN) return true;
        var belt = SpaceSavedData.asteroidBelt(level);
        var body = belt.get(target);
        if (body == null || !body.scanned() || body.exhausted() || drills == 0) return startReturn();
        // Rebuild the transient slot index after a save/load.
        if (cargo == null && !prepare(bays, body)) return startReturn();
        if (stage == Stage.OUTBOUND) {
            stage = Stage.MINING;
        } else {
            int attempts = 0;
            boolean changed = false;
            do {
                changed |= cargo.mine(level.getRandom());
                attempts++;
            } while (attempts < drills && attempts < body.remaining() && !cargo.full());
            belt.mined(body, attempts);
            if (changed) rocket.markMinedCargoChanged();
            if (attempts == body.remaining() || cargo.full()) return startReturn();
        }
        ticks = body.miningTicks();
        return false;
    }

    private boolean startReturn() {
        cargo = null;
        stage = Stage.RETURN;
        ticks = travelTicks;
        return false;
    }
}
