package dev.spacedcore.rocket;

import dev.spacedcore.space.AsteroidBelt;
import dev.spacedcore.space.SpaceSavedData;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** Runs between the normal orbital ascent and the return to the launch pad. */
public final class AsteroidMission {
    // Only the first three stages are stored in the orbital mission NBT.
    public enum Stage { OUTBOUND, MINING, RETURN, ASCENT, LANDING }
    private final UUID target;
    private UUID flightId = UUID.randomUUID();
    private final int travelTicks;
    private Stage stage;
    private int ticks;
    private AsteroidCargo cargo;

    AsteroidMission(UUID target, int travelTicks) {
        this.target = target;
        this.travelTicks = travelTicks;
        this.stage = Stage.OUTBOUND;
        this.ticks = travelTicks;
    }

    public record Flight(UUID id, UUID target, Stage stage, int travelTicks, int distance) {
        public boolean canRecall() { return stage != Stage.RETURN && stage != Stage.LANDING; }
        public double progress(long elapsed) {
            long ticks = switch (stage) {
                case ASCENT, LANDING -> 0;
                case MINING -> travelTicks;
                case OUTBOUND -> distance + elapsed;
                case RETURN -> distance - elapsed;
            };
            return Math.clamp((double) ticks / travelTicks, 0.0, 1.0);
        }
    }

    Flight flight(Stage visibleStage) {
        int distance = switch (visibleStage) {
            case ASCENT, LANDING -> 0;
            case MINING -> travelTicks;
            case OUTBOUND -> travelTicks - ticks;
            case RETURN -> ticks;
        };
        return new Flight(flightId, target, visibleStage, travelTicks, distance);
    }

    void recall() {
        int travelled = stage == Stage.OUTBOUND ? travelTicks - ticks : travelTicks;
        startReturn();
        ticks = Math.max(1, travelled);
    }

    UUID target() { return target; }
    int targetCode() { return (int) (target.getMostSignificantBits() >>> 32); }
    Stage stage() { return stage; }
    int secondsLeft() { return Math.ceilDiv(ticks, 20); }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Target", target);
        tag.putUUID("Flight", flightId);
        tag.putInt("Travel", travelTicks);
        tag.putInt("Stage", stage.ordinal());
        tag.putInt("Ticks", ticks);
        return tag;
    }

    static AsteroidMission load(CompoundTag tag) {
        if (!tag.hasUUID("Target")) return null;
        var mission = new AsteroidMission(tag.getUUID("Target"), Math.max(1, tag.getInt("Travel")));
        if (tag.hasUUID("Flight")) mission.flightId = tag.getUUID("Flight");
        mission.stage = Stage.values()[Math.clamp(tag.getInt("Stage"), 0, Stage.RETURN.ordinal())];
        mission.ticks = Math.max(1, tag.getInt("Ticks"));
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
