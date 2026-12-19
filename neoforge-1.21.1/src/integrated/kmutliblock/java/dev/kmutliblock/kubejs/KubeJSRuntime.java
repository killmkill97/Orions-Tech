package dev.kmutliblock.kubejs;

import dev.latvian.mods.kubejs.script.KubeJSContext;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.ContextFactory;
import dev.latvian.mods.rhino.Function;
import dev.latvian.mods.rhino.BaseFunction;
import dev.latvian.mods.rhino.NativeObject;
import dev.latvian.mods.rhino.Scriptable;
import dev.latvian.mods.rhino.ScriptableObject;
import dev.kmutliblock.Kmutliblock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.kmutliblock.recipe.MultiblockRecipeCallbackAdapter;
import dev.kmutliblock.recipe.MultiblockRecipeCallbacks;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Optional KubeJS adapter state. No KubeJS classes are referenced by the common processing layer. */
public final class KubeJSRuntime {
    private static ContextFactory contextFactory;
    private static Scriptable bindingScope;
    private static final Map<String, RegisteredFunction> FUNCTIONS = new LinkedHashMap<>();
    private static final Map<String, Function> CONDITIONS = new LinkedHashMap<>();
    private static final AtomicInteger RECIPE_SEQUENCE = new AtomicInteger();

    private KubeJSRuntime() { }

    public static synchronized void install(KubeJSContext context) {
        contextFactory = context.kjsFactory;
        bindingScope = context.topLevelScope;
        MultiblockRecipeCallbacks.install(new MultiblockRecipeCallbackAdapter() {
            @Override
            public boolean testCondition(MultiblockRecipe recipe, ApiMachineControllerBlockEntity controller,
                    ServerLevel level, BlockPos pos) {
                return KubeJSRuntime.testCondition(recipe, controller, level, pos);
            }

            @Override
            public void invokeHook(String functionId, ApiMachineControllerBlockEntity controller,
                    ServerLevel level, BlockPos pos, MultiblockRecipe recipe) {
                KubeJSRuntime.invokeHook(functionId, controller, level, pos, recipe);
            }
        });
    }

    public static synchronized void resetScriptState() {
        FUNCTIONS.clear();
        CONDITIONS.clear();
        MultiblockDefinitions.clearScriptDefinitions();
        MultiblockRecipeRegistry.clearScriptRecipes();
        RECIPE_SEQUENCE.set(0);
    }

    public static synchronized void beginRecipeReload() {
        CONDITIONS.clear();
        MultiblockRecipeRegistry.clearScriptRecipes();
        RECIPE_SEQUENCE.set(0);
    }

    public static synchronized int nextRecipeSequence() { return RECIPE_SEQUENCE.incrementAndGet(); }

    public static synchronized void registerFunction(String id, Function function) {
        FUNCTIONS.put(id, new RegisteredFunction(List.of(function), false));
    }

    public static void registerFunctionDsl(Function callback) {
        Scriptable scope = callback.getParentScope();
        if (scope == null) throw new IllegalStateException("KubeJS script scope is not available");
        List<KubeJSFunctionDefinitionBuilder> definitions = new ArrayList<>();
        NativeObject api = object(scope);
        putFunction(api, scope, "new", (context, callScope, args) -> {
            String id = resourceId(stringArg(args, 0, "function id")).toString();
            KubeJSFunctionDefinitionBuilder definition = new KubeJSFunctionDefinitionBuilder(id);
            definitions.add(definition);
            NativeObject builder = object(scope);
            putFunction(builder, scope, "action", (innerContext, innerScope, innerArgs) -> {
                Object action = arg(innerArgs, 0);
                if (!(action instanceof Function function)) {
                    throw new IllegalArgumentException("Function action must be a callback");
                }
                definition.action(function);
                return builder;
            });
            putFunction(builder, scope, "id", (innerContext, innerScope, innerArgs) -> definition.id());
            return builder;
        });
        try {
            invoke(callback, api);
        } catch (RuntimeException exception) {
            Kmutliblock.LOGGER.error("Could not register Kmutliblock function DSL callback", exception);
            throw exception;
        }
        for (KubeJSFunctionDefinitionBuilder definition : definitions) {
            registerFunction(definition.id(), definition.actions());
        }
    }

    public static synchronized void registerFunction(String id, List<Function> actions) {
        if (actions == null || actions.isEmpty()) throw new IllegalArgumentException("Function must contain at least one action");
        FUNCTIONS.put(id, new RegisteredFunction(List.copyOf(actions), true));
    }

    public static synchronized void registerCondition(String id, Function function) {
        CONDITIONS.put(id, function);
    }

    public static boolean testCondition(MultiblockRecipe recipe, ApiMachineControllerBlockEntity controller,
            ServerLevel level, BlockPos pos) {
        Function condition;
        synchronized (KubeJSRuntime.class) { condition = CONDITIONS.get(recipe.id().toString()); }
        try {
            if (condition == null) return true;
            ConditionContext conditionContext = new ConditionContext(controller, level, pos);
            Object result = invoke(condition, conditionContext);
            return enterContext().toBoolean(result);
        } catch (RuntimeException exception) {
            Kmutliblock.LOGGER.error("KubeJS condition failed for Kmutliblock recipe {}", recipe.id(), exception);
            return false;
        }
    }

    public static void invokeHook(String id, ApiMachineControllerBlockEntity controller,
            ServerLevel level, BlockPos pos, MultiblockRecipe recipe) {
        if (id == null || id.isBlank()) return;
        RegisteredFunction registered;
        synchronized (KubeJSRuntime.class) { registered = FUNCTIONS.get(id); }
        if (registered == null) {
            Kmutliblock.LOGGER.warn("No KubeJS Kmutliblock function is registered as {}", id);
            return;
        }
        try {
            if (!registered.dsl()) {
                invoke(registered.actions().getFirst(), new HookContext(controller, level, pos));
            } else {
                for (Function action : registered.actions()) {
                    invoke(action, createFunctionActionApi(action.getParentScope(), controller, level, pos, recipe));
                }
            }
        } catch (RuntimeException exception) {
            Kmutliblock.LOGGER.error("KubeJS Kmutliblock function {} failed", id, exception);
        }
    }

    private record RegisteredFunction(List<Function> actions, boolean dsl) { }

    public static Object invoke(Function function, Object argument) {
        Context context = enterContext();
        Scriptable scope = function.getParentScope();
        if (scope == null) {
            synchronized (KubeJSRuntime.class) { scope = bindingScope; }
        }
        if (scope == null) throw new IllegalStateException("KubeJS script scope is not available");
        Object wrapped = context.javaToJS(argument, scope);
        return function.call(context, scope, scope, new Object[]{wrapped});
    }

    public static JsonStructureData jsonData(Object value) {
        Context context = enterContext();
        return new JsonStructureData(toJson(context, value));
    }

    private static Context enterContext() {
        ContextFactory factory;
        synchronized (KubeJSRuntime.class) { factory = contextFactory; }
        if (factory == null) throw new IllegalStateException("KubeJS server context is not ready");
        return factory.enter();
    }

    private static Scriptable createFunctionActionApi(Scriptable scope, ApiMachineControllerBlockEntity controller,
            ServerLevel level, BlockPos controllerPos, MultiblockRecipe recipe) {
        if (scope == null) {
            synchronized (KubeJSRuntime.class) { scope = bindingScope; }
        }
        if (scope == null) throw new IllegalStateException("KubeJS script scope is not available");
        NativeObject root = object(scope);
        NativeObject recipeActions = object(scope);
        NativeObject worldActions = object(scope);
        NativeObject get = object(scope);
        NativeObject recipeGet = object(scope);
        NativeObject worldGet = object(scope);
        NativeObject machineGet = object(scope);

        putFunction(recipeActions, scope, "progress", (context, callScope, args) -> {
            controller.setFunctionRecipeProgress(numberArg(args, 0, "progress")); return root;
        });
        putFunction(recipeActions, scope, "speed", (context, callScope, args) -> {
            double base = 1.0D;
            double current = controller.functionRecipeSpeed();
            controller.setFunctionRecipeSpeed(applyRnc(args, base, current)); return root;
        });
        putFunction(recipeActions, scope, "energy_tick", (context, callScope, args) -> {
            double base = recipe.energyPerTick();
            double current = controller.functionRecipeEnergyPerTick();
            controller.setFunctionRecipeEnergyPerTick(applyRnc(args, base, current)); return root;
        });
        putFunction(recipeActions, scope, "result_item", (context, callScope, args) -> {
            String operator = stringArg(args, 0, "result item operator");
            double value = numberArg(args, 1, "result item value");
            int index = integer(numberArg(args, 2, "result item index"), "result item index");
            boolean useCurrent = args.length > 3 && "current".equals(string(args[3]));
            if (index < 0 || index >= recipe.itemOutputs().size()) {
                throw new IllegalArgumentException("Recipe item output index out of range: " + index);
            }
            double base = recipe.itemOutputs().get(index).count();
            double current = controller.functionRecipeOutputCount(recipe, index);
            double result = applyRnc(operator, value, useCurrent ? current : base);
            controller.setFunctionRecipeOutputCount(recipe, index, result); return root;
        });

        putFunction(worldActions, scope, "break", (context, callScope, args) -> {
            requireArgs(args, 5, "world.break(x,y,z,particles,lootTable[,tool][,enchantment])");
            Vec3 target = coordinate(controller, controllerPos, args, 0, 3);
            boolean particles = boolArg(args, 3, "particles");
            boolean loot = boolArg(args, 4, "lootTable");
            ItemStack tool = args.length > 5 ? toolStack(level, string(args[5]), args.length > 6 ? string(args[6]) : "") : ItemStack.EMPTY;
            BlockPos pos = BlockPos.containing(target);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()) {
                if (particles) level.levelEvent(2001, pos, Block.getId(state));
                if (loot) Block.dropResources(state, level, pos, level.getBlockEntity(pos), null, tool);
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            return root;
        });
        putFunction(worldActions, scope, "set", (context, callScope, args) -> {
            requireArgs(args, 4, "world.set(x,y,z,blockId[,replace=true])");
            Vec3 target = coordinate(controller, controllerPos, args, 0, 3);
            ResourceLocation blockId = resourceId(stringArg(args, 3, "block id"));
            Block block = BuiltInRegistries.BLOCK.getOptional(blockId)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown block: " + blockId));
            boolean replace = args.length < 5 || boolArg(args, 4, "replace");
            BlockPos pos = BlockPos.containing(target);
            if (replace || level.getBlockState(pos).isAir()) {
                level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
            }
            return root;
        });
        putFunction(worldActions, scope, "fill", (context, callScope, args) -> {
            requireArgs(args, 7, "world.fill(x1,y1,z1,x2,y2,z2,blockId[,replace=true])");
            ResourceLocation blockId = resourceId(stringArg(args, 6, "block id"));
            Block block = BuiltInRegistries.BLOCK.getOptional(blockId)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown block: " + blockId));
            boolean replace = args.length < 8 || boolArg(args, 7, "replace");
            forBox(controller, controllerPos, args, 0, 3, pos -> {
                if (replace || level.getBlockState(pos).isAir()) level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
            });
            return root;
        });
        putFunction(worldActions, scope, "particle", (context, callScope, args) -> {
            requireArgs(args, 12, "world.particle(x,y,z,dx,dy,dz,speed,count,id,vx,vy,vz)");
            Vec3 target = coordinate(controller, controllerPos, args, 0, 3);
            double dx = Math.abs(numberArg(args, 3, "particle dx"));
            double dy = Math.abs(numberArg(args, 4, "particle dy"));
            double dz = Math.abs(numberArg(args, 5, "particle dz"));
            double speed = numberArg(args, 6, "particle speed");
            int count = integer(numberArg(args, 7, "particle count"), "particle count");
            ResourceLocation particleId = resourceId(stringArg(args, 8, "particle id"));
            ParticleOptions particle = BuiltInRegistries.PARTICLE_TYPE.getOptional(particleId)
                    .filter(SimpleParticleType.class::isInstance).map(SimpleParticleType.class::cast)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown or non-simple particle: " + particleId));
            Vec3 velocity = vector(controller, controllerPos, args, 9, 3);
            if (count < 0 || count > 4096 || !Double.isFinite(speed)
                    || !Double.isFinite(velocity.x * speed) || !Double.isFinite(velocity.y * speed)
                    || !Double.isFinite(velocity.z * speed)) {
                throw new IllegalArgumentException("Particle count/speed/velocity is out of range");
            }
            for (int i = 0; i < count; i++) {
                double x = target.x + (level.getRandom().nextDouble() * 2.0D - 1.0D) * dx;
                double y = target.y + (level.getRandom().nextDouble() * 2.0D - 1.0D) * dy;
                double z = target.z + (level.getRandom().nextDouble() * 2.0D - 1.0D) * dz;
                level.sendParticles(particle, x, y, z, 0, velocity.x * speed, velocity.y * speed, velocity.z * speed, 1.0D);
            }
            return root;
        });
        putFunction(worldActions, scope, "sound", (context, callScope, args) -> {
            requireArgs(args, 6, "world.sound(x,y,z,sound,volume,pitch)");
            Vec3 target = coordinate(controller, controllerPos, args, 0, 3);
            ResourceLocation soundId = resourceId(stringArg(args, 3, "sound id"));
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(soundId)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown sound: " + soundId));
            float volume = (float) numberArg(args, 4, "sound volume");
            float pitch = (float) numberArg(args, 5, "sound pitch");
            level.playSound(null, target.x, target.y, target.z, sound, SoundSource.BLOCKS, volume, pitch);
            return root;
        });
        putFunction(worldActions, scope, "explode", (context, callScope, args) -> {
            requireArgs(args, 5, "world.explode(x,y,z,power,interaction)");
            Vec3 target = coordinate(controller, controllerPos, args, 0, 3);
            float power = (float) numberArg(args, 3, "explosion power");
            if (!Float.isFinite(power) || power < 0) throw new IllegalArgumentException("Explosion power must be finite and non-negative");
            Level.ExplosionInteraction interaction = switch (stringArg(args, 4, "explosion interaction")) {
                case "entity" -> Level.ExplosionInteraction.MOB;
                case "block" -> Level.ExplosionInteraction.BLOCK;
                case "tnt" -> Level.ExplosionInteraction.TNT;
                case "none" -> Level.ExplosionInteraction.NONE;
                default -> throw new IllegalArgumentException("Explosion interaction must be entity, block, tnt or none");
            };
            level.explode(null, target.x, target.y, target.z, power, interaction);
            return root;
        });
        putFunction(worldActions, scope, "destroy", (context, callScope, args) -> {
            requireArgs(args, 8, "world.destroy(x1,y1,z1,x2,y2,z2,particles,lootTable[,tool][,enchantment])");
            boolean particles = boolArg(args, 6, "particles");
            boolean loot = boolArg(args, 7, "lootTable");
            ItemStack tool = args.length > 8 ? toolStack(level, string(args[8]), args.length > 9 ? string(args[9]) : "") : ItemStack.EMPTY;
            int[] removedBlocks = {0};
            forBox(controller, controllerPos, args, 0, 3, pos -> {
                BlockState state = level.getBlockState(pos);
                if (!state.isAir()) {
                    if (particles) level.levelEvent(2001, pos, Block.getId(state));
                    if (loot) Block.dropResources(state, level, pos, level.getBlockEntity(pos), null, tool);
                    level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    removedBlocks[0]++;
                }
            });
            return removedBlocks[0];
        });

        putFunction(get, scope, "var", (context, callScope, args) -> {
            String id = stringArg(args, 0, "variable id");
            Object value = controller.getVariable(id);
            if (value == null) throw new IllegalArgumentException("Unknown Kmutliblock variable: " + id);
            return value;
        });
        putFunction(worldGet, scope, "block", (context, callScope, args) -> {
            requireArgs(args, 5, "get.world.block(x,y,z,namespace,translationKey)");
            BlockPos pos = BlockPos.containing(coordinate(controller, controllerPos, args, 0, 3));
            BlockState state = level.getBlockState(pos);
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            boolean namespace = boolArg(args, 3, "namespace");
            boolean translation = boolArg(args, 4, "translationKey");
            if (translation) return state.getBlock().getDescriptionId();
            return namespace ? id.toString() : id.getPath();
        });
        putFunction(recipeGet, scope, "input_item", (context, callScope, args) -> itemRecipeValue(recipe, args, false));
        putFunction(recipeGet, scope, "input_item_count", (context, callScope, args) -> itemRecipeCount(recipe, args, false));
        putFunction(recipeGet, scope, "out_item", (context, callScope, args) -> itemRecipeValue(recipe, args, true));
        putFunction(recipeGet, scope, "out_item_count", (context, callScope, args) -> itemRecipeCount(recipe, args, true));
        putFunction(recipeGet, scope, "input_energy", (context, callScope, args) -> {
            boolean perTick = args.length == 0 || boolArg(args, 0, "tick");
            return perTick ? recipe.energyPerTick() : saturatedMultiply(recipe.energyPerTick(), recipe.durationTicks());
        });
        putFunction(recipeGet, scope, "output_energy", (context, callScope, args) -> 0L);
        put(machineGet, "max_energy", controller.totalEnergyCapacity());
        put(machineGet, "current_energy", controller.totalStoredEnergy());
        put(machineGet, "structure", controller.formedStructureId());
        put(get, "world", worldGet);
        put(get, "machine", machineGet);
        put(get, "recipe", recipeGet);
        put(root, "recipe", recipeActions);
        put(root, "world", worldActions);
        put(root, "get", get);
        return root;
    }

    private static Object itemRecipeValue(MultiblockRecipe recipe, Object[] args, boolean output) {
        int index = integer(numberArg(args, 0, "item index"), "item index");
        List<MultiblockRecipe.ItemInput> inputs = recipe.itemInputs();
        List<MultiblockRecipe.ItemOutput> outputs = recipe.itemOutputs();
        if (index < 0 || (output ? index >= outputs.size() : index >= inputs.size())) {
            throw new IllegalArgumentException("Recipe item index out of range: " + index);
        }
        ResourceLocation id = output ? outputs.get(index).itemId() : inputs.get(index).itemId();
        boolean registry = args.length > 1 && boolArg(args, 1, "registry");
        boolean translation = args.length > 2 && boolArg(args, 2, "translationKey");
        if (translation) return BuiltInRegistries.ITEM.getOptional(id)
                .map(net.minecraft.world.item.Item::getDescriptionId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown recipe item: " + id));
        return registry ? id.toString() : id.getPath();
    }

    private static int itemRecipeCount(MultiblockRecipe recipe, Object[] args, boolean output) {
        int index = integer(numberArg(args, 0, "item index"), "item index");
        if (output) {
            if (index < 0 || index >= recipe.itemOutputs().size()) throw new IllegalArgumentException("Recipe output index out of range: " + index);
            return recipe.itemOutputs().get(index).count();
        }
        if (index < 0 || index >= recipe.itemInputs().size()) throw new IllegalArgumentException("Recipe input index out of range: " + index);
        return recipe.itemInputs().get(index).count();
    }

    private static double applyRnc(Object[] args, double base, double current) {
        if (args.length < 2) throw new IllegalArgumentException("RNC requires operator and numeric value");
        boolean useCurrent = args.length > 2 && "current".equals(string(args[2]));
        return applyRnc(string(args[0]), numberArg(args, 1, "RNC value"), useCurrent ? current : base);
    }

    private static double applyRnc(String operator, double value, double source) {
        if (!Double.isFinite(value) || !Double.isFinite(source)) throw new IllegalArgumentException("RNC values must be finite numbers");
        double result = switch (operator) {
            case "+", "add" -> source + value;
            case "-", "sub" -> source - value;
            case "*", "mul", "x" -> source * value;
            case "/", "div" -> value == 0.0D ? Double.NaN : source / value;
            case "^", "exp" -> Math.pow(source, value);
            default -> throw new IllegalArgumentException("Unknown RNC operator: " + operator);
        };
        if (!Double.isFinite(result) || result < 0.0D) throw new IllegalArgumentException("RNC result must be finite and non-negative");
        return result;
    }

    private static long saturatedMultiply(long value, int multiplier) {
        if (value > 0 && multiplier > 0 && value > Long.MAX_VALUE / multiplier) return Long.MAX_VALUE;
        return value * multiplier;
    }

    private interface PositionAction { void accept(BlockPos pos); }
    private static int forBox(ApiMachineControllerBlockEntity controller, BlockPos origin, Object[] args,
            int startA, int tupleSize, PositionAction action) {
        Character mode = coordinateMode(args, startA, tupleSize * 2);
        if (mode == '^') {
            int[] first = integerCoordinates(args, startA, tupleSize);
            int[] last = integerCoordinates(args, startA + tupleSize, tupleSize);
            long volume = cuboidVolume(first[0], first[1], first[2], last[0], last[1], last[2]);
            if (volume > 32768L) throw new IllegalArgumentException("Cuboid actions are limited to 32768 blocks");
            int count = 0;
            for (long x = Math.min(first[0], last[0]); x <= Math.max(first[0], last[0]); x++)
                for (long y = Math.min(first[1], last[1]); y <= Math.max(first[1], last[1]); y++)
                    for (long z = Math.min(first[2], last[2]); z <= Math.max(first[2], last[2]); z++) {
                        Object[] local = {"^" + x, "^" + y, "^" + z};
                        action.accept(BlockPos.containing(coordinate(controller, origin, local, 0, 3)));
                        count++;
                    }
            return count;
        }
        Vec3 from = coordinate(controller, origin, args, startA, tupleSize);
        Vec3 to = coordinate(controller, origin, args, startA + tupleSize, tupleSize);
        BlockPos a = BlockPos.containing(from), b = BlockPos.containing(to);
        long volume = cuboidVolume(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
        if (volume > 32768L) throw new IllegalArgumentException("Cuboid actions are limited to 32768 blocks");
        int count = 0;
        for (long x = Math.min(a.getX(), b.getX()); x <= Math.max(a.getX(), b.getX()); x++)
            for (long y = Math.min(a.getY(), b.getY()); y <= Math.max(a.getY(), b.getY()); y++)
                for (long z = Math.min(a.getZ(), b.getZ()); z <= Math.max(a.getZ(), b.getZ()); z++) {
                    action.accept(new BlockPos((int) x, (int) y, (int) z)); count++;
                }
        return count;
    }

    private static long cuboidVolume(int x1, int y1, int z1, int x2, int y2, int z2) {
        long sx = Math.abs((long) x2 - x1) + 1L;
        long sy = Math.abs((long) y2 - y1) + 1L;
        long sz = Math.abs((long) z2 - z1) + 1L;
        if (sx > 32768L || sy > 32768L || sz > 32768L || sx * sy > 32768L) return 32769L;
        long area = sx * sy;
        return area > 32768L / sz ? 32769L : area * sz;
    }

    private static Character coordinateMode(Object[] args, int start, int count) {
        Character mode = null;
        for (int i = start; i < start + count; i++) {
            String value = stringArg(args, i, "coordinate");
            if (value.startsWith("^") || value.startsWith("~")) {
                char found = value.charAt(0);
                if (mode != null && mode != found) throw new IllegalArgumentException("Do not mix '~' and '^' coordinates in one position/cuboid");
                mode = found;
            }
        }
        return mode;
    }

    private static int[] integerCoordinates(Object[] args, int start, int count) {
        int[] result = new int[count];
        for (int i = 0; i < count; i++) {
            String value = stringArg(args, start + i, "coordinate");
            if (value.startsWith("^") || value.startsWith("~")) value = value.substring(1);
            double number = value.isEmpty() ? 0.0D : parseNumber(value, "coordinate");
            result[i] = integer(number, "cuboid coordinate");
        }
        return result;
    }

    private static Vec3 coordinate(ApiMachineControllerBlockEntity controller, BlockPos origin, Object[] args, int offset, int count) {
        String[] values = new String[count];
        for (int i = 0; i < count; i++) values[i] = stringArg(args, offset + i, "coordinate");
        Character mode = null;
        for (String value : values) if (value.startsWith("^") || value.startsWith("~")) {
            char found = value.charAt(0);
            if (mode != null && mode != found) throw new IllegalArgumentException("Do not mix '~' and '^' coordinates in one position");
            mode = found;
        }
        double[] parsed = new double[count];
        for (int i = 0; i < count; i++) {
            String value = values[i];
            if (value.startsWith("^") || value.startsWith("~")) value = value.substring(1);
            parsed[i] = value.isEmpty() ? 0.0D : parseNumber(value, "coordinate");
        }
        if (mode == null) return new Vec3(parsed[0], parsed[1], parsed[2]);
        if (mode == '~') return new Vec3(origin.getX() + parsed[0], origin.getY() + parsed[1], origin.getZ() + parsed[2]);
        Direction facing = controller.getBlockState().getValue(dev.kmutliblock.block.MachineControllerBlock.FACING);
        Direction left = facing.getCounterClockWise();
        Vec3 center = Vec3.atCenterOf(origin);
        return center.add(left.getStepX() * parsed[0] + facing.getStepX() * parsed[2], parsed[1],
                left.getStepZ() * parsed[0] + facing.getStepZ() * parsed[2]);
    }

    private static Vec3 vector(ApiMachineControllerBlockEntity controller, BlockPos origin, Object[] args, int offset, int count) {
        // Velocity vectors share the same world/local basis and may be supplied with '~' or '^'.
        String[] strings = new String[count];
        for (int i = 0; i < count; i++) strings[i] = stringArg(args, offset + i, "velocity");
        Vec3 converted = coordinate(controller, origin, strings, 0, count);
        boolean local = strings[0].startsWith("^") || strings[1].startsWith("^") || strings[2].startsWith("^");
        boolean relative = strings[0].startsWith("~") || strings[1].startsWith("~") || strings[2].startsWith("~");
        if (local) return converted.subtract(Vec3.atCenterOf(origin));
        if (relative) return converted.subtract(Vec3.atLowerCornerOf(origin));
        return converted;
    }

    private static Vec3 coordinate(ApiMachineControllerBlockEntity controller, BlockPos origin, String[] args, int offset, int count) {
        Object[] objects = new Object[args.length];
        System.arraycopy(args, 0, objects, 0, args.length);
        return coordinate(controller, origin, objects, offset, count);
    }

    private static ItemStack toolStack(ServerLevel level, String itemOrTag, String enchantment) {
        ItemStack stack;
        if (itemOrTag.startsWith("#")) {
            ResourceLocation id = resourceId(itemOrTag.substring(1));
            TagKey<net.minecraft.world.item.Item> tag = TagKey.create(Registries.ITEM, id);
            net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.getTag(tag)
                    .flatMap(named -> named.stream().findFirst())
                    .orElseThrow(() -> new IllegalArgumentException("Unknown or empty item tag: #" + id)).value();
            stack = new ItemStack(item);
        } else {
            ResourceLocation id = resourceId(itemOrTag);
            net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.getOptional(id)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown tool item: " + id));
            stack = new ItemStack(item);
        }
        if (enchantment != null && !enchantment.isBlank()) {
            String[] parts = enchantment.split("/", 2);
            ResourceLocation id = resourceId(parts[0]);
            int levelNumber = parts.length == 1 ? 1 : Integer.parseInt(parts[1]);
            var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            var holder = enchantments.get(ResourceKey.create(Registries.ENCHANTMENT, id))
                    .orElseThrow(() -> new IllegalArgumentException("Unknown enchantment: " + id));
            net.minecraft.world.item.enchantment.ItemEnchantments.Mutable mutable =
                    new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
            mutable.set(holder, levelNumber);
            stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENTS, mutable.toImmutable());
        }
        return stack;
    }

    private static NativeObject object(Scriptable scope) {
        Context context = enterContext();
        ContextFactory factory;
        synchronized (KubeJSRuntime.class) { factory = contextFactory; }
        NativeObject object = new NativeObject(factory);
        object.setParentScope(scope);
        object.setPrototype(ScriptableObject.getObjectPrototype(scope, context));
        return object;
    }

    @FunctionalInterface private interface JsCall { Object call(Context context, Scriptable scope, Object[] args); }
    private static void putFunction(ScriptableObject object, Scriptable scope, String name, JsCall action) {
        BaseFunction function = new BaseFunction() {
            @Override public Object call(Context context, Scriptable callScope, Scriptable thisObject, Object[] args) {
                return action.call(context, callScope, args == null ? new Object[0] : args);
            }
        };
        function.setParentScope(scope);
        function.setPrototype(ScriptableObject.getFunctionPrototype(scope, enterContext()));
        put(object, name, function);
    }

    private static void put(Scriptable object, String name, Object value) {
        object.put(enterContext(), name, object, value);
    }

    private static Object arg(Object[] args, int index) { return index >= args.length ? Context.getUndefinedValue() : args[index]; }
    private static String string(Object value) {
        if (value == null || value == Context.getUndefinedValue()) return "";
        if (value instanceof CharSequence text) return text.toString();
        if (value instanceof Number || value instanceof Boolean) return String.valueOf(value);
        return String.valueOf(value);
    }
    private static String stringArg(Object[] args, int index, String label) {
        Object value = arg(args, index);
        if (value == Context.getUndefinedValue() || value == null) throw new IllegalArgumentException("Missing " + label);
        return string(value).trim();
    }
    private static double numberArg(Object[] args, int index, String label) { return parseNumber(arg(args, index), label); }
    private static double parseNumber(Object value, String label) {
        double number;
        try { number = value instanceof Number n ? n.doubleValue() : Double.parseDouble(string(value)); }
        catch (RuntimeException exception) { throw new IllegalArgumentException(label + " must be a number", exception); }
        if (!Double.isFinite(number)) throw new IllegalArgumentException(label + " must be finite");
        return number;
    }
    private static int integer(double value, String label) {
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE || value != Math.rint(value)) {
            throw new IllegalArgumentException(label + " must be an integer");
        }
        return (int) value;
    }
    private static boolean boolArg(Object[] args, int index, String label) {
        Object value = arg(args, index);
        if (value instanceof Boolean bool) return bool;
        if ("true".equalsIgnoreCase(string(value))) return true;
        if ("false".equalsIgnoreCase(string(value))) return false;
        throw new IllegalArgumentException(label + " must be true or false");
    }
    private static void requireArgs(Object[] args, int minimum, String signature) {
        if (args.length < minimum) throw new IllegalArgumentException("Expected " + signature);
    }
    private static ResourceLocation resourceId(String value) {
        ResourceLocation id = value == null ? null : ResourceLocation.tryParse(value.trim());
        if (id == null) throw new IllegalArgumentException("Invalid resource id: " + value);
        return id;
    }

    private static com.google.gson.JsonElement toJson(Context context, Object value) {
        if (value == null || value == Context.getUndefinedValue()) return com.google.gson.JsonNull.INSTANCE;
        if (value instanceof com.google.gson.JsonElement json) return json;
        if (value instanceof Boolean bool) return new com.google.gson.JsonPrimitive(bool);
        if (value instanceof Number number) return new com.google.gson.JsonPrimitive(number);
        if (value instanceof CharSequence text) return new com.google.gson.JsonPrimitive(text.toString());
        if (value instanceof Scriptable scriptable) {
            if (scriptable instanceof dev.latvian.mods.rhino.NativeArray array) {
                com.google.gson.JsonArray json = new com.google.gson.JsonArray();
                for (int i = 0; i < array.getLength(); i++) {
                    json.add(toJson(context, ScriptableObject.getProperty(scriptable, i, context)));
                }
                return json;
            }
            com.google.gson.JsonObject json = new com.google.gson.JsonObject();
            for (Object key : ScriptableObject.getPropertyIds(context, scriptable)) {
                if (key instanceof String name) {
                    json.add(name, toJson(context, ScriptableObject.getProperty(scriptable, name, context)));
                } else if (key instanceof Number index) {
                    json.add(String.valueOf(index.intValue()),
                            toJson(context, ScriptableObject.getProperty(scriptable, index.intValue(), context)));
                }
            }
            return json;
        }
        if (value instanceof Map<?, ?> map) {
            com.google.gson.JsonObject json = new com.google.gson.JsonObject();
            map.forEach((key, item) -> json.add(String.valueOf(key), toJson(context, item)));
            return json;
        }
        if (value instanceof Iterable<?> iterable) {
            com.google.gson.JsonArray json = new com.google.gson.JsonArray();
            iterable.forEach(item -> json.add(toJson(context, item)));
            return json;
        }
        return new com.google.gson.JsonPrimitive(String.valueOf(value));
    }

    public record JsonStructureData(com.google.gson.JsonElement value) { }

    public static final class ConditionContext {
        private final ApiMachineControllerBlockEntity controller;
        private final ServerLevel level;
        private final BlockPos pos;
        private ConditionContext(ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos) {
            this.controller = controller;
            this.level = level;
            this.pos = pos;
        }
        public ReadOnlyVariableAccess getVar() {
            return new ReadOnlyVariableAccess(this.controller);
        }
        public ServerLevel getLevel() { return this.level; }
        public BlockPos getPos() { return this.pos.immutable(); }
        public String getMachineId() { return String.valueOf(this.controller.formedDefinitionId()); }
        public String getStructure() { return this.controller.formedStructureId(); }
    }

    public static final class HookContext {
        private final ApiMachineControllerBlockEntity controller;
        private final ServerLevel level;
        private final BlockPos pos;
        private HookContext(ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos) {
            this.controller = controller;
            this.level = level;
            this.pos = pos;
        }
        public RecipeVariableAccess getVar() { return new RecipeVariableAccess(this.controller); }
        public ServerLevel getLevel() { return this.level; }
        public BlockPos getPos() { return this.pos.immutable(); }
        public String getMachineId() { return this.controller.formedDefinitionId(); }
    }

    public static final class ReadOnlyVariableAccess {
        private final ApiMachineControllerBlockEntity controller;
        private ReadOnlyVariableAccess(ApiMachineControllerBlockEntity controller) { this.controller = controller; }
        public Object get(String id) { return this.controller.getVariable(id); }
    }

    public static final class RecipeVariableAccess {
        private final ApiMachineControllerBlockEntity controller;
        private RecipeVariableAccess(ApiMachineControllerBlockEntity controller) {
            this.controller = controller;
        }
        public Object get(String id) { return this.controller.getVariable(id); }
        public boolean set(String id, Object value) { return this.controller.setVariable(id, value); }
    }
}
