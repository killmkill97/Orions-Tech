package dev.kmutliblock.item;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Selects placed blocks and exports a data-pack-ready Kmutliblock definition. */
public final class MultiblockPatternToolItem extends Item {
    private static final String KEY_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    public MultiblockPatternToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.kmutliblock.multiblock_pattern_tool.select").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.kmutliblock.multiblock_pattern_tool.export").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.kmutliblock.multiblock_pattern_tool.clear").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                if (level.getBlockState(pos).getBlock() instanceof MachineControllerBlock && player instanceof ServerPlayer serverPlayer) {
                    exportPattern(serverPlayer, level, pos);
                } else {
                    player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.not_controller").withStyle(ChatFormatting.RED));
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        if (player instanceof ServerPlayer serverPlayer) {
            boolean added = MultiblockSelection.toggle(serverPlayer, pos);
            player.sendSystemMessage(Component.translatable(
                    added ? "message.kmutliblock.pattern.selected" : "message.kmutliblock.pattern.removed",
                    MultiblockSelection.formatPos(pos), MultiblockSelection.count(player, level)));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }
        MultiblockSelection.clear(player, level);
        if (!level.isClientSide()) {
            player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.cleared"));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    public static Set<BlockPos> clientSelectedPositions(Player player, ResourceKey<Level> dimension) {
        return MultiblockSelection.positions(player, dimension);
    }

    private static void exportPattern(ServerPlayer player, Level level, BlockPos controllerPos) {
        if (MultiblockSelection.busy(player)) return;
        Set<BlockPos> selected = MultiblockSelection.serverPositions(player, level);
        if (selected.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.empty").withStyle(ChatFormatting.RED));
            return;
        }
        BlockState controllerState = level.getBlockState(controllerPos);
        if (!controllerState.hasProperty(MachineControllerBlock.FACING)) {
            player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.not_controller").withStyle(ChatFormatting.RED));
            return;
        }
        Direction facing = controllerState.getValue(MachineControllerBlock.FACING);
        Map<BlockPos, LocalPos> localPositions = new LinkedHashMap<>();
        int minX = 0, maxX = 0, minY = 0, maxY = 0, minZ = 0, maxZ = 0;
        for (BlockPos pos : selected) {
            if (pos.equals(controllerPos)) {
                continue;
            }
            LocalPos local = toLocal(pos, controllerPos, facing);
            localPositions.put(pos, local);
            minX = Math.min(minX, local.x); maxX = Math.max(maxX, local.x);
            minY = Math.min(minY, local.y); maxY = Math.max(maxY, local.y);
            minZ = Math.min(minZ, local.z); maxZ = Math.max(maxZ, local.z);
        }
        if (localPositions.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.empty").withStyle(ChatFormatting.RED));
            return;
        }

        int width = maxX - minX + 1, depth = maxZ - minZ + 1, height = maxY - minY + 1;
        // Opposite corners alone can span an enormous empty box. Check before allocating it.
        if ((long) height * depth > PatternCopyPayload.MAX_BYTES / (width + 10L)) {
            tooLarge(player);
            return;
        }
        char[] cells = new char[width * depth * height];
        Arrays.fill(cells, ' ');
        cells[(-minY * depth - minZ) * width - minX] = '#';
        Map<BlockKey, Character> keys = new LinkedHashMap<>();
        Map<PartRole, Integer> partCounts = new EnumMap<>(PartRole.class);
        for (Map.Entry<BlockPos, LocalPos> entry : localPositions.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState state = level.getBlockState(pos);
            BlockEntity entity = level.getBlockEntity(pos);
            BlockKey key = entity instanceof MultiblockPart part
                    ? new BlockKey(null, part.role(), part.tier())
                    : new BlockKey(BuiltInRegistries.BLOCK.getKey(state.getBlock()), null, null);
            Character character = keys.get(key);
            if (character == null) {
                if (keys.size() >= KEY_CHARS.length()) {
                    player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.too_many_types", KEY_CHARS.length()).withStyle(ChatFormatting.RED));
                    return;
                }
                character = KEY_CHARS.charAt(keys.size());
                keys.put(key, character);
            }
            LocalPos local = entry.getValue();
            cells[((local.y - minY) * depth + local.z - minZ) * width + local.x - minX] = character;
            if (key.role != null) {
                partCounts.merge(key.role, 1, Integer::sum);
            }
        }

        JsonArray layers = new JsonArray();
        int offset = 0;
        for (int y = 0; y < height; y++) {
            JsonArray rows = new JsonArray();
            for (int z = 0; z < depth; z++) {
                rows.add(new String(cells, offset, width));
                offset += width;
            }
            layers.add(rows);
        }
        byte[] json = createJson(minX, minY, minZ, layers, keys, partCounts,
                ((MachineControllerBlock) controllerState.getBlock()).machineId()).getBytes(StandardCharsets.UTF_8);
        if (json.length > PatternCopyPayload.MAX_BYTES) {
            tooLarge(player);
            return;
        }
        player.sendSystemMessage(Component.translatable(
                "message.kmutliblock.pattern.generated", localPositions.size(),
                MultiblockSelection.formatPos(controllerPos), facing.getName()));
        PatternCopyPayload.send(player, json);
    }

    private static void tooLarge(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("message.kmutliblock.pattern.too_large",
                PatternCopyPayload.MAX_BYTES / (1024 * 1024)).withStyle(ChatFormatting.RED));
    }

    private static String createJson(int minX, int minY, int minZ, JsonArray layers,
            Map<BlockKey, Character> keys, Map<PartRole, Integer> partCounts, ResourceLocation machineId) {
        JsonObject root = new JsonObject();
        root.addProperty("display_name", "Generated Multiblock");
        root.addProperty("machine_nbt", machineId == null ? "orionstech:generated_multiblock" : machineId.toString());
        JsonArray offset = new JsonArray();
        offset.add(-minX); offset.add(-minY); offset.add(-minZ);
        root.add("controller_offset", offset);
        root.add("layers", layers);

        JsonObject keyJson = new JsonObject();
        JsonArray replaceable = new JsonArray();
        JsonArray allowed = new JsonArray();
        JsonObject keyAllowed = new JsonObject();
        JsonObject keyRanges = new JsonObject();
        Set<PartRole> roles = new LinkedHashSet<>();
        for (Map.Entry<BlockKey, Character> entry : keys.entrySet()) {
            String letter = entry.getValue().toString();
            BlockKey key = entry.getKey();
            JsonObject definition = new JsonObject();
            if (key.role == null) {
                JsonArray blocks = new JsonArray();
                blocks.add(key.block.toString());
                definition.add("blocks", blocks);
            } else {
                definition.add("blocks", new JsonArray());
                replaceable.add(letter);
                roles.add(key.role);
                JsonArray keyRole = new JsonArray(); keyRole.add(key.role.id());
                keyAllowed.add(letter, keyRole);
                JsonObject range = new JsonObject();
                range.addProperty("min", key.tier.id());
                range.addProperty("max", key.tier.id());
                keyRanges.add(letter, range);
            }
            keyJson.add(letter, definition);
        }
        JsonObject controller = new JsonObject(); controller.addProperty("controller", true);
        keyJson.add("#", controller);
        root.add("keys", keyJson);

        JsonObject parts = new JsonObject();
        parts.add("replaceable_keys", replaceable);
        JsonArray allowedArray = new JsonArray();
        for (PartRole role : PartRole.values()) if (roles.contains(role)) allowedArray.add(role.id());
        parts.add("allowed", allowedArray);
        parts.add("key_allowed", keyAllowed);
        parts.add("key_voltage_ranges", keyRanges);
        JsonObject minimum = new JsonObject();
        partCounts.forEach((role, count) -> minimum.addProperty(role.id(), count));
        parts.add("minimum", minimum);
        parts.add("maximum", new JsonObject());
        root.add("parts", parts);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    private static LocalPos toLocal(BlockPos pos, BlockPos origin, Direction facing) {
        int dx = pos.getX() - origin.getX();
        int dy = pos.getY() - origin.getY();
        int dz = pos.getZ() - origin.getZ();
        Direction right = facing.getClockWise();
        Direction back = facing.getOpposite();
        return new LocalPos(dx * right.getStepX() + dz * right.getStepZ(), dy,
                dx * back.getStepX() + dz * back.getStepZ());
    }

    private record LocalPos(int x, int y, int z) { }
    private record BlockKey(ResourceLocation block, PartRole role, NFVoltageTier tier) { }
}

