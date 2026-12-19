package dev.spacedcore.item;

import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.voltage.NFVoltageTier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class MultiblockPatternToolItem extends Item {
    private static final String KEY_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789@$%&*+=?!:;";
    private static final Map<UUID, Selection> SERVER_SELECTIONS = new HashMap<>();
    private static final Map<UUID, Selection> CLIENT_SELECTIONS = new HashMap<>();

    public MultiblockPatternToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_pattern_tool.select")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_pattern_tool.copy")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("tooltip.spaced_core.multiblock_pattern_tool.clear")
                .withStyle(ChatFormatting.GRAY));
    }

    public static boolean handleRightClickBlock(Player player, InteractionHand hand, Level level, BlockPos pos) {
        if (!(player.getItemInHand(hand).getItem() instanceof MultiblockPatternToolItem)) {
            return false;
        }

        if (player.isShiftKeyDown()) {
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                generatePattern(serverPlayer, level, pos);
            }
            return true;
        }

        boolean removed = toggleSelection(player, level, pos);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            Selection selection = selectionFor(serverPlayer, level.dimension(), false);
            player.sendSystemMessage(Component.translatable(
                    removed
                            ? "message.spaced_core.multiblock_pattern_tool.removed"
                            : "message.spaced_core.multiblock_pattern_tool.selected",
                    formatPos(pos),
                    selection.positions().size()
            ));
        }
        return true;
    }

    public static boolean handleRightClickAir(Player player, InteractionHand hand, Level level) {
        if (!(player.getItemInHand(hand).getItem() instanceof MultiblockPatternToolItem)
                || !player.isShiftKeyDown()) {
            return false;
        }

        clearSelection(player, level);
        MultiblockAreaSelectorItem.clearPendingPoint(player, level);
        if (!level.isClientSide() && player instanceof ServerPlayer) {
            player.sendSystemMessage(Component.translatable("message.spaced_core.multiblock_pattern_tool.cleared"));
        }
        return true;
    }

    public static Set<BlockPos> clientSelectedPositions(Player player, ResourceKey<Level> dimension) {
        Selection selection = CLIENT_SELECTIONS.get(player.getUUID());
        if (selection == null || !selection.dimension().equals(dimension)) {
            return Set.of();
        }
        return Set.copyOf(selection.positions());
    }

    public static boolean selectPosition(Player player, Level level, BlockPos pos) {
        Selection selection = selectionFor(player, level.dimension(), level.isClientSide());
        BlockPos immutablePos = pos.immutable();
        boolean added = selection.positions().add(immutablePos);
        return added;
    }

    public static int addBoxSelection(Player player, Level level, BlockPos first, BlockPos second) {
        Selection selection = selectionFor(player, level.dimension(), level.isClientSide());
        int minX = Math.min(first.getX(), second.getX());
        int minY = Math.min(first.getY(), second.getY());
        int minZ = Math.min(first.getZ(), second.getZ());
        int maxX = Math.max(first.getX(), second.getX());
        int maxY = Math.max(first.getY(), second.getY());
        int maxZ = Math.max(first.getZ(), second.getZ());
        int added = 0;
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level.getBlockState(pos).isAir()) {
                        continue;
                    }
                    if (selection.positions().add(pos.immutable())) {
                        added++;
                    }
                }
            }
        }
        return added;
    }

    public static int selectedCount(Player player, Level level) {
        Selection selection = selectionFor(player, level.dimension(), level.isClientSide());
        return selection.positions().size();
    }

    public static void clearSelection(Player player, Level level) {
        selectionMap(level.isClientSide()).remove(player.getUUID());
    }

    private static boolean toggleSelection(Player player, Level level, BlockPos pos) {
        Selection selection = selectionFor(player, level.dimension(), level.isClientSide());
        BlockPos immutablePos = pos.immutable();
        boolean removed = selection.positions().remove(immutablePos);
        if (!removed) {
            selection.positions().add(immutablePos);
        }
        return removed;
    }

    private static void generatePattern(ServerPlayer player, Level level, BlockPos controllerPos) {
        Direction facing = controllerFacing(level, controllerPos);
        if (facing == null) {
            player.sendSystemMessage(Component.translatable(
                    "message.spaced_core.multiblock_pattern_tool.no_controller_facing"
            ).withStyle(ChatFormatting.RED));
            return;
        }

        Selection selection = selectionFor(player, level.dimension(), false);
        LinkedHashSet<BlockPos> positions = new LinkedHashSet<>(selection.positions());
        positions.add(controllerPos.immutable());

        if (positions.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.spaced_core.multiblock_pattern_tool.no_selection"));
            return;
        }

        Bounds bounds = Bounds.of(positions, controllerPos, facing);
        GeneratedPattern generated = buildPattern(level, controllerPos, facing, positions, bounds);
        if (generated.error() != null) {
            player.sendSystemMessage(Component.translatable(
                    generated.error(),
                    generated.errorValue()
            ).withStyle(ChatFormatting.RED));
            return;
        }

        player.sendSystemMessage(Component.translatable(
                "message.spaced_core.multiblock_pattern_tool.generated",
                Component.literal(String.valueOf(positions.size())).withStyle(ChatFormatting.YELLOW),
                Component.literal(formatPos(controllerPos)).withStyle(ChatFormatting.YELLOW),
                Component.literal(facing.getName()).withStyle(ChatFormatting.YELLOW)
        ));
        player.sendSystemMessage(Component.translatable("message.spaced_core.multiblock_pattern_tool.copy")
                .withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, generated.json()))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("message.spaced_core.multiblock_pattern_tool.copy.hover")
                        ))));
    }

    private static GeneratedPattern buildPattern(
            Level level,
            BlockPos controllerPos,
            Direction facing,
            LinkedHashSet<BlockPos> selectedPositions,
            Bounds bounds
    ) {
        Map<GeneratedKey, Character> generatedKeys = new LinkedHashMap<>();
        List<List<String>> layers = new ArrayList<>();

        for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
            List<String> layer = new ArrayList<>();
            for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                StringBuilder row = new StringBuilder();
                for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
                    BlockPos pos = toWorldPos(controllerPos, facing, x, y, z);
                    if (pos.equals(controllerPos)) {
                        row.append('#');
                    } else if (!selectedPositions.contains(pos)) {
                        row.append(' ');
                    } else {
                        BlockState state = level.getBlockState(pos);
                        if (state.isAir()) {
                            row.append(' ');
                        } else {
                            GeneratedKey generatedKey = generatedKeyFor(state);
                            Character key = generatedKeys.get(generatedKey);
                            if (key == null) {
                                if (generatedKeys.size() >= KEY_CHARS.length()) {
                                    return new GeneratedPattern(
                                            "",
                                            "message.spaced_core.multiblock_pattern_tool.too_many_blocks",
                                            KEY_CHARS.length()
                                    );
                                }
                                key = KEY_CHARS.charAt(generatedKeys.size());
                                generatedKeys.put(generatedKey, key);
                            }
                            row.append(key.charValue());
                        }
                    }
                }
                layer.add(row.toString());
            }
            layers.add(layer);
        }

        return new GeneratedPattern(toJson(controllerPos, bounds, layers, generatedKeys), null, 0);
    }

    private static String toJson(
            BlockPos controllerPos,
            Bounds bounds,
            List<List<String>> layers,
            Map<GeneratedKey, Character> generatedKeys
    ) {
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"display_name\": \"Generated Multiblock\",\n");
        json.append("  \"controller_offset\": [")
                .append(-bounds.minX())
                .append(", ")
                .append(-bounds.minY())
                .append(", ")
                .append(-bounds.minZ())
                .append("],\n");
        json.append("  \"layers\": [\n");
        for (int layerIndex = 0; layerIndex < layers.size(); layerIndex++) {
            List<String> layer = layers.get(layerIndex);
            json.append("    [\n");
            for (int rowIndex = 0; rowIndex < layer.size(); rowIndex++) {
                json.append("      ");
                appendJsonString(json, layer.get(rowIndex));
                if (rowIndex + 1 < layer.size()) {
                    json.append(',');
                }
                json.append('\n');
            }
            json.append("    ]");
            if (layerIndex + 1 < layers.size()) {
                json.append(',');
            }
            json.append('\n');
        }
        json.append("  ],\n");
        json.append("  \"keys\": {\n");
        json.append("    \"#\": {\n");
        json.append("      \"controller\": true\n");
        json.append("    },\n");
        for (Map.Entry<GeneratedKey, Character> entry : generatedKeys.entrySet()) {
            json.append("    ");
            appendJsonString(json, String.valueOf(entry.getValue()));
            json.append(": {\n");
            if (entry.getKey().blocks().isEmpty()) {
                json.append("      \"blocks\": []\n");
            } else {
                json.append("      \"blocks\": [\n");
                for (int blockIndex = 0; blockIndex < entry.getKey().blocks().size(); blockIndex++) {
                    json.append("        ");
                    appendJsonString(json, entry.getKey().blocks().get(blockIndex).toString());
                    if (blockIndex + 1 < entry.getKey().blocks().size()) {
                        json.append(',');
                    }
                    json.append('\n');
                }
                json.append("      ]\n");
            }
            json.append("    },\n");
        }
        json.append("    \" \": {\n");
        json.append("      \"wildcard\": true\n");
        json.append("    }\n");
        json.append("  },\n");
        json.append("  \"parts\": {\n");
        LinkedHashSet<PartRole> allowedRoles = new LinkedHashSet<>();
        List<Map.Entry<GeneratedKey, Character>> replaceableEntries = generatedKeys.entrySet().stream()
                .filter(entry -> entry.getKey().isReplaceable())
                .toList();
        for (Map.Entry<GeneratedKey, Character> entry : replaceableEntries) {
            allowedRoles.addAll(entry.getKey().roles());
        }
        json.append("    \"replaceable_keys\": [");
        for (int replaceableIndex = 0; replaceableIndex < replaceableEntries.size(); replaceableIndex++) {
            if (replaceableIndex > 0) {
                json.append(", ");
            }
            appendJsonString(json, String.valueOf(replaceableEntries.get(replaceableIndex).getValue()));
        }
        json.append("],\n");
        json.append("    \"allowed\": [");
        int allowedIndex = 0;
        for (PartRole role : allowedRoles) {
            if (allowedIndex > 0) {
                json.append(", ");
            }
            appendJsonString(json, role.id());
            allowedIndex++;
        }
        json.append("],\n");
        json.append("    \"key_allowed\": {\n");
        for (int replaceableIndex = 0; replaceableIndex < replaceableEntries.size(); replaceableIndex++) {
            Map.Entry<GeneratedKey, Character> entry = replaceableEntries.get(replaceableIndex);
            json.append("      ");
            appendJsonString(json, String.valueOf(entry.getValue()));
            json.append(": [");
            for (int roleIndex = 0; roleIndex < entry.getKey().roles().size(); roleIndex++) {
                if (roleIndex > 0) {
                    json.append(", ");
                }
                appendJsonString(json, entry.getKey().roles().get(roleIndex).id());
            }
            json.append("]");
            if (replaceableIndex + 1 < replaceableEntries.size()) {
                json.append(',');
            }
            json.append('\n');
        }
        json.append("    },\n");
        json.append("    \"key_voltage_ranges\": {\n");
        for (int replaceableIndex = 0; replaceableIndex < replaceableEntries.size(); replaceableIndex++) {
            Map.Entry<GeneratedKey, Character> entry = replaceableEntries.get(replaceableIndex);
            json.append("      ");
            appendJsonString(json, String.valueOf(entry.getValue()));
            json.append(": {\n");
            json.append("        \"min\": ");
            appendJsonString(json, entry.getKey().minTier().id());
            json.append(",\n");
            json.append("        \"max\": ");
            appendJsonString(json, entry.getKey().maxTier().id());
            json.append('\n');
            json.append("      }");
            if (replaceableIndex + 1 < replaceableEntries.size()) {
                json.append(',');
            }
            json.append('\n');
        }
        json.append("    },\n");
        json.append("    \"minimum\": {}\n");
        json.append("  }\n");
        json.append("}\n");
        return json.toString();
    }

    private static GeneratedKey generatedKeyFor(BlockState state) {
        return GeneratedKey.block(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static void appendJsonString(StringBuilder builder, String value) {
        builder.append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '\\' -> builder.append("\\\\");
                case '"' -> builder.append("\\\"");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> builder.append(character);
            }
        }
        builder.append('"');
    }

    private static Selection selectionFor(Player player, ResourceKey<Level> dimension, boolean clientSide) {
        Map<UUID, Selection> selections = selectionMap(clientSide);
        Selection selection = selections.get(player.getUUID());
        if (selection == null || !selection.dimension().equals(dimension)) {
            selection = new Selection(dimension, new LinkedHashSet<>());
            selections.put(player.getUUID(), selection);
        }
        return selection;
    }

    private static Map<UUID, Selection> selectionMap(boolean clientSide) {
        return clientSide ? CLIENT_SELECTIONS : SERVER_SELECTIONS;
    }

    private static Direction controllerFacing(Level level, BlockPos controllerPos) {
        BlockState state = level.getBlockState(controllerPos);
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        return null;
    }

    private static BlockPos toLocalPos(BlockPos controllerPos, Direction facing, BlockPos worldPos) {
        BlockPos delta = worldPos.subtract(controllerPos);
        Direction right = facing.getClockWise();
        Direction back = facing.getOpposite();
        int localX = dot(delta, right);
        int localY = delta.getY();
        int localZ = dot(delta, back);
        return new BlockPos(localX, localY, localZ);
    }

    private static BlockPos toWorldPos(BlockPos controllerPos, Direction facing, int localX, int localY, int localZ) {
        Direction right = facing.getClockWise();
        Direction back = facing.getOpposite();
        return controllerPos
                .relative(right, localX)
                .above(localY)
                .relative(back, localZ);
    }

    private static int dot(BlockPos offset, Direction direction) {
        return offset.getX() * direction.getStepX()
                + offset.getY() * direction.getStepY()
                + offset.getZ() * direction.getStepZ();
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private record Selection(ResourceKey<Level> dimension, LinkedHashSet<BlockPos> positions) {
    }

    private record GeneratedPattern(String json, String error, int errorValue) {
    }

    private record GeneratedKey(
            String id,
            List<ResourceLocation> blocks,
            List<PartRole> roles,
            NFVoltageTier minTier,
            NFVoltageTier maxTier
    ) {
        private static GeneratedKey block(ResourceLocation blockId) {
            return new GeneratedKey("block:" + blockId, List.of(blockId), List.of(), NFVoltageTier.LV, NFVoltageTier.ULV);
        }

        private static GeneratedKey replaceable(String id, NFVoltageTier minTier, NFVoltageTier maxTier, PartRole... roles) {
            if (minTier.ordinal() > maxTier.ordinal()) {
                NFVoltageTier originalMin = minTier;
                minTier = maxTier;
                maxTier = originalMin;
            }
            return new GeneratedKey("replaceable:" + id + ":" + minTier.id() + ":" + maxTier.id(), List.of(), List.of(roles), minTier, maxTier);
        }

        private boolean isReplaceable() {
            return !this.roles.isEmpty();
        }
    }

    private record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        private static Bounds of(Iterable<BlockPos> positions, BlockPos controllerPos, Direction facing) {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            int maxZ = Integer.MIN_VALUE;
            for (BlockPos pos : positions) {
                BlockPos localPos = toLocalPos(controllerPos, facing, pos);
                minX = Math.min(minX, localPos.getX());
                minY = Math.min(minY, localPos.getY());
                minZ = Math.min(minZ, localPos.getZ());
                maxX = Math.max(maxX, localPos.getX());
                maxY = Math.max(maxY, localPos.getY());
                maxZ = Math.max(maxZ, localPos.getZ());
            }
            return new Bounds(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }
}
