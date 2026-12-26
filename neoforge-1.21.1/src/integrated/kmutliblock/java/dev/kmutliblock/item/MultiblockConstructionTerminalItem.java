package dev.kmutliblock.item;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.MachinePartStateProperties;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.KeyDefinition;
import dev.kmutliblock.multiblock.MachineDefinition;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.multiblock.MultiblockValidator;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.multiblock.StructureDefinition;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Creative test utility that force-builds a loaded data-defined pattern. */
public final class MultiblockConstructionTerminalItem extends Item {
    private static final List<PartRole> ROLE_ORDER = List.of(PartRole.values());

    public MultiblockConstructionTerminalItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.kmutliblock.multiblock_construction_terminal.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.kmutliblock.multiblock_construction_terminal.creative").withStyle(ChatFormatting.RED));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!player.getAbilities().instabuild) {
            if (!context.getLevel().isClientSide()) {
                player.sendSystemMessage(Component.translatable("message.kmutliblock.builder.creative_only").withStyle(ChatFormatting.RED));
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        }
        if (context.getLevel() instanceof ServerLevel spaceLevel
                && spaceLevel.getBlockState(context.getClickedPos()).getBlock() instanceof dev.spacedcore.block.ObservatoryBlock block
                && (block.kind() == dev.spacedcore.block.ObservatoryBlock.Kind.OBSERVATORY
                    || block.kind() == dev.spacedcore.block.ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER)) {
            dev.spacedcore.multiblock.ObservatoryConstruction.build(spaceLevel, context.getClickedPos(), player);
            return InteractionResult.SUCCESS;
        }
        if (context.getLevel() instanceof ServerLevel stationLevel
                && stationLevel.getBlockState(context.getClickedPos()).getBlock() instanceof dev.oriontech.neoforge.substation.block.SubstationControllerBlock) {
            boolean built = dev.oriontech.neoforge.substation.SubstationStructure.buildStarter(stationLevel, context.getClickedPos());
            boolean transformer = stationLevel.getBlockState(context.getClickedPos()).is(dev.oriontech.neoforge.substation.Substation.ACTIVE_TRANSFORMER.get());
            player.sendSystemMessage(Component.translatable(transformer
                    ? (built ? "message.orionstech.active_transformer.built" : "message.orionstech.active_transformer.unavailable")
                    : (built ? "message.orionstech.substation.built" : "message.orionstech.substation.unavailable")));
            return InteractionResult.SUCCESS;
        }
        if (!(context.getLevel() instanceof ServerLevel level)
                || !(player instanceof ServerPlayer serverPlayer)
                || !(level.getBlockEntity(context.getClickedPos()) instanceof ApiMachineControllerBlockEntity controller)) {
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        }
        ResourceLocation definitionId = controller.targetDefinitionId();
        MachineDefinition definition = findDefinition(definitionId);
        if (definition == null) {
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.kmutliblock.builder.missing_definition",
                    definitionId == null ? "?" : definitionId).withStyle(ChatFormatting.RED));
            return InteractionResult.SUCCESS;
        }
        StructureDefinition structure = definition.defaultStructure();
        Direction facing = level.getBlockState(context.getClickedPos()).getValue(MachineControllerBlock.FACING);
        if (controller.cnc != null) {
            if (controller.construction != null) return InteractionResult.SUCCESS;
            List<Placement> placements = new ArrayList<>();
            BuildResult result = resolve(context.getClickedPos(), facing, definition, structure,
                    level::isOutsideBuildHeight, placements);
            if (result.errorKey() != null) {
                serverPlayer.sendSystemMessage(Component.translatable(result.errorKey(), result.errorArgument())
                        .withStyle(ChatFormatting.RED));
            } else if (placements.stream().anyMatch(p -> !level.hasChunkAt(p.pos()))) {
                serverPlayer.sendSystemMessage(Component.translatable("message.orionstech.cnc.unloaded").withStyle(ChatFormatting.RED));
            } else {
                controller.construction = new BuildTask(serverPlayer.getUUID(), facing, definition, placements, result);
            }
            return InteractionResult.SUCCESS;
        }
        BuildResult result = build(level, context.getClickedPos(), facing, definition, structure);
        if (result.errorKey() != null) {
            serverPlayer.sendSystemMessage(Component.translatable(result.errorKey(), result.errorArgument())
                    .withStyle(ChatFormatting.RED));
        } else {
            serverPlayer.sendSystemMessage(Component.translatable("message.kmutliblock.builder.built_structure",
                    definition.displayName(), structure.id(), result.blocks(), result.parts()));
        }
        return InteractionResult.SUCCESS;
    }

    public static MachineDefinition findDefinition(ResourceLocation controllerId) {
        if (controllerId != null) return MultiblockDefinitions.get(controllerId).orElse(null);
        List<MachineDefinition> loaded = MultiblockDefinitions.all();
        return loaded.size() == 1 ? loaded.getFirst() : null;
    }

    public static BuildResult build(ServerLevel level, BlockPos controllerPos, Direction facing,
            MachineDefinition definition, StructureDefinition structure) {
        return plan(controllerPos, facing, definition, structure, level::isOutsideBuildHeight,
                (pos, state) -> level.setBlock(pos, state, 3));
    }

    /** Resolve the same placements for the terminal and the structure viewer, without reading chunks. */
    public static BuildResult plan(BlockPos controllerPos, Direction facing, MachineDefinition definition,
            StructureDefinition structure, java.util.function.Predicate<BlockPos> outsideHeight,
            java.util.function.BiConsumer<BlockPos, BlockState> place) {
        List<Placement> placements = new ArrayList<>();
        BuildResult result = resolve(controllerPos, facing, definition, structure, outsideHeight, placements);
        if (result.errorKey() == null) {
            for (Placement placement : placements) place.accept(placement.pos, placement.state);
        }
        return result;
    }

    private static BuildResult resolve(BlockPos controllerPos, Direction facing, MachineDefinition definition,
            StructureDefinition structure, java.util.function.Predicate<BlockPos> outsideHeight, List<Placement> placements) {
        Map<PartRole, Integer> remaining = new EnumMap<>(PartRole.class);
        structure.minimumParts().forEach((role, count) -> remaining.put(role, Math.max(0, count)));
        if (definition.id().equals(dev.oriontech.neoforge.registry.ModVacuumCooler.ID)) {
            remaining.putIfAbsent(PartRole.FLUID_OUTPUT, 1);
            remaining.putIfAbsent(PartRole.ITEM_OUTPUT, 1);
        }
        Map<Character, BlockState> explicitStates = new java.util.HashMap<>();
        int parts = 0;
        for (int y = 0; y < structure.height(); y++) {
            for (int z = 0; z < structure.depth(); z++) {
                for (int x = 0; x < structure.width(); x++) {
                    char key = structure.keyAt(x, y, z);
                    if (key == ' ') continue;
                    KeyDefinition keyDefinition = structure.keys().get(key);
                    if (keyDefinition == null) return BuildResult.error("multiblock.kmutliblock.undefined_key", Character.toString(key));
                    if (keyDefinition.controller()) continue;
                    BlockPos worldPos = MultiblockValidator.toWorldPos(controllerPos, facing,
                            structure.controllerOffset(), x, y, z);
                    if (outsideHeight.test(worldPos)) {
                        return BuildResult.error("message.kmutliblock.builder.outside_height", MultiblockSelection.formatPos(worldPos));
                    }
                    if (keyDefinition.air()) {
                        placements.add(new Placement(worldPos, Blocks.AIR.defaultBlockState(), false));
                        continue;
                    }
                    Set<PartRole> allowed = structure.keyAllowedParts().getOrDefault(key, structure.allowedParts());
                    PartRole requiredRole = chooseRequiredRole(allowed, remaining);
                    if (structure.replaceableKeys().contains(key) && requiredRole != null) {
                        var range = structure.keyVoltageRanges().get(key);
                        if (requiredRole == PartRole.ENERGY_INPUT && dev.oriontech.neoforge.registry.ModDronePort.ID.equals(definition.id()))
                            range = new dev.kmutliblock.multiblock.VoltageTierRange(NFVoltageTier.EV, NFVoltageTier.LUV);
                        boolean combustion = dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ID.equals(definition.id());
                        Direction outward = combustion && y == 0 ? Direction.DOWN : facing;
                        if (key == 'D' && dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID.equals(definition.id()))
                            outward = facing.getCounterClockWise();
                        BlockState requiredPart = combustion && requiredRole == PartRole.ENERGY_OUTPUT
                                ? combustionOutput(facing.getOpposite()) : partState(requiredRole, range, outward);
                        if (requiredPart == null) {
                            return BuildResult.error("message.kmutliblock.builder.no_placeable", Character.toString(key));
                        }
                        remaining.compute(requiredRole, (ignored, count) -> count - 1);
                        placements.add(new Placement(worldPos, requiredPart, true));
                        parts++;
                        continue;
                    }
                    BlockState explicit = explicitStates.computeIfAbsent(key, ignored -> explicitBlock(keyDefinition));
                    if (explicit != null) {
                        if (explicit.getBlock() instanceof dev.oriontech.neoforge.block.LargeMotorBlock
                                && dev.oriontech.neoforge.registry.ModAirCompressor.ID.equals(definition.id()))
                            explicit=explicit.setValue(dev.oriontech.neoforge.block.LargeMotorBlock.FACING,z==1?facing.getOpposite():facing);
                        if (explicit.getBlock() instanceof dev.oriontech.neoforge.turbine.RotorHolderBlock)
                            explicit = explicit.setValue(MachinePartStateProperties.FACING, facing.getClockWise());
                        placements.add(new Placement(worldPos, explicit, false));
                        continue;
                    }
                    PartRole role = chooseRole(allowed, remaining);
                    BlockState partState = role == null ? null
                            : partState(role, structure.keyVoltageRanges().get(key), facing);
                    if (partState == null) {
                        return BuildResult.error("message.kmutliblock.builder.no_placeable", Character.toString(key));
                    }
                    if (remaining.getOrDefault(role, 0) > 0) remaining.compute(role, (ignored, count) -> count - 1);
                    placements.add(new Placement(worldPos, partState, true));
                    parts++;
                }
            }
        }
        for (Map.Entry<PartRole, Integer> entry : remaining.entrySet()) {
            if (entry.getValue() > 0) {
                return BuildResult.error("message.kmutliblock.builder.no_placeable", entry.getKey().id());
            }
        }
        return new BuildResult(null, null, placements.size(), parts);
    }

    private static BlockState explicitBlock(KeyDefinition key) {
        for (ResourceLocation id : key.blocks().stream().sorted().toList()) {
            Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            if (block == null) continue;
            BlockState state = key.placement(block);
            if (state != null) return state;
        }
        for (var tag : key.tags()) {
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!block.defaultBlockState().is(tag)) continue;
                BlockState state = key.placement(block);
                if (state != null) return state;
            }
        }
        return null;
    }

    private static PartRole chooseRole(Set<PartRole> allowed, Map<PartRole, Integer> remaining) {
        PartRole selected = null;
        int largestDeficit = 0;
        for (PartRole role : ROLE_ORDER) {
            if (!allowed.contains(role)) continue;
            int deficit = remaining.getOrDefault(role, 0);
            if (selected == null || deficit > largestDeficit) {
                selected = role;
                largestDeficit = deficit;
            }
        }
        return selected;
    }

    private static PartRole chooseRequiredRole(Set<PartRole> allowed, Map<PartRole, Integer> remaining) {
        PartRole selected = null;
        int largestDeficit = 0;
        for (PartRole role : ROLE_ORDER) {
            int deficit = remaining.getOrDefault(role, 0);
            if (allowed.contains(role) && deficit > largestDeficit) {
                selected = role;
                largestDeficit = deficit;
            }
        }
        return selected;
    }

    // EV 8A is the smallest EV output that can carry the full oxygen boost.
    private static BlockState combustionOutput(Direction facing) {
        for (var entry : ApiContent.ALL_ENERGY_OUTPUT_HATCHES) {
            var hatch = entry.get();
            if (hatch.tier() == NFVoltageTier.EV && hatch.outputAmps() == 8)
                return hatch.defaultBlockState().setValue(MachinePartStateProperties.FACING, facing);
        }
        return null;
    }

    private static BlockState partState(
            PartRole role,
            dev.kmutliblock.multiblock.VoltageTierRange range,
            Direction facing
    ) {
        NFVoltageTier tier = range == null ? NFVoltageTier.LV : range.min();
        BlockState state = switch (role) {
            case ITEM_INPUT -> ApiContent.ITEM_INPUT_BUSES.get(tier).get().defaultBlockState();
            case ITEM_OUTPUT -> ApiContent.ITEM_OUTPUT_BUSES.get(tier).get().defaultBlockState();
            case FLUID_INPUT -> ApiContent.FLUID_INPUT_HATCHES.get(tier).get().defaultBlockState();
            case FLUID_OUTPUT -> ApiContent.FLUID_OUTPUT_HATCHES.get(tier).get().defaultBlockState();
            case ENERGY_INPUT -> ApiContent.ENERGY_INPUT_HATCHES.get(tier).get().defaultBlockState();
            case ENERGY_OUTPUT -> ApiContent.ENERGY_OUTPUT_HATCHES.get(tier).get().defaultBlockState();
            case CONFIGURATION -> dev.oriontech.neoforge.registry.ModDronePort.HATCH.get().defaultBlockState();
            case DATA_ACCESS_INPUT -> dev.oriontech.neoforge.registry.ModDataBank.INPUT.get().defaultBlockState();
            case DATA_ACCESS_OUTPUT -> dev.oriontech.neoforge.registry.ModDataBank.OUTPUT.get().defaultBlockState();
            case HEAT -> dev.oriontech.neoforge.heat.Heat.HATCH.get().defaultBlockState();
            case ACTIVE_CRAFTING -> dev.oriontech.neoforge.me.MeHatches.ACTIVE_MODULE.get().defaultBlockState();
            case PRESSURE_INPUT, PRESSURE_OUTPUT -> dev.oriontech.neoforge.pressure.Pressure.PORTS.stream()
                    .filter(port -> port.role()==role && (range==null || range.contains(port.tier())))
                    .map(port -> port.block().get().defaultBlockState()).findFirst().orElse(null);
            case PARALLEL_HATCH -> {
                var hatch = ApiContent.PARALLEL_HATCHES.get(tier);
                if (hatch == null) hatch = ApiContent.PARALLEL_HATCHES.values().stream().findFirst().orElse(null);
                yield hatch == null ? null : hatch.get().defaultBlockState();
            }
        };
        return state == null ? null : state.setValue(MachinePartStateProperties.FACING, facing);
    }

    /** A creative build lives only as long as its loaded controller. Never request chunk tickets. */
    public static final class BuildTask {
        private final java.util.UUID owner;
        private final Direction facing;
        private final MachineDefinition definition;
        private final List<Placement> placements;
        private final BuildResult result;
        private int cursor;

        private BuildTask(java.util.UUID owner, Direction facing, MachineDefinition definition,
                List<Placement> placements, BuildResult result) {
            this.owner = owner;
            this.facing = facing;
            this.definition = definition;
            this.placements = placements;
            this.result = result;
        }

        public boolean tick(ServerLevel level, ApiMachineControllerBlockEntity controller) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
            if (player == null || player.serverLevel() != level || !player.getAbilities().instabuild
                    || controller.getBlockState().getValue(MachineControllerBlock.FACING) != facing
                    || findDefinition(definition.id()) != definition) return true;
            long start = System.nanoTime();
            int end = Math.min(cursor + 192, placements.size());
            while (cursor < end) {
                Placement next = placements.get(cursor++);
                if (!level.hasChunkAt(next.pos())) {
                    player.sendSystemMessage(Component.translatable("message.orionstech.cnc.unloaded").withStyle(ChatFormatting.RED));
                    return true;
                }
                level.setBlock(next.pos(), next.state(), 3);
                if (controller.isRemoved()) return true;
                if (System.nanoTime() - start >= 2_000_000L) break;
            }
            if (cursor < placements.size()) return false;
            player.sendSystemMessage(Component.translatable("message.kmutliblock.builder.built_structure",
                    definition.displayName(), definition.defaultStructure().id(), result.blocks(), result.parts()));
            return true;
        }
    }

    private record Placement(BlockPos pos, BlockState state, boolean part) { }
    public record BuildResult(String errorKey, Object errorArgument, int blocks, int parts) {
        private static BuildResult error(String key, Object argument) { return new BuildResult(key, argument, 0, 0); }
    }
}

