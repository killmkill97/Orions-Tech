package dev.spacedcore.multiblock;

import dev.spacedcore.block.ObservatoryBlock;
import dev.spacedcore.block.entity.ObservatoryBlockEntity;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Shared placement rules for the construction terminal and the EMI preview. */
public final class ObservatoryConstruction {
    private ObservatoryConstruction() { }

    public static boolean plan(MachineDefinition definition, BlockPos controller, Direction facing,
                               BiConsumer<BlockPos, Block> place) {
        return plan(definition, controller, facing, place, java.util.Set.of(), 0);
    }

    private static boolean plan(MachineDefinition definition, BlockPos controller, Direction facing,
                                BiConsumer<BlockPos, Block> place, java.util.Set<BlockPos> existing, int inputs) {
        int needed = definition.minimumParts().getOrDefault(PartRole.ENERGY_INPUT, 0) - inputs;
        boolean anchored = false;
        for (int y = 0; y < definition.height(); y++) {
            if (definition.layers().get(y).size() != definition.depth()) return false;
            for (int z = 0; z < definition.depth(); z++) {
                String row = definition.layers().get(y).get(z);
                if (row.length() != definition.width()) return false;
                for (int x = 0; x < row.length(); x++) {
                    char key = row.charAt(x);
                    if (key == ' ') continue;
                    KeyDefinition rule = definition.keys().get(key);
                    if (rule == null) return false;
                    if (rule.controller()) {
                        if (!definition.controllerOffset().equals(new BlockPos(x, y, z))) return false;
                        anchored = true;
                        continue;
                    }
                    Block block = rule.air() ? Blocks.AIR : firstBlock(rule);
                    if (block == null) return false;
                    var target = MultiblockValidator.toWorldPos(controller, facing, definition.controllerOffset(), x, y, z);
                    if (needed > 0 && !existing.contains(target) && definition.replaceableKeys().contains(key)
                            && definition.keyAllowedParts().getOrDefault(key, definition.allowedParts()).contains(PartRole.ENERGY_INPUT)) {
                        block = dev.kmutliblock.registry.ApiContent.energyInputHatch(dev.kmutliblock.voltage.NFVoltageTier.EV).get();
                        needed--;
                    }
                    place.accept(target, block);
                }
            }
        }
        return anchored && needed <= 0;
    }

    private static Block firstBlock(KeyDefinition rule) {
        for (var id : rule.blocks()) {
            var block = BuiltInRegistries.BLOCK.getOptional(id);
            if (block.isPresent()) return block.get();
        }
        for (var tag : rule.tags()) {
            for (var holder : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) return holder.value();
        }
        return null;
    }

    public static void build(ServerLevel level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof ObservatoryBlockEntity controller)) return;
        var state = controller.getBlockState();
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var definition = MultiblockDefinitions.get(id).orElse(null);
        if (definition == null) {
            player.sendSystemMessage(Component.translatable("message.kmutliblock.builder.missing_definition", id)
                    .withStyle(ChatFormatting.RED));
            return;
        }
        var facing = state.getValue(ObservatoryBlock.FACING);
        var blocks = new LinkedHashMap<BlockPos, Block>();
        var scan = MultiblockValidator.scan(level, pos, facing, definition, true);
        var parts = new HashSet<>(scan.partPositions());
        if (!plan(definition, pos, facing, blocks::put, parts, scan.partCounts().getOrDefault(PartRole.ENERGY_INPUT, 0))) {
            player.sendSystemMessage(Component.translatable("message.orionstech.observatory.build_failed", state.getBlock().getName())
                    .withStyle(ChatFormatting.RED));
            return;
        }
        for (var target : blocks.keySet()) {
            if (level.isOutsideBuildHeight(target) || !level.hasChunkAt(target)) {
                player.sendSystemMessage(Component.translatable("message.orionstech.substation.unavailable").withStyle(ChatFormatting.RED));
                return;
            }
        }
        // Keep compatible hatches when rebuilding a partially completed structure.
        int placed = 0;
        for (var entry : blocks.entrySet()) {
            var target = entry.getKey();
            if (parts.contains(target) || level.getBlockState(target).is(entry.getValue())) continue;
            if (level.setBlock(target, entry.getValue().defaultBlockState(), Block.UPDATE_ALL)) placed++;
        }
        if (controller.validateStructure(level)) {
            player.sendSystemMessage(Component.translatable("message.kmutliblock.builder.built_structure",
                    state.getBlock().getName(), "main", placed, parts.size()));
        } else {
            player.sendSystemMessage(Component.translatable("message.orionstech.observatory.build_failed", state.getBlock().getName())
                    .withStyle(ChatFormatting.RED));
        }
    }
}
