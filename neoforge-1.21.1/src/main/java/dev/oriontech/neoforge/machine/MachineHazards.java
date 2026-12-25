package dev.oriontech.neoforge.machine;

import static dev.oriontech.neoforge.machine.MachineHazardConfig.*;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.oriontech.neoforge.battery.TurboChargerBlockEntity;
import dev.oriontech.neoforge.boiler.BoilerBlockEntity;
import dev.oriontech.neoforge.diode.DiodeBlockEntity;
import dev.oriontech.neoforge.generator.GeneratorBlockEntity;
import dev.oriontech.neoforge.grid.GridController;
import dev.oriontech.neoforge.laser.StoredHatchPower;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModCnc;
import dev.oriontech.neoforge.registry.ModS7Entities;
import dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity;
import dev.oriontech.neoforge.transformer.TransformerBlockEntity;
import dev.spacedcore.block.entity.ObservatoryBlockEntity;
import dev.spacedcore.block.entity.RoomControllerBlockEntity;
import dev.spacedcore.rocket.RocketFacilityBlockEntity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Server-only checks. Passive transformers and hatches do not need block entity tickers. */
@EventBusSubscriber(modid = "orionstech")
public final class MachineHazards {
    private static final Direction[] FACES = Direction.values();
    private static final int PERIOD = 20;
    private static final Map<ServerLevel, MachineHazards> LEVELS = new WeakHashMap<>();
    private final List<Set<BlockEntity>> buckets = new ArrayList<>(PERIOD);
    private final List<BlockEntity> work = new ArrayList<>();
    private final Set<BlockEntity> wet = new HashSet<>();
    private final Map<BlockEntity, Intake> intake = new WeakHashMap<>();

    private static final class Intake {
        long tick;
        double amps;
    }

    /** Called only after a successful commit. OT tier voltages are powers of two. */
    public static void received(BlockEntity be, long accepted, long voltage) {
        if (!enabled(OVERCURRENT_EXPLOSIONS) || accepted <= 0 || voltage <= 0 || be.isRemoved()
                || !(be.getLevel() instanceof ServerLevel level)) return;
        var state = LEVELS.computeIfAbsent(level, ignored -> new MachineHazards());
        var current = state.intake.computeIfAbsent(be, ignored -> new Intake());
        long tick = level.getGameTime();
        if (current.tick != tick) {
            current.tick = tick;
            current.amps = 0;
        }
        current.amps += (double)accepted / voltage;
        if (current.amps >= 2.0) MachineDestruction.destroy(be);
    }

    private MachineHazards() {
        for (int i = 0; i < PERIOD; i++) buckets.add(Collections.newSetFromMap(new WeakHashMap<>()));
    }

    public static boolean isMachine(BlockEntity be) {
        return be instanceof SingleMachineBlockEntity || be instanceof GeneratorBlockEntity
                || be instanceof BoilerBlockEntity || be instanceof TurboChargerBlockEntity
                || be instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity
                || be instanceof TransformerBlockEntity || be instanceof DiodeBlockEntity
                || be instanceof GridController.Node || be instanceof SubstationControllerBlockEntity
                || be instanceof StoredHatchPower || be instanceof EnergyOutputHatchBlockEntity
                || be instanceof ApiMachineControllerBlockEntity || be instanceof RoomControllerBlockEntity
                || be instanceof ObservatoryBlockEntity || be instanceof RocketFacilityBlockEntity;
    }

    private static boolean electrical(BlockEntity be) {
        if (be instanceof BoilerBlockEntity) return false;
        if (be instanceof ApiMachineControllerBlockEntity controller) {
            var id = controller.targetDefinitionId();
            return !ModBlocks.STEAM_FURNACE_ID.equals(id) && !ModBlocks.COKE_OVEN_ID.equals(id)
                    && !ModS7Entities.ID.equals(id) && !ModCnc.ID.equals(id);
        }
        return true;
    }

    public static void track(BlockEntity be) {
        if (!(be.getLevel() instanceof ServerLevel level) || !isMachine(be) || !level.getServer().isSameThread()) return;
        // Keep only weak references, including when the rules are toggled on in an existing world.
        var state = LEVELS.computeIfAbsent(level, ignored -> new MachineHazards());
        state.buckets.get(Math.floorMod(be.getBlockPos().hashCode(), PERIOD)).add(be);
        if (enabled(WATER_EXPLOSIONS) && electrical(be) && level.shouldTickBlocksAt(be.getBlockPos())
                && touchesWater(level, be.getBlockPos())) state.wet.add(be);
    }

    // Flowing water can disappear between two periodic checks. Capture the contact, then
    // wait until the end of the tick before mutating any blocks involved in the fluid update.
    public static void waterChanged(ServerLevel level, BlockPos pos, BlockState state) {
        if (!enabled(WATER_EXPLOSIONS) || !state.getFluidState().is(FluidTags.WATER)
                || !level.getServer().isSameThread()) return;
        var hazards = LEVELS.get(level);
        if (hazards == null) return;
        var next = new BlockPos.MutableBlockPos();
        for (var face : FACES) {
            next.setWithOffset(pos, face);
            var chunk = level.getChunkSource().getChunkNow(next.getX() >> 4, next.getZ() >> 4);
            if (chunk == null || !chunk.getBlockState(next).hasBlockEntity()) continue;
            var be = chunk.getBlockEntities().get(next);
            if (isMachine(be) && electrical(be)) hazards.wet.add(be);
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        boolean water = enabled(WATER_EXPLOSIONS);
        boolean rain = enabled(RAIN_EXPLOSIONS) && level.isRaining();
        boolean leak = enabled(BUFFER_LEAKAGE);
        var state = LEVELS.get(level);
        if (state == null) return;
        if (!state.wet.isEmpty()) {
            var contacts = List.copyOf(state.wet);
            state.wet.clear();
            if (water) for (var be : contacts) {
                if (level.shouldTickBlocksAt(be.getBlockPos())) MachineDestruction.destroy(be);
            }
        }
        if (water || rain || leak) state.check(level, water, rain, leak);
    }

    private void check(ServerLevel level, boolean water, boolean rain, boolean leak) {
        var bucket = buckets.get(Math.floorMod(level.getGameTime(), PERIOD));
        // Destruction may register other blocks while updating neighbours.
        for (var it = bucket.iterator(); it.hasNext();) {
            var be = it.next();
            if (be.isRemoved()) it.remove();
            else work.add(be);
        }
        for (var be : work) {
            var pos = be.getBlockPos();
            if (be.isRemoved() || !level.shouldTickBlocksAt(pos) || level.getBlockEntity(pos) != be) continue;
            if ((rain && level.isRainingAt(pos.above())) || (water && electrical(be) && touchesWater(level, pos))) {
                MachineDestruction.destroy(be);
            } else if (leak) {
                MachineLeakage.apply(be);
            }
        }
        work.clear();
    }

    private static boolean touchesWater(ServerLevel level, BlockPos pos) {
        var next = new BlockPos.MutableBlockPos();
        for (var face : FACES) {
            next.setWithOffset(pos, face);
            if (level.hasChunkAt(next) && level.getFluidState(next).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    public static void lightning(ServerLevel level, BlockPos strike) {
        if (!enabled(LIGHTNING_EXPLOSIONS)) return;
        for (var pos : BlockPos.betweenClosed(strike.offset(-2, -2, -2), strike.offset(2, 2, 2))) {
            destroyAt(level, pos);
        }
    }

    @SubscribeEvent
    public static void pressure(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (!(player.level() instanceof ServerLevel level) || !enabled(PRESSURE_EXPLOSIONS)
                || player.isSpectator() || !player.isAlive() || !player.onGround() || player.isPassenger()) return;
        var feet = player.getBoundingBox();
        int y = Mth.floor(feet.minY - 1.0e-5);
        if (Math.abs(feet.minY - (y + 1)) > 1.0e-5) return;
        for (int x = Mth.floor(feet.minX); x <= Mth.floor(feet.maxX - 1.0e-6); x++) {
            for (int z = Mth.floor(feet.minZ); z <= Mth.floor(feet.maxZ - 1.0e-6); z++) {
                destroyAt(level, new BlockPos(x, y, z));
            }
        }
    }

    private static void destroyAt(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        var be = level.getBlockEntity(pos);
        if (isMachine(be)) MachineDestruction.destroy(be);
    }
}
