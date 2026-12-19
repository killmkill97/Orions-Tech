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

/** Shared power and overclock rules for the laser engraver and vacuum cooler. */
public final class RecipeMultiblockOverclockRuntime {
    private static final ResourceLocation LASER_ID = ResourceLocation.parse("orionstech:precision_laser_engraver");
    private static final ResourceLocation COOLER_ID = ResourceLocation.parse("orionstech:vacuum_cooler");
    private static final String LASER_TIER = "precision_laser_engraver_tier";
    private static final String COOLER_TIER = "vacuum_cooler_tier";
    private static final ResourceLocation START_HOOK = ResourceLocation.parse("orionstech:recipe_multiblock/start");
    private static final ResourceLocation TICK_HOOK = ResourceLocation.parse("orionstech:recipe_multiblock/tick");
    private static final Map<ApiMachineControllerBlockEntity, List<BlockPos>> ENERGY_POSITIONS = new WeakHashMap<>();
    private static final Map<ApiMachineControllerBlockEntity, Integer> COIL_GRADES = new WeakHashMap<>();
    private static boolean hooksRegistered;

    public static void register(ResourceLocation id) {
        MultiblockRuntimeBehaviors.register(id, new MultiblockRuntimeBehavior() {
            @Override
            public Component validateFormation(ServerLevel level, ApiMachineControllerBlockEntity controller,
                                                Direction facing, StructureDefinition structure) {
                var energy = new ArrayList<BlockPos>();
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
                            if (level.getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity hatch
                                    && hatch.role() == PartRole.ENERGY_INPUT) energy.add(pos.immutable());
                        }
                    }
                }
                ENERGY_POSITIONS.put(controller, List.copyOf(energy));
                MultiblockCamouflage.track(controller, structure);
                return null;
            }

            @Override
            public ProcessingResult beforeRecipeProgress(ServerLevel level, ApiMachineControllerBlockEntity controller,
                                                          MultiblockRecipe recipe) {
                int selected = selected(controller);
                int required = PowerTier.forRecipePower(recipe.energyPerTick()).ordinal();
                boolean advance = !MachineWorkControl.paused(controller)
                        && selected >= required
                        && EbfRuntime.consumePower(energyHatches(controller), power(recipe, selected), true);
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
                        ChemicalReactorRecipes.start(controller, recipe);
                    });
            MultiblockRecipeCallbacks.registerHook(TICK_HOOK,
                    (controller, level, pos, recipe) -> {
                        if (controller.functionRecipeSpeed() == 0
                                && controller.getBlockState().getValue(MachineControllerBlock.ACTIVE)) {
                            level.setBlock(pos, controller.getBlockState().setValue(MachineControllerBlock.ACTIVE, false), 3);
                        }
                    });
            hooksRegistered = true;
        }
    }

    public static boolean owns(ApiMachineControllerBlockEntity controller) {
        ResourceLocation id = controller.targetDefinitionId();
        return LASER_ID.equals(id) || COOLER_ID.equals(id) || ModLargeChemicalReactor.ID.equals(id);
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
        return coilDuration(recipe.durationTicks(), grade, ChemicalReactorRecipes.isInherited(recipe) ? 2 * speed : speed);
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
        if (recipe == null) return 0;
        int selected = selected(controller);
        if (PowerTier.forRecipePower(recipe.energyPerTick()).ordinal() > selected) return 4;
        if (!EbfRuntime.consumePower(energyHatches(controller), power(recipe, selected), false)) return 5;
        return controller.isRecipeProcessing() ? 1 : 6;
    }

    public static int[] view(ApiMachineControllerBlockEntity controller) {
        MultiblockRecipe recipe = current(controller);
        int selected = selected(controller);
        int maximum = maximum(controller);
        int speed = recipe == null ? 1 : speed(recipe, selected);
        long power = recipe == null ? 0 : power(recipe, selected);
        int progress = controller.processProgress();
        int duration = recipe == null ? 0 : recipe.durationTicks();
        int grade = controller.isFormed() ? COIL_GRADES.getOrDefault(controller, 0) : 0;
        if (grade > 0 && duration > 0) {
            int effective = effectiveDuration(recipe, grade, speed);
            progress = elapsedTicks(progress, duration, effective);
            duration = effective;
            speed = 1;
        }
        return new int[]{controller.isFormed() ? 1 : 0, progress,
                duration, selected, maximum, status(controller), speed,
                (int) power, (int) (power >>> 16), grade};
    }

    private static String tierVariable(ApiMachineControllerBlockEntity controller) {
        if (ModLargeChemicalReactor.ID.equals(controller.targetDefinitionId())) return "large_chemical_reactor_tier";
        return COOLER_ID.equals(controller.targetDefinitionId()) ? COOLER_TIER : LASER_TIER;
    }

    private RecipeMultiblockOverclockRuntime() {}
}
