package dev.spacedcore.multiblock;

import dev.spacedcore.registry.NFContent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Generic JSON multiblock validator used by the observatory/control tower. */
public final class MultiblockValidator {
    private MultiblockValidator() { }

    public static MultiblockScanResult validate(ServerLevel level, BlockPos controllerPos,
                                                Direction facing, MachineDefinition definition) {
        return scan(level, controllerPos, facing, definition, false);
    }

    // Construction must find existing compatible hatches even beyond the first missing block.
    static MultiblockScanResult scan(ServerLevel level, BlockPos controllerPos, Direction facing,
                                    MachineDefinition definition, boolean collectAllParts) {
        List<Component> errors = new ArrayList<>();
        List<BlockPos> parts = new ArrayList<>();
        Map<PartRole, Integer> counts = new EnumMap<>(PartRole.class);
        for (int y = 0; y < definition.height(); y++) {
            for (int z = 0; z < definition.depth(); z++) {
                for (int x = 0; x < definition.width(); x++) {
                    char key = definition.keyAt(x, y, z);
                    if (key == ' ') continue;
                    KeyDefinition kd = definition.keys().get(key);
                    BlockPos pos = toWorldPos(controllerPos, facing, definition.controllerOffset(), x, y, z);
                    if (kd == null) { errors.add(Component.literal("Undefined pattern key '" + key + "'")); continue; }
                    if (!level.hasChunkAt(pos) || !matches(level, pos, key, kd, definition, parts, counts)) {
                        Component error = Component.literal("Invalid block at " + formatPos(pos) + " for key '" + key + "'");
                        if (!collectAllParts) return MultiblockScanResult.missing(definition.id(), error);
                        errors.add(error);
                    }
                }
            }
        }
        for (Map.Entry<PartRole, Integer> req : definition.minimumParts().entrySet()) {
            int actual = counts.getOrDefault(req.getKey(), 0);
            if (actual < req.getValue()) errors.add(Component.literal("Missing part: " + req.getKey().id()));
        }
        for (Map.Entry<PartRole, Integer> max : definition.maximumParts().entrySet()) {
            if (counts.getOrDefault(max.getKey(), 0) > max.getValue()) {
                errors.add(Component.literal("Too many parts: " + max.getKey().id()));
            }
        }
        return new MultiblockScanResult(definition.id(), errors.isEmpty(), List.copyOf(parts),
                Map.copyOf(counts), List.copyOf(errors));
    }

    public static PartRole itemRole(dev.kmutliblock.block.entity.ItemBusBlockEntity bus) {
        return bus.role() == dev.kmutliblock.multiblock.PartRole.ITEM_INPUT
                ? PartRole.ITEM_INPUT : PartRole.ITEM_OUTPUT;
    }

    private static boolean matches(ServerLevel level, BlockPos pos, char key, KeyDefinition kd,
                                   MachineDefinition definition, List<BlockPos> parts,
                                   Map<PartRole, Integer> counts) {
        BlockState state = level.getBlockState(pos);
        if (kd.air()) return state.isAir();
        if (kd.controller()) {
            if (definition.id().equals(NFContent.OBSERVATORY_ID)) return state.is(NFContent.OBSERVATORY.get());
            if (definition.id().equals(NFContent.CELESTIAL_CONTROL_TOWER_ID)) return state.is(NFContent.CELESTIAL_CONTROL_TOWER.get());
            return false;
        }
        BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        if (definition.replaceableKeys().contains(key) && be != null) {
            PartRole role = null;
            dev.spacedcore.voltage.NFVoltageTier tier = null;
            if (be instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity bus && bus.isAvailableForMultiblock()) {
                role = itemRole(bus);
                tier = dev.spacedcore.voltage.NFVoltageTier.values()[bus.tier().ordinal()];
            } else if (be instanceof dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity input
                    && input.isAvailableForMultiblock()) {
                role = PartRole.ENERGY_INPUT;
                tier = dev.spacedcore.voltage.NFVoltageTier.values()[input.tier().ordinal()];
            } else if (be instanceof MultiblockPart part && part.isAvailableForMultiblock()) {
                role = part.role();
                tier = part.tier();
            }
            var allowed = definition.keyAllowedParts().get(key);
            var range = definition.keyVoltageRanges().get(key);
            if (role != null && (definition.allowedParts().isEmpty() || definition.allowedParts().contains(role))
                    && (allowed == null || allowed.isEmpty() || allowed.contains(role))
                    && (range == null || range.contains(tier))) {
                parts.add(pos.immutable());
                counts.merge(role, 1, Integer::sum);
                return true;
            }
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return kd.blocks().contains(id) || kd.tags().stream().anyMatch(state::is);
    }

    public static BlockPos toWorldPos(BlockPos controllerPos, Direction facing, BlockPos offset,
                                      int x, int y, int z) {
        int dx = x - offset.getX(), dy = y - offset.getY(), dz = z - offset.getZ();
        return controllerPos.relative(facing.getClockWise(), dx).above(dy).relative(facing.getOpposite(), dz);
    }
    private static String formatPos(BlockPos pos) { return pos.getX() + ", " + pos.getY() + ", " + pos.getZ(); }
}
