package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.multiblock.MultiblockRuntimeBehavior;
import dev.kmutliblock.multiblock.MultiblockRuntimeBehaviors;
import dev.kmutliblock.multiblock.MultiblockValidator;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.multiblock.StructureDefinition;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeCallbacks;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.ebf.EbfData;
import dev.oriontech.neoforge.registry.ModLargeChemicalReactor;
import dev.oriontech.neoforge.registry.ModMetalForming;
import dev.oriontech.neoforge.registry.ModLargeElectrolyzer;
import dev.kmutliblock.block.entity.ParallelHatchBlockEntity;
import dev.oriontech.neoforge.heat.ThermalBody;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.PerfectOverclock;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Shared power and overclock rules for recipe-driven controllers. */
public final class RecipeMultiblockOverclockRuntime {
    private static final ResourceLocation LASER_ID = ResourceLocation.parse("orionstech:precision_laser_engraver");
    private static final ResourceLocation COOLER_ID = ResourceLocation.parse("orionstech:vacuum_cooler");
    private static final String LASER_TIER = "precision_laser_engraver_tier";
    private static final String COOLER_TIER = "vacuum_cooler_tier";
    private static final ResourceLocation START_HOOK = ResourceLocation.parse("orionstech:recipe_multiblock/start");
    private static final ResourceLocation TICK_HOOK = ResourceLocation.parse("orionstech:recipe_multiblock/tick");
    private static final Map<ApiMachineControllerBlockEntity, List<BlockPos>> ENERGY_POSITIONS = new WeakHashMap<>();
    private static final Map<ApiMachineControllerBlockEntity, Integer> COIL_GRADES = new WeakHashMap<>();
    private static final Map<ApiMachineControllerBlockEntity, BlockPos> PARALLEL = new WeakHashMap<>();
    private static boolean hooksRegistered;

    public static int parallelLimit(ApiMachineControllerBlockEntity controller) {
        var pos = PARALLEL.get(controller);
        var level = controller.getLevel();
        return pos != null && level != null && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof ParallelHatchBlockEntity hatch ? hatch.configuredCores() : 1;
    }

    public static void register(ResourceLocation id) {
        MultiblockRuntimeBehaviors.register(id, new MultiblockRuntimeBehavior() {
            @Override
            public Component validateFormation(ServerLevel level, ApiMachineControllerBlockEntity controller,
                                                Direction facing, StructureDefinition structure) {
                var energy = new ArrayList<BlockPos>();
                PARALLEL.remove(controller);
                for (int y = 0; y < structure.height(); y++) {
                    for (int z = 0; z < structure.depth(); z++) {
                        for (int x = 0; x < structure.width(); x++) {
                            char key = structure.keyAt(x, y, z);
                            if (key == ' ' || key == '#') continue;
                            BlockPos pos = MultiblockValidator.toWorldPos(controller.getBlockPos(), facing,
                                    structure.controllerOffset(), x, y, z);
                            if (ModLargeChemicalReactor.ID.equals(id) && key == 'C') {
                                int grade = EbfData.grade(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()));
                                if (grade == 0) return Component.translatable("multiblock.orionstech.lcr.unknown_coil");
                                COIL_GRADES.put(controller, grade);
                            }
                            var part = level.getBlockEntity(pos);
                            if (part instanceof ParallelHatchBlockEntity) PARALLEL.put(controller, pos.immutable());
                            if (part instanceof EnergyInputHatchBlockEntity hatch
                                    && hatch.role() == PartRole.ENERGY_INPUT) energy.add(pos.immutable());
                        }
                    }
                }
                ENERGY_POSITIONS.put(controller, List.copyOf(energy));
                MultiblockCamouflage.track(controller, structure, supportsParallel(id) ? structure.casing() : null);
                return null;
            }

            @Override
            public ProcessingResult beforeRecipeProgress(ServerLevel level, ApiMachineControllerBlockEntity controller,
                                                          MultiblockRecipe recipe) {
                int selected = selected(controller);
                int required = PowerTier.forRecipePower(recipe.energyPerTick()).ordinal();
                boolean advance = !MachineWorkControl.paused(controller)
                        && selected >= required
                        && EbfRuntime.consumePower(energyHatches(controller), power(recipe, selected) * controller.batchParallel(), true);
                if (advance && ModMetalForming.ID.equals(id)) {
                    advance = controller.thermal.workFixed(ThermalBody.UNIT * MetalForming.BASE_HEAT
                            * recipe.parallelCosts().heatMultiplier(controller.batchParallel()));
                } else if (advance && ModLargeElectrolyzer.ID.equals(id)) {
                    advance = controller.thermal.work(recipe, 0);
                }
                controller.setFunctionRecipeEnergyPerTick(0);
                int step = speed(recipe, selected);
                if (advance && ModLargeChemicalReactor.ID.equals(id)) {
                    int base = recipe.durationTicks();
                    int duration = effectiveDuration(recipe, COIL_GRADES.getOrDefault(controller, 1), step);
                    int progress = controller.processProgress();
                    // Advance to the next whole working tick without accumulating floating-point error.
                    long nextTick = (long) elapsedTicks(progress, base, duration) + 1;
                    step = (int) Math.min(base, nextTick * base / duration) - progress;
                }
                controller.setFunctionRecipeSpeed(advance ? step : 0);
                return ProcessingResult.CONTINUE;
            }
        });

        if (!hooksRegistered) {
            MultiblockRecipeCallbacks.registerHook(START_HOOK,
                    (controller, level, pos, recipe) -> {
                        controller.setFunctionRecipeEnergyPerTick(0);
                        controller.setFunctionRecipeSpeed(0);
                        InheritedMachineRecipes.start(controller, recipe);
                    });
            MultiblockRecipeCallbacks.registerHook(TICK_HOOK,
                    (controller, level, pos, recipe) -> {
                        if (controller.functionRecipeSpeed() == 0 && controller.thermal == null
                                && controller.getBlockState().getValue(MachineControllerBlock.ACTIVE)) {
                            level.setBlock(pos, controller.getBlockState().setValue(MachineControllerBlock.ACTIVE, false), 3);
                        }
                    });
            hooksRegistered = true;
        }
    }

    public static boolean owns(ApiMachineControllerBlockEntity controller) {
        ResourceLocation id = controller.targetDefinitionId();
        return LASER_ID.equals(id) || COOLER_ID.equals(id) || ModLargeChemicalReactor.ID.equals(id) || supportsParallel(id);
    }

    public static boolean supportsParallel(ResourceLocation id) {
        return ModMetalForming.ID.equals(id) || ModLargeElectrolyzer.ID.equals(id);
    }

    public static MultiblockRecipe current(ApiMachineControllerBlockEntity controller) {
        try {
            return MultiblockRecipeRegistry.get(ResourceLocation.parse(controller.currentRecipeId())).orElse(null);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static List<EnergyInputHatchBlockEntity> energyHatches(ApiMachineControllerBlockEntity controller) {
        var result = new ArrayList<EnergyInputHatchBlockEntity>();
        if (controller == null || !controller.isFormed() || controller.getLevel() == null) return result;
        for (BlockPos pos : ENERGY_POSITIONS.getOrDefault(controller, List.of())) {
            if (!controller.getLevel().hasChunkAt(pos)) continue;
            if (controller.getLevel().getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity hatch
                    && !hatch.isRemoved() && hatch.role() == PartRole.ENERGY_INPUT) result.add(hatch);
        }
        return result;
    }

    public static int maximum(ApiMachineControllerBlockEntity controller) {
        long voltage = energyHatches(controller).stream()
                .mapToLong(hatch -> hatch.maximumInputVoltage(Direction.NORTH)).max().orElse(0);
        int maximum = 0;
        for (PowerTier tier : PowerTier.values()) if (tier.voltage() <= voltage) maximum = tier.ordinal();
        return maximum;
    }

    public static int selected(ApiMachineControllerBlockEntity controller) {
        int maximum = maximum(controller);
        Object stored = controller.getVariable(tierVariable(controller));
        return stored instanceof Number number && number.intValue() >= 0
                ? Math.clamp(number.intValue(), 0, maximum) : maximum;
    }

    public static boolean select(ApiMachineControllerBlockEntity controller, int tier) {
        if (controller == null || tier < 0 || tier > maximum(controller)) return false;
        return controller.setVariable(tierVariable(controller), tier);
    }

    public static int speed(MultiblockRecipe recipe, int selected) {
        if (ModLargeChemicalReactor.ID.equals(recipe.multiblockId())) {
            int minimum = PowerTier.forRecipePower(recipe.energyPerTick()).ordinal();
            return PerfectOverclock.factor(minimum, Math.max(minimum, selected));
        }
        return EbfRuntime.speed(recipe, selected);
    }

    public static int effectiveDuration(MultiblockRecipe recipe, int grade, int speed) {
        boolean singleChemical = ModLargeChemicalReactor.ID.equals(recipe.multiblockId())
                && InheritedMachineRecipes.isInherited(recipe);
        return coilDuration(recipe.durationTicks(), grade, singleChemical ? 2 * speed : speed);
    }

    public static int coilDuration(int base, int grade, int overclockSpeed) {
        long tenths = Math.max(0L, 11L - Math.max(1, grade));
        return Math.max(1, (int) Math.ceilDiv(base * tenths, 10L * overclockSpeed));
    }

    private static int elapsedTicks(int progress, int base, int duration) {
        return (int) Math.ceilDiv((long) progress * duration, base);
    }

    public static long power(MultiblockRecipe recipe, int selected) {
        if (ModLargeChemicalReactor.ID.equals(recipe.multiblockId())) {
            int minimum = PowerTier.forRecipePower(recipe.energyPerTick()).ordinal();
            return PerfectOverclock.power(recipe.energyPerTick(), minimum, Math.max(minimum, selected));
        }
        return EbfRuntime.power(recipe, selected);
    }

    public static int status(ApiMachineControllerBlockEntity controller) {
        if (MachineWorkControl.paused(controller)) return 7;
        if (!controller.isFormed()) return 2;
        MultiblockRecipe recipe = current(controller);
        if (controller.thermal != null && controller.thermal.tripped) return 9;
        if (controller.completedThisTick != null) return 1;
        if (!controller.recipePressure.available(recipe, controller.batchParallel())) return 8;
        if (recipe == null) return 0;
        int selected = selected(controller);
        if (PowerTier.forRecipePower(recipe.energyPerTick()).ordinal() > selected) return 4;
        if (!EbfRuntime.consumePower(energyHatches(controller), power(recipe, selected) * controller.batchParallel(), false)) return 5;
        return controller.isRecipeProcessing() ? 1 : 6;
    }

    public static int[] view(ApiMachineControllerBlockEntity controller) {
        boolean completed = controller.completedThisTick != null;
        MultiblockRecipe recipe = completed ? controller.completedThisTick : current(controller);
        int workingLanes = controller.thermal == null ? 0 : controller.thermal.workingLanes;
        int lanes = completed ? workingLanes : controller.batchParallel();
        int selected = selected(controller);
        int maximum = maximum(controller);
        int speed = recipe == null ? 1 : speed(recipe, selected);
        long power = recipe == null ? 0 : power(recipe, selected) * lanes;
        int progress = completed ? recipe.durationTicks() : controller.processProgress();
        int duration = recipe == null ? 0 : recipe.durationTicks();
        int grade = controller.isFormed() ? COIL_GRADES.getOrDefault(controller, 0) : 0;
        if (grade > 0 && duration > 0) {
            int effective = effectiveDuration(recipe, grade, speed);
            progress = elapsedTicks(progress, duration, effective);
            duration = effective;
            speed = 1;
        }
        int item = 0, fluid = 0;
        if (recipe != null && (COOLER_ID.equals(recipe.multiblockId()) || supportsParallel(recipe.multiblockId()))) {
            if (!recipe.itemOutputs().isEmpty())
                item = BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(recipe.itemOutputs().getFirst().itemId()));
            if (!recipe.fluidOutputs().isEmpty())
                fluid = BuiltInRegistries.FLUID.getId(BuiltInRegistries.FLUID.get(recipe.fluidOutputs().getFirst().fluidId()));
        }
        // Menu data travels in 16-bit words. Keep full registry IDs for large modpacks.
        int[] common = new int[]{controller.isFormed() ? 1 : 0, progress,
                duration, selected, maximum, status(controller), speed,
                (int) power, (int) (power >>> 16), grade,
                item & 0xFFFF, item >>> 16, fluid & 0xFFFF, fluid >>> 16};
        if (!supportsParallel(controller.targetDefinitionId())) return common;
        var data = java.util.Arrays.copyOf(common, 25);
        if (ModMetalForming.ID.equals(controller.targetDefinitionId())) data[14] = MetalForming.displayedMode(controller, recipe);
        data[15] = recipe == null ? 0 : lanes;
        data[16] = parallelLimit(controller);
        data[17] = (int) Math.floor(controller.thermal.body.temperature() * 10);
        int pressure = controller.recipePressure.displayed(recipe);
        data[18] = pressure & 0xFFFF;
        data[19] = pressure >>> 16;
        data[20] = (int) Math.round(controller.thermal.speed() * 100);
        data[21] = workingLanes;
        data[22] = recipe == null ? 0 : recipe.parallelCosts().flags();
        int rate = workingLanes == 0 ? 0 : (int)controller.recipePressure.rate(recipe, workingLanes);
        data[23] = rate & 65535;
        data[24] = rate >>> 16;
        return data;
    }

    private static String tierVariable(ApiMachineControllerBlockEntity controller) {
        if (ModLargeElectrolyzer.ID.equals(controller.targetDefinitionId())) return "large_electrolyzer_tier";
        if (ModMetalForming.ID.equals(controller.targetDefinitionId())) return "forming_tier";
        if (ModLargeChemicalReactor.ID.equals(controller.targetDefinitionId())) return "large_chemical_reactor_tier";
        return COOLER_ID.equals(controller.targetDefinitionId()) ? COOLER_TIER : LASER_TIER;
    }

    private RecipeMultiblockOverclockRuntime() {}
}
