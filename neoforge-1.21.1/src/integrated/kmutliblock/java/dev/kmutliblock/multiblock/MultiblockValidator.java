package dev.kmutliblock.multiblock;

import dev.kmutliblock.block.CoilBlock;
import dev.kmutliblock.block.MachineControllerBlock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class MultiblockValidator {
    private MultiblockValidator() { }

    public static MultiblockScanResult validate(ServerLevel level, BlockPos controllerPos, Direction facing,
            MachineDefinition definition) {
        return validate(level, controllerPos, facing, definition, definition.defaultStructure());
    }

    public static MultiblockScanResult validate(ServerLevel level, BlockPos controllerPos, Direction facing,
            MachineDefinition definition, StructureDefinition structure) {
        List<Component> errors = new ArrayList<>();
        List<BlockPos> partPositions = new ArrayList<>();
        Map<PartRole, Integer> partCounts = new EnumMap<>(PartRole.class);
        Map<Character, Integer> blockCountsByKey = new java.util.HashMap<>();
        Set<ResourceLocation> coilBlocks = new HashSet<>();

        for (int y = 0; y < structure.height(); y++) {
            for (int z = 0; z < structure.depth(); z++) {
                for (int x = 0; x < structure.width(); x++) {
                    char key = structure.keyAt(x, y, z);
                    if (key == ' ') continue;
                    KeyDefinition keyDefinition = structure.keys().get(key);
                    if (keyDefinition == null) {
                        errors.add(Component.translatable("multiblock.kmutliblock.undefined_key", Character.toString(key)));
                        continue;
                    }
                    BlockPos worldPos = toWorldPos(controllerPos, facing, structure.controllerOffset(), x, y, z);
                    if (!matches(level, worldPos, key, keyDefinition, structure, partPositions, partCounts,
                            blockCountsByKey, coilBlocks)) {
                        errors.add(Component.translatable("multiblock.kmutliblock.invalid_block",
                                formatPos(worldPos), Character.toString(key)));
                    }
                }
            }
        }
        if (dev.oriontech.neoforge.registry.ModDronePort.ID.equals(definition.id())) {
            for (BlockPos pos : partPositions) {
                var entity = level.getBlockEntity(pos);
                if (entity instanceof dev.oriontech.neoforge.me.MeDeviceEntity
                        || entity instanceof MultiblockPart part && part.role() == PartRole.ENERGY_INPUT
                        && part.tier().ordinal() < dev.kmutliblock.voltage.NFVoltageTier.EV.ordinal()) {
                    errors.add(Component.translatable("multiblock.orionstech.drone_port.parts"));
                    break;
                }
            }
        }
        if (dev.oriontech.neoforge.registry.ModS7Entities.ID.equals(definition.id())) {
            for (BlockPos pos : partPositions) {
                if (level.getBlockEntity(pos) instanceof dev.oriontech.neoforge.redstone.ControlHatch.Entity) continue;
                if (!(level.getBlockEntity(pos) instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity bus)
                        || !dev.oriontech.neoforge.multiblock.S7Entities.isStandardBus(bus)) {
                    errors.add(Component.translatable("multiblock.orionstech.s7_entities.bus"));
                    break;
                }
            }
        }
        if (coilBlocks.size() > 1) errors.add(Component.translatable("multiblock.kmutliblock.mixed_coils"));
        for (Map.Entry<Character, Integer> requirement : structure.minimumBlocks().entrySet()) {
            int actual = blockCountsByKey.getOrDefault(requirement.getKey(), 0);
            if (actual < requirement.getValue()) {
                errors.add(Component.translatable("multiblock.kmutliblock.minimum_blocks",
                        Character.toString(requirement.getKey()), actual, requirement.getValue()));
            }
        }
        for (Map.Entry<PartRole, Integer> requirement : structure.minimumParts().entrySet()) {
            int actual = partCounts.getOrDefault(requirement.getKey(), 0);
            if (actual < requirement.getValue()) {
                errors.add(Component.translatable("multiblock.kmutliblock.missing_part",
                        requirement.getKey().id(), actual, requirement.getValue()));
            }
        }
        if (definition.id().equals(dev.oriontech.neoforge.registry.ModVacuumCooler.ID)
                && partCounts.getOrDefault(PartRole.ITEM_OUTPUT, 0) == 0
                && partCounts.getOrDefault(PartRole.FLUID_OUTPUT, 0) == 0) {
            errors.add(Component.translatable("multiblock.orionstech.vacuum_cooler.missing_output"));
        }
        for (Map.Entry<PartRole, Integer> limit : structure.maximumParts().entrySet()) {
            int actual = partCounts.getOrDefault(limit.getKey(), 0);
            if (actual > limit.getValue()) errors.add(Component.translatable("multiblock.kmutliblock.too_many_parts",
                    limit.getKey().id(), actual, limit.getValue()));
        }
        return new MultiblockScanResult(definition.id(), errors.isEmpty(), List.copyOf(partPositions),
                Map.copyOf(partCounts), List.copyOf(errors));
    }

    private static boolean matches(ServerLevel level, BlockPos worldPos, char key, KeyDefinition keyDefinition,
            StructureDefinition definition, List<BlockPos> partPositions, Map<PartRole, Integer> partCounts,
            Map<Character, Integer> blockCountsByKey, Set<ResourceLocation> coilBlocks) {
        BlockState state = level.getBlockState(worldPos);
        if (keyDefinition.air()) return state.isAir();
        if (keyDefinition.controller()) return state.getBlock() instanceof MachineControllerBlock;

        BlockEntity blockEntity = level.getBlockEntity(worldPos);
        Set<PartRole> allowedParts = definition.keyAllowedParts().getOrDefault(key, definition.allowedParts());
        if (definition.replaceableKeys().contains(key) && !allowedParts.isEmpty()
                && blockEntity instanceof dev.oriontech.neoforge.redstone.ControlHatch.Entity) {
            partPositions.add(worldPos.immutable());
            return true;
        }
        if (definition.replaceableKeys().contains(key) && blockEntity instanceof MultiblockPart part
                && part.isAvailableForMultiblock() && allowedParts.contains(part.role())) {
            VoltageTierRange range = definition.keyVoltageRanges().get(key);
            if (range != null && !range.contains(part.tier())) return false;
            partPositions.add(worldPos.immutable());
            partCounts.merge(part.role(), 1, Integer::sum);
            return true;
        }
        if (!keyDefinition.matchesFacing(state)) return false;
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        boolean matched = keyDefinition.blocks().contains(blockId)
                || keyDefinition.tags().stream().anyMatch(state::is);
        if (matched) blockCountsByKey.merge(key, 1, Integer::sum);
        if (matched && state.getBlock() instanceof CoilBlock) {
            partPositions.add(worldPos.immutable());
            coilBlocks.add(blockId);
        }
        return matched;
    }

    public static BlockPos toWorldPos(BlockPos controllerPos, Direction facing, BlockPos controllerOffset,
            int x, int y, int z) {
        int dx = x - controllerOffset.getX();
        int dy = y - controllerOffset.getY();
        int dz = z - controllerOffset.getZ();
        return controllerPos.relative(facing.getClockWise(), dx).above(dy).relative(facing.getOpposite(), dz);
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }
}
