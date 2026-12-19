package dev.oriontech.neoforge.validation;

import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.multiblock.StructureDefinition;
import dev.oriontech.neoforge.registry.ModCnc;
import java.util.EnumMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** CNC uses the section engine as its sole formation check. No recipe or hatch scan. */
public final class CncValidation implements AutoCloseable {
    private static final EnumMap<Direction, ValidationPlan> PLANS = new EnumMap<>(Direction.class);
    private static StructureDefinition template;

    private final UUID installation = UUID.randomUUID();
    private ShadowValidation.Handle handle;
    private Direction facing;
    private boolean dirty = true;
    private boolean reinstall = true;
    private Status status = Status.SCANNING;
    private int mismatches;

    public enum Status {
        SCANNING, VALID, INVALID, WAITING, DISABLED, OUTSIDE, MISSING;

        public Component message(int count) {
            return Component.translatable("gui.orionstech.cnc." + name().toLowerCase(java.util.Locale.ROOT), count);
        }
    }

    public ShadowValidation.Handle handle() { return handle; }
    public Status status() { return status; }
    public int mismatches() { return mismatches; }

    public boolean verified(Direction front) {
        return facing == front && handle != null && handle.state() == ShadowValidation.State.VALID;
    }

    /** Called only on the server thread. Template identity changes when a datapack is reloaded. */
    private static ValidationPlan plan(StructureDefinition structure, Direction front) {
        if (template != structure) {
            PLANS.clear();
            template = structure;
        }
        return PLANS.computeIfAbsent(front, direction -> KPatternShadow.compileAnchored(
                structure, direction, ModCnc.ID + "/" + direction.getName()));
    }

    private Status install(ServerLevel level, BlockPos pos, Direction front) {
        close();
        facing = front;
        reinstall = false;
        if (ShadowValidation.DISABLED) return Status.DISABLED;
        var definition = MultiblockDefinitions.get(ModCnc.ID).orElse(null);
        if (definition == null) return Status.MISSING;
        try {
            ValidationPlan plan = plan(definition.defaultStructure(), front);
            Bounds bounds = plan.bounds.move(pos.getX(), pos.getY(), pos.getZ());
            if (bounds.y0() < level.getMinBuildHeight() || bounds.y1() >= level.getMaxBuildHeight()
                    || bounds.x0() < -30000000 || bounds.x1() >= 30000000
                    || bounds.z0() < -30000000 || bounds.z1() >= 30000000) return Status.OUTSIDE;
            handle = ShadowValidation.install(level, pos, installation, plan, null);
            handle.shadowChanged = () -> dirty = true;
            handle.onDefinitionReload(() -> reinstall = true);
            return Status.SCANNING;
        } catch (IllegalArgumentException ex) {
            dev.kmutliblock.Kmutliblock.LOGGER.warn("Invalid CNC structure at {}", pos, ex);
            return Status.MISSING;
        }
    }

    public boolean update(ServerLevel level, BlockPos pos, Direction front) {
        if (status == Status.MISSING && (level.getGameTime() & 63) == 0) reinstall = true;
        if (!dirty && !reinstall && facing == front) return false;
        Status previous = status;
        int oldCount = mismatches;
        boolean installing = reinstall || facing != front;
        if (installing) status = install(level, pos, front);
        if (handle != null) {
            status = switch (handle.state()) {
                case VALID -> Status.VALID;
                case INVALID -> Status.INVALID;
                case SCANNING -> Status.SCANNING;
                case UNKNOWN -> handle.subscriptions() < handle.confirmedSections() ? Status.WAITING : Status.SCANNING;
                case REMOVED -> Status.MISSING;
            };
        }
        mismatches = status == Status.INVALID ? (int) handle.mismatches() : 0;
        dirty = false;
        return installing || previous != status || oldCount != mismatches;
    }

    @Override public void close() {
        if (handle != null) handle.close();
        handle = null;
        reinstall = true;
    }
}
