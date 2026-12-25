package dev.spacedcore.space;

import dev.spacedcore.block.entity.FluidHatchBlockEntity;
import dev.spacedcore.block.entity.RoomControllerBlockEntity;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.room.RoomApi;
import dev.spacedcore.room.RoomDefinitions;
import dev.spacedcore.room.RoomBounds;
import dev.spacedcore.room.RoomEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/** Runtime oxygen and vacuum rules for the portable space-base room system. */
public final class SpaceBaseEnvironment {
    public static final int MAX_SATURATION = OxygenSystem.MAX_SATURATION;
    public static final int OXYGEN_MB_PER_SATURATION = OxygenSystem.OXYGEN_MB_PER_SATURATION;
    /** Kept as a readable compatibility alias for the steady-state consumption rate. */
    public static final int OXYGEN_MB_PER_SECOND = OXYGEN_MB_PER_SATURATION;
    public static final long POWER_PER_TICK = 2_048L;
    private static final int TICKS_PER_SATURATION_USE = OxygenSystem.TICKS_PER_SATURATION_USE;
    private static final float VACUUM_DAMAGE = 2.0F;
    private static final Map<RoomControllerBlockEntity, OxygenState> STATES = new WeakHashMap<>();
    public static final RoomEnvironment ENVIRONMENT = new RoomEnvironment() {
        @Override
        public boolean tick(RoomControllerBlockEntity controller, ServerLevel level) {
            return SpaceBaseEnvironment.tick(controller, level);
        }

        @Override
        public boolean managesCondition() {
            return true;
        }

        @Override
        public void initialize(RoomControllerBlockEntity controller) {
            SpaceBaseEnvironment.initialize(controller);
        }

        @Override
        public void reset(RoomControllerBlockEntity controller) {
            SpaceBaseEnvironment.reset(controller);
        }
    };

    private SpaceBaseEnvironment() {
    }

    /** Includes stations in orbit so existing room protection and suit rules apply there. */
    public static boolean isVacuum(Level level) {
        return level != null
                && (level.dimension().equals(DynamicPlanetDimensionManager.moonDimensionKey())
                || level.dimension().equals(DynamicPlanetDimensionManager.marsDimensionKey())
                || OrbitDimensions.isOrbit(level.dimension())
                || level.dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey()));
    }

    /** Runs once per player tick on the logical server. */
    public static void handleVacuumDamage(Player player) {
        if (player.level().isClientSide
                || !isVacuum(player.level())
                || player.isCreative()
                || player.isSpectator()
                || !player.isAlive()
                || player.tickCount % TICKS_PER_SATURATION_USE != 0
                || isProtected((ServerLevel) player.level(), player)) {
            return;
        }
        player.hurt(player.damageSources().drown(), VACUUM_DAMAGE);
    }

    /** Whether a player position is inside an operating, oxygenated space base. */
    public static boolean isProtected(ServerLevel level, BlockPos position) {
        return RoomApi.isSatisfiedIncludingShell(level, position, RoomDefinitions.SPACE_BASE_ID);
    }

    /** Includes a pressurized rocket when the player is seated in its sealed compartment. */
    public static boolean isProtected(ServerLevel level, Player player) {
        return isProtected(level, player.blockPosition())
                || SpaceSuitSystem.protectsPlayer(player)
                || player.getVehicle() instanceof RocketEntity rocket && rocket.protectsPlayer(player);
    }

    /** RoomEnvironment callback: maintain one-second oxygen consumption cadence. */
    public static boolean tick(RoomControllerBlockEntity controller, ServerLevel level) {
        OxygenState state = STATES.computeIfAbsent(controller, ignored -> new OxygenState());
        List<Player> occupants = occupants(controller, level);

        // Earth-like dimensions already provide breathable air.  Keep the room
        // fully pressurized without drawing from its oxygen hatches.
        if (!isVacuum(level)) {
            controller.setRoomLevel(controller.maximumRoomLevel());
            state.ready = true;
            if (!occupants.isEmpty() && readyForSuitRefill(state)) {
                refillSuits(occupants, oxygenSource(controller, level));
            }
            return true;
        }

        // An empty base does not lose pressure.  This also means its stored
        // oxygen is preserved until somebody actually enters the habitat.
        if (occupants.isEmpty()) {
            state.ready = controller.roomLevel() > 0;
            return state.ready;
        }

        boolean shouldRefillSuits = readyForSuitRefill(state);
        OxygenSystem.TickResult result = OxygenSystem.tick(
                controller.roomLevel(),
                state.ticksUntilDrain,
                controller.maximumRoomLevel(),
                oxygenSource(controller, level)
        );
        state.ticksUntilDrain = result.ticksUntilDrain();
        controller.setRoomLevel(result.saturation());
        state.ready = result.ready();
        if (shouldRefillSuits) {
            refillSuits(occupants, oxygenSource(controller, level));
        }
        return state.ready;
    }

    public static void initialize(RoomControllerBlockEntity controller) {
        controller.setRoomLevel(controller.maximumRoomLevel());
    }

    public static void reset(RoomControllerBlockEntity controller) {
        STATES.remove(controller);
    }

    private static List<Player> occupants(RoomControllerBlockEntity controller, ServerLevel level) {
        RoomBounds bounds = controller.bounds();
        if (bounds == null) {
            return List.of();
        }
        return level.players().stream()
                .filter(player -> bounds.containsInterior(player.blockPosition()))
                .map(player -> (Player) player)
                .toList();
    }

    private static void refillSuits(List<Player> occupants, OxygenSystem.OxygenSource source) {
        for (Player player : occupants) {
            SpaceSuitSystem.refillFrom(player, source, OXYGEN_MB_PER_SATURATION);
        }
    }

    private static boolean readyForSuitRefill(OxygenState state) {
        if (state.suitRefillTicks <= 0) {
            state.suitRefillTicks = TICKS_PER_SATURATION_USE - 1;
            return true;
        }
        state.suitRefillTicks--;
        return false;
    }

    private static OxygenSystem.OxygenSource oxygenSource(RoomControllerBlockEntity controller, ServerLevel level) {
        return new OxygenSystem.OxygenSource() {
            @Override
            public int available() {
                return availableOxygen(controller, level);
            }

            @Override
            public int drain(int amount) {
                return drainOxygen(controller, level, amount);
            }
        };
    }

    private static int availableOxygen(RoomControllerBlockEntity controller, ServerLevel level) {
        RoomBounds bounds = controller.bounds();
        if (bounds == null) {
            return 0;
        }
        Fluid oxygen = NFContent.OXYGEN_GAS.fluid().get();
        int available = 0;
        for (BlockPos pos : shell(bounds)) {
            if (level.getBlockEntity(pos) instanceof FluidHatchBlockEntity hatch
                    && hatch.role() == PartRole.FLUID_INPUT
                    && hatch.storedFluid().is(oxygen)) {
                available = Math.min(Integer.MAX_VALUE, available + hatch.storedFluid().getAmount());
            }
        }
        return available;
    }

    private static int drainOxygen(RoomControllerBlockEntity controller, ServerLevel level, int amount) {
        RoomBounds bounds = controller.bounds();
        if (bounds == null || amount <= 0) {
            return 0;
        }
        Fluid oxygen = NFContent.OXYGEN_GAS.fluid().get();
        int remaining = amount;
        for (BlockPos pos : shell(bounds)) {
            if (!(level.getBlockEntity(pos) instanceof FluidHatchBlockEntity hatch)
                    || hatch.role() != PartRole.FLUID_INPUT
                    || !hatch.storedFluid().is(oxygen)) {
                continue;
            }
            int drained = Math.min(remaining, hatch.storedFluid().getAmount());
            if (drained > 0 && hatch.drainFluid(oxygen, drained, true)) remaining -= drained;
            if (remaining <= 0) {
                break;
            }
        }
        return amount - remaining;
    }

    private static Iterable<BlockPos> shell(RoomBounds bounds) {
        ArrayList<BlockPos> positions = new ArrayList<>();
        for (int y = bounds.min().getY(); y <= bounds.max().getY(); y++) {
            for (int x = bounds.min().getX(); x <= bounds.max().getX(); x++) {
                for (int z = bounds.min().getZ(); z <= bounds.max().getZ(); z++) {
                    if (x == bounds.min().getX() || x == bounds.max().getX()
                            || y == bounds.min().getY() || y == bounds.max().getY()
                            || z == bounds.min().getZ() || z == bounds.max().getZ()) {
                        positions.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        return positions;
    }

    private static final class OxygenState {
        private int ticksUntilDrain;
        private int suitRefillTicks;
        private boolean ready;
    }
}
