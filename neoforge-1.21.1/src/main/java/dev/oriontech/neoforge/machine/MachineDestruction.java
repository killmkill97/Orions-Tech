package dev.oriontech.neoforge.machine;

import static dev.oriontech.neoforge.machine.MachineHazardConfig.*;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Keep secondary detonations off the explosion call stack, even in dense machine rooms. */
@EventBusSubscriber(modid = "orionstech")
public final class MachineDestruction {
    private static final int CHAIN_BUDGET = 16;
    private static final Map<ServerLevel, ArrayDeque<BlockPos>> CHAINS = new WeakHashMap<>();
    private static final Map<ServerLevel, ArrayDeque<BlockEntity>> SHORTS = new WeakHashMap<>();
    private static final ExplosionDamageCalculator BLOCKS_ONLY = new ExplosionDamageCalculator() {
        @Override public boolean shouldDamageEntity(Explosion explosion, Entity entity) { return false; }
        @Override public float getKnockbackMultiplier(Entity entity) { return 0; }
    };

    private MachineDestruction() {}

    public static void destroy(BlockEntity machine) {
        if (machine.getLevel() instanceof ServerLevel level && remove(level, machine)) {
            detonate(level, machine.getBlockPos());
        }
    }

    private static boolean remove(ServerLevel level, BlockEntity machine) {
        var pos = machine.getBlockPos();
        return !machine.isRemoved() && level.hasChunkAt(pos) && level.getBlockEntity(pos) == machine
                && level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    private static void detonate(ServerLevel level, BlockPos pos) {
        boolean destructive = enabled(VIOLENT_EXPLOSIONS);
        boolean damage = enabled(EXPLOSION_DAMAGE);
        if (destructive || damage) {
            level.explode(null, null, damage ? null : BLOCKS_ONLY, Vec3.atCenterOf(pos), 4.0F, false,
                    destructive ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
            return;
        }
        double x = pos.getX() + .5, y = pos.getY() + .5, z = pos.getZ() + .5;
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0, 0, 0, 0);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1F, 1F);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void chain(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !enabled(VIOLENT_EXPLOSIONS)) return;
        var mode = event.getExplosion().getBlockInteraction();
        if (mode != Explosion.BlockInteraction.DESTROY && mode != Explosion.BlockInteraction.DESTROY_WITH_DECAY) return;
        // Respect the actual blast footprint, including resistance and other mods' exclusions.
        for (var pos : event.getAffectedBlocks()) {
            if (!level.hasChunkAt(pos) || !level.getBlockState(pos).hasBlockEntity()) continue;
            var machine = level.getBlockEntity(pos);
            if ((MachineHazards.isMachine(machine) || machine instanceof dev.oriontech.neoforge.pressure.PressureHatch.Entity
                    || machine instanceof dev.oriontech.neoforge.heat.HeatHatch.Entity || machine instanceof dev.oriontech.neoforge.heat.CoolingFan.Entity) && remove(level, machine)) {
                CHAINS.computeIfAbsent(level, ignored -> new ArrayDeque<>()).addLast(pos.immutable());
            }
        }
    }

    // Finish the wire transaction before updating neighboring machines and invalidating the network.
    static void afterShort(BlockEntity machine) {
        if (machine.getLevel() instanceof ServerLevel level) {
            SHORTS.computeIfAbsent(level, ignored -> new ArrayDeque<>()).addLast(machine);
        }
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var victims = SHORTS.remove(level);
        if (victims != null) victims.forEach(MachineDestruction::destroy);
        var queue = CHAINS.get(level);
        if (queue == null) return;
        int count = Math.min(CHAIN_BUDGET, queue.size());
        while (count-- > 0) {
            var pos = queue.removeFirst();
            if (level.hasChunkAt(pos)) detonate(level, pos);
        }
        if (queue.isEmpty()) CHAINS.remove(level);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            CHAINS.remove(level);
            SHORTS.remove(level);
        }
    }
}
