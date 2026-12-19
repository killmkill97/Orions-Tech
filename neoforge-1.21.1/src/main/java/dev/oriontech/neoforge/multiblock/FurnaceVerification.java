package dev.oriontech.neoforge.multiblock;

import com.mojang.logging.LogUtils;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.multiblock.MultiblockValidator;
import dev.kmutliblock.recipe.MultiblockRecipeCallbacks;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.oriontech.neoforge.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** -PverifyFurnace로만 활성화되는 복사 월드의 실제 게임 엔진 회귀 점검. */
public final class FurnaceVerification {
    private static long started = -1;
    private static boolean done;
    private static BlockPos target;
    private static long initialSteam = -1;
    private static int initialOutput;
    private static final java.util.Map<BlockPos, net.neoforged.neoforge.fluids.FluidStack> HELD_STEAM = new java.util.HashMap<>();
    private static int pausedProgress;
    private static boolean pausePassed;
    private static boolean startPassed;
    private static BlockPos brokenCasing;
    private FurnaceVerification() {}

    public static void tick(ServerTickEvent.Post event) {
        if (done) return;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getPlayerList().getPlayers().isEmpty()) return;
        if (!server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize()
                .getFileName().toString().equals("OrionFurnaceVerification")) return;
        var player = server.getPlayerList().getPlayers().getFirst();
        ServerLevel level = player.serverLevel();
        if (target == null) {
            int cx = player.chunkPosition().x;
            int cz = player.chunkPosition().z;
            for (int x = cx - 3; x <= cx + 3 && target == null; x++) {
                for (int z = cz - 3; z <= cz + 3 && target == null; z++) {
                    var chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) continue;
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (entity instanceof ApiMachineControllerBlockEntity controller
                                && controller.getBlockState().is(ModBlocks.STEAM_FURNACE_CONTROLLER.get())) {
                            target = controller.getBlockPos().immutable();
                            break;
                        }
                    }
                }
            }
            if (target == null) return;
            started = level.getGameTime();
            if (level.getBlockEntity(target) instanceof ApiMachineControllerBlockEntity controller) {
                if (Boolean.getBoolean("orionstech.verifyFurnace.internal")) {
                    replaceOutputBuses(level, controller);
                }
                initialOutput = outputs(level, controller);
                // 검증용 복사본에서만 사용자가 제시한 정확한 투입량으로 재현한다.
                controller.setVariable("inventory_0", "{count:1,id:\"minecraft:iron_ingot\"}");
                controller.setVariable("inventory_1", "{count:2,id:\"minecraft:coal\"}");
                controller.setVariable("inventory_2", "");
            }
        }
        if (!(level.getBlockEntity(target) instanceof ApiMachineControllerBlockEntity controller)) return;
        long elapsed = level.getGameTime() - started;
        long steam = steam(level, controller);
        if (initialSteam < 0) initialSteam = steam;
        if (elapsed == 40) {
            startPassed = "".equals(controller.getVariable("inventory_0"))
                    && "".equals(controller.getVariable("inventory_1")) && controller.processProgress() > 0;
            LogUtils.getLogger().info("FURNACE_VERIFY START_CONSUMED PASS={}", startPassed);
        }
        if (Boolean.getBoolean("orionstech.verifyFurnace.pause")) {
            if (elapsed == 200) {
                pausedProgress = controller.processProgress();
                for (var pos : hatchPositions(level, controller)) {
                    var hatch = (FluidHatchBlockEntity) level.getBlockEntity(pos);
                    var stack = hatch.storedFluid().copy();
                    if (!stack.isEmpty()) {
                        HELD_STEAM.put(pos, stack);
                        hatch.drainFluid(stack.getFluid(), stack.getAmount(), true);
                    }
                }
            }
            if (elapsed == 300) {
                pausePassed = controller.processProgress() == pausedProgress && steam == 0
                        && Boolean.TRUE.equals(controller.getVariable("batch_committed"))
                        && !controller.isRecipeProcessing();
                LogUtils.getLogger().info("FURNACE_VERIFY PAUSED ticks=100 progressBefore={} progressAfter={} PASS={}",
                        pausedProgress, controller.processProgress(), pausePassed);
                HELD_STEAM.forEach((pos, stack) -> ((FluidHatchBlockEntity) level.getBlockEntity(pos)).fillFluid(stack, true));
                HELD_STEAM.clear();
            }
        }
        if (Boolean.getBoolean("orionstech.verifyFurnace.break")) {
            if (elapsed == 200) {
                var structure = MultiblockDefinitions.get(SteamFurnaceRuntime.MACHINE_ID).orElseThrow().defaultStructure();
                var facing = controller.getBlockState().getValue(dev.kmutliblock.block.MachineControllerBlock.FACING);
                var casing = MultiblockValidator.toWorldPos(target, facing, structure.controllerOffset(), 0, 0, 0);
                brokenCasing = casing;
                level.setBlockAndUpdate(casing, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            }
            if (elapsed == 240) {
                boolean passed = startPassed && !controller.isFormed() && controller.processProgress() == 0
                        && "".equals(controller.getVariable("inventory_0"))
                        && "".equals(controller.getVariable("inventory_1"))
                        && outputs(level, controller) == initialOutput;
                LogUtils.getLogger().info("FURNACE_VERIFY STRUCTURE_BROKEN noRefund/noOutput PASS={}", passed);
                level.setBlockAndUpdate(brokenCasing, ModBlocks.REFRACTORY_BRICKS.get().defaultBlockState());
                done = true;
                return;
            }
        }
        int produced = outputs(level, controller) - initialOutput;
        if (elapsed > 0 && produced > 0) {
            boolean consumed = "".equals(controller.getVariable("inventory_0"))
                    && "".equals(controller.getVariable("inventory_1"));
            LogUtils.getLogger().info("FURNACE_VERIFY COMPLETED elapsed={} inputConsumed={} outputAdded={} steamBefore={} steamAfter={} delta={} PASS={}",
                    elapsed, consumed, produced, initialSteam, steam, initialSteam - steam,
                    startPassed && consumed && produced == 1 && initialSteam - steam == 12000
                            && (!Boolean.getBoolean("orionstech.verifyFurnace.pause") || pausePassed));
            done = true;
            return;
        }
        if (elapsed != 40 && elapsed % 200 != 0) return;
        var recipes = MultiblockRecipeRegistry.forMultiblock(SteamFurnaceRuntime.MACHINE_ID);
        LogUtils.getLogger().info("FURNACE_VERIFY elapsed={} pos={} formed={} structure={} progress={} recipe={} inventory={}",
                elapsed, target, controller.isFormed(), controller.formedStructureId(), controller.processProgress(),
                controller.currentRecipeId(), controller.saveWithoutMetadata(level.registryAccess()));
        for (var recipe : recipes) {
            boolean allowed = MultiblockRecipeCallbacks.testCondition(recipe, controller, level, target);
            LogUtils.getLogger().info("FURNACE_VERIFY condition={} requiredStructure={} duration={}",
                    allowed, recipe.requiredStructureId(), recipe.durationTicks());
            if (elapsed >= 40 && controller.isFormed() && !allowed) {
                LogUtils.getLogger().error("FURNACE_VERIFY REPRODUCED: formed structure does not match recipe requirement");
                done = true;
            }
        }
        if (elapsed >= 1400) {
            done = true;
            LogUtils.getLogger().error("FURNACE_VERIFY FAILED: no steel produced by 1400 ticks");
        }
    }

    private static java.util.List<BlockPos> hatchPositions(ServerLevel level, ApiMachineControllerBlockEntity controller) {
        var structure = MultiblockDefinitions.get(SteamFurnaceRuntime.MACHINE_ID).orElseThrow().defaultStructure();
        var facing = controller.getBlockState().getValue(dev.kmutliblock.block.MachineControllerBlock.FACING);
        var result = new java.util.ArrayList<BlockPos>();
        for (int x = 0; x < structure.width(); x++) for (int y = 0; y < structure.height(); y++)
            for (int z = 0; z < structure.depth(); z++) {
                var pos = MultiblockValidator.toWorldPos(controller.getBlockPos(), facing, structure.controllerOffset(), x, y, z);
                if (level.getBlockEntity(pos) instanceof FluidHatchBlockEntity) result.add(pos);
            }
        return result;
    }

    private static long steam(ServerLevel level, ApiMachineControllerBlockEntity controller) {
        var definition = MultiblockDefinitions.get(SteamFurnaceRuntime.MACHINE_ID).orElse(null);
        if (definition == null) return 0;
        var structure = definition.defaultStructure();
        var facing = controller.getBlockState().getValue(dev.kmutliblock.block.MachineControllerBlock.FACING);
        long total = 0;
        for (int x = 0; x < structure.width(); x++) for (int y = 0; y < structure.height(); y++)
            for (int z = 0; z < structure.depth(); z++) {
                var pos = MultiblockValidator.toWorldPos(controller.getBlockPos(), facing, structure.controllerOffset(), x, y, z);
                if (level.getBlockEntity(pos) instanceof FluidHatchBlockEntity hatch) {
                    var fluid = hatch.storedFluid();
                    if (!fluid.isEmpty()) total += fluid.getAmount();
                    if (started == level.getGameTime()) LogUtils.getLogger().info("FURNACE_VERIFY hatch={} fluid={} amount={} role={}",
                            pos, fluid.isEmpty() ? "empty" : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getFluid()),
                            fluid.getAmount(), hatch.role());
                }
            }
        return total;
    }

    private static int outputs(ServerLevel level, ApiMachineControllerBlockEntity controller) {
        int count = 0;
        Object value = controller.getVariable("inventory_3");
        if (value instanceof String encoded && !encoded.isBlank()) {
            try {
                var stack = net.minecraft.world.item.ItemStack.parseOptional(level.registryAccess(),
                        net.minecraft.nbt.TagParser.parseTag(encoded));
                if (stack.is(dev.oriontech.neoforge.registry.ModItems.STEEL_INGOT.get())) count += stack.getCount();
            } catch (Exception ignored) {}
        }
        var definition = MultiblockDefinitions.get(SteamFurnaceRuntime.MACHINE_ID).orElseThrow();
        var structure = definition.defaultStructure();
        var facing = controller.getBlockState().getValue(dev.kmutliblock.block.MachineControllerBlock.FACING);
        for (int x = 0; x < structure.width(); x++) for (int y = 0; y < structure.height(); y++)
            for (int z = 0; z < structure.depth(); z++) {
                var pos = MultiblockValidator.toWorldPos(controller.getBlockPos(), facing, structure.controllerOffset(), x, y, z);
                if (level.getBlockEntity(pos) instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity bus
                        && bus.role() == dev.kmutliblock.multiblock.PartRole.ITEM_OUTPUT) {
                    for (var entry : bus.storedItems()) {
                        if (entry.getValue().is(dev.oriontech.neoforge.registry.ModItems.STEEL_INGOT.get())) count += entry.getValue().getCount();
                    }
                    if (started == level.getGameTime()) LogUtils.getLogger().info("FURNACE_VERIFY outputBus={} contents={}", pos, bus.storedItems());
                }
            }
        return count;
    }

    private static void replaceOutputBuses(ServerLevel level, ApiMachineControllerBlockEntity controller) {
        var structure = MultiblockDefinitions.get(SteamFurnaceRuntime.MACHINE_ID).orElseThrow().defaultStructure();
        var facing = controller.getBlockState().getValue(dev.kmutliblock.block.MachineControllerBlock.FACING);
        for (int x = 0; x < structure.width(); x++) for (int y = 0; y < structure.height(); y++)
            for (int z = 0; z < structure.depth(); z++) {
                var pos = MultiblockValidator.toWorldPos(controller.getBlockPos(), facing, structure.controllerOffset(), x, y, z);
                if (level.getBlockEntity(pos) instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity bus
                        && bus.role() == dev.kmutliblock.multiblock.PartRole.ITEM_OUTPUT) {
                    level.setBlockAndUpdate(pos, ModBlocks.REFRACTORY_BRICKS.get().defaultBlockState());
                    LogUtils.getLogger().info("FURNACE_VERIFY copied world only: replaced output bus at {} for internal-output test", pos);
                }
            }
    }
}
