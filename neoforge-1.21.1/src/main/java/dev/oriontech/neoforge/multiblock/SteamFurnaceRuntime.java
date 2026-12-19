package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.multiblock.MultiblockRuntimeBehavior;
import dev.kmutliblock.multiblock.MultiblockRuntimeBehaviors;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeCallbacks;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.registry.ModGenerators;
import dev.oriontech.neoforge.menu.SteamFurnaceInventory;
import dev.oriontech.neoforge.registry.ModFluids;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** Kmutliblock 진행 훅: 재료·증기 소비와 강철 출력 처리를 맡는다. */
public final class SteamFurnaceRuntime {
    public static final ResourceLocation MACHINE_ID = ResourceLocation.fromNamespaceAndPath(
            OrionTech.MOD_ID, "steam_furnace");
    private static final int DRIVER_DURATION_TICKS = 1200;

    public enum MachineStatus { RUNNING, IDLE, STOPPED }

    public enum StopReason { NONE, STRUCTURE_INCOMPLETE, STEAM, OUTPUT_FULL, STEAM_AND_OUTPUT, MANUAL }

    public record DisplayState(MachineStatus status, StopReason reason) {
    }

    private SteamFurnaceRuntime() {
    }
    public static int displayProgress(ApiMachineControllerBlockEntity controller){
        if(!controller.isRecipeProcessing())return 0;int base=Math.max(1,controller.processTime());
        return (int)Math.round(controller.processProgress()*(activeDuration(controller)/(double)base));
    }
    public static int displayDuration(ApiMachineControllerBlockEntity controller){return !controller.isRecipeProcessing()?0:activeDuration(controller);}

    /** GUI 표시용 상태를 현재 구조, 선소비 작업, 증기와 내부 출력 칸으로부터 계산한다. */
    public static DisplayState displayState(ApiMachineControllerBlockEntity controller) {
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(controller))return new DisplayState(MachineStatus.STOPPED,StopReason.MANUAL);
        if (!controller.isFormed()) {
            return new DisplayState(MachineStatus.STOPPED, StopReason.STRUCTURE_INCOMPLETE);
        }

        boolean batchCommitted = Boolean.TRUE.equals(controller.getVariable("batch_committed"));
        var selected=SteamFurnaceInventory.selectedRecipe(controller);
        boolean hasRecipeItems = selected!=null;
        boolean hasOutputRoom = dev.oriontech.neoforge.me.MeLegacyWork.active(controller)?dev.oriontech.neoforge.me.MeLegacyWork.room(controller):SteamFurnaceInventory.hasOutputRoom(controller,
                Boolean.TRUE.equals(controller.getVariable("batch_committed"))?activeOutput(controller):selected==null?ItemStack.EMPTY:selected.value().itemOutput().stack());
        if (!batchCommitted) {
            if (hasRecipeItems && !hasOutputRoom) {
                return new DisplayState(MachineStatus.STOPPED, StopReason.OUTPUT_FULL);
            }
            return new DisplayState(MachineStatus.IDLE, StopReason.NONE);
        }

        if (!(controller.getLevel() instanceof ServerLevel level)) {
            return new DisplayState(MachineStatus.STOPPED, StopReason.STEAM);
        }
        int steamPerTick=activeSteamPerTick(controller);
        boolean hasSteam = canDrainSteam(fluidInputs(level, controller.getBlockPos()), steamPerTick);
        if (!hasSteam && !hasOutputRoom) {
            return new DisplayState(MachineStatus.STOPPED, StopReason.STEAM_AND_OUTPUT);
        }
        if (!hasSteam) return new DisplayState(MachineStatus.STOPPED, StopReason.STEAM);
        if (!hasOutputRoom) return new DisplayState(MachineStatus.STOPPED, StopReason.OUTPUT_FULL);
        return new DisplayState(MachineStatus.RUNNING, StopReason.NONE);
    }

    public static void register() {
        // 실제 강철 재료·시간·증기 소비량은 RecipeManager의 JSON 레시피가 제공한다.
        // 이 단일 기본 레시피는 내부 GUI 입력을 처리하는 Kmutliblock 진행 훅의 구동부다.
        dev.kmutliblock.recipe.MultiblockRecipeRegistry.registerBuiltin(processingRecipe());
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(MACHINE_ID,
                () -> new ItemStack(ModItems.STEAM_FURNACE_CONTROLLER_ITEM.get()));
        MultiblockRuntimeBehaviors.register(MACHINE_ID, new MultiblockRuntimeBehavior() {
            @Override
            public net.minecraft.network.chat.Component validateFormation(ServerLevel level,
                    ApiMachineControllerBlockEntity controller, net.minecraft.core.Direction facing,
                    dev.kmutliblock.multiblock.StructureDefinition structure) {
                MultiblockCamouflage.track(controller, structure);
                return null;
            }

            @Override
            public ProcessingResult beforeRecipeProgress(ServerLevel level,
                    ApiMachineControllerBlockEntity controller, MultiblockRecipe recipe) {
                if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(controller)){controller.setFunctionRecipeSpeed(0);return ProcessingResult.CONTINUE;}
                if (!Boolean.TRUE.equals(controller.getVariable("batch_committed"))) return ProcessingResult.ABORT;
                List<net.neoforged.neoforge.fluids.capability.IFluidHandler> fluidInputs = fluidInputs(level, controller.getBlockPos());
                int steamPerTick=activeSteamPerTick(controller);
                if (!canDrainSteam(fluidInputs, steamPerTick)
                        || !(dev.oriontech.neoforge.me.MeLegacyWork.active(controller)?dev.oriontech.neoforge.me.MeLegacyWork.room(controller):SteamFurnaceInventory.hasOutputRoom(controller,activeOutput(controller)))) {
                    controller.setFunctionRecipeSpeed(0);
                    return ProcessingResult.CONTINUE;
                }

                controller.setFunctionRecipeSpeed(DRIVER_DURATION_TICKS/(double)activeDuration(controller));
                drainSteam(fluidInputs, steamPerTick);
                return ProcessingResult.CONTINUE;
            }
        });

        MultiblockRecipeCallbacks.registerHook(
                ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "steam_furnace_start"),
                SteamFurnaceRuntime::startRecipe);

        MultiblockRecipeCallbacks.registerHook(
                ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "steam_furnace_complete"),
                SteamFurnaceRuntime::finishRecipe);
        MultiblockRecipeCallbacks.registerHook(
                ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "steam_furnace_smoke"),
                SteamFurnaceRuntime::emitSmoke);
    }

    public static MultiblockRecipe processingRecipe() {
        // 단일 구조 JSON의 실제 기본 구조 ID는 "main"이다.
        return new MultiblockRecipe(
                ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "steam_furnace/steel_ingot"),
                MACHINE_ID, "smelting", List.of(), List.of(), List.of(), List.of(),
                1200, 0, "orionstech:steam_furnace_start", "orionstech:steam_furnace_smoke",
                "orionstech:steam_furnace_complete", "", "main");
    }

    private static void startRecipe(ApiMachineControllerBlockEntity controller, ServerLevel level,
                                    BlockPos pos, MultiblockRecipe recipe) {
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(controller))return;
        if(dev.oriontech.neoforge.me.MeLegacyWork.start(controller))return;
        controller.setVariable("batch_committed", false);
        moveInputBusItems(controller, itemBuses(level, pos));
        var selected=SteamFurnaceInventory.selectedRecipe(controller);
        if(selected==null||!SteamFurnaceInventory.hasOutputRoom(controller,selected.value().itemOutput().stack()))return;
        var data=selected.value();
        SteamFurnaceInventory.consumeRecipeItems(controller,data);
        controller.setVariable("batch_recipe",selected.id().toString());
        String path=selected.id().getPath();controller.setVariable("batch_kind",path.substring(path.lastIndexOf('/')+1));
        controller.setVariable("batch_duration_ticks",Integer.toString(data.durationTicks()));
        controller.setVariable("batch_steam_per_tick",Integer.toString(data.steamPerTick()));
        controller.setVariable("batch_output_item",data.itemOutput().item().toString());
        controller.setVariable("batch_output_count",Integer.toString(data.itemOutput().count()));
        controller.setVariable("batch_committed", true);
    }

    private static void emitSmoke(ApiMachineControllerBlockEntity controller, ServerLevel level,
                                  BlockPos pos, MultiblockRecipe recipe) {
        // 라이브러리는 속도 0도 진행 훅을 호출한다. 정지 시 연기/작동 외형을 끈다.
        if (controller.functionRecipeSpeed() == 0) {
            var state = controller.getBlockState();
            var active = dev.kmutliblock.block.MachineControllerBlock.ACTIVE;
            if (state.getValue(active)) level.setBlock(pos, state.setValue(active, false), 3);
            return;
        }
        FurnaceSmoke.emit(controller, level, MACHINE_ID);
    }

    private static void finishRecipe(ApiMachineControllerBlockEntity controller, ServerLevel level,
                                     BlockPos pos, MultiblockRecipe recipe) {
        if(dev.oriontech.neoforge.me.MeLegacyWork.finish(controller))return;
        ItemStack output=activeOutput(controller);
        controller.setVariable("batch_committed", false);
        for (net.minecraft.world.Container bus : itemBuses(level, pos)) {
            if (dev.oriontech.neoforge.me.MePorts.role(bus) == PartRole.ITEM_OUTPUT && !output.isEmpty()) {
                output = dev.oriontech.neoforge.me.MePorts.insert(bus,output);
            }
        }
        if (!output.isEmpty()) SteamFurnaceInventory.insertOutput(controller, output);
        controller.setVariable("batch_recipe","");controller.setVariable("batch_duration_ticks","");
        controller.setVariable("batch_steam_per_tick","");controller.setVariable("batch_output_item","");
        controller.setVariable("batch_output_count","");controller.setVariable("batch_kind","");
    }

    private static List<net.minecraft.world.Container> itemBuses(ServerLevel level, BlockPos controllerPos) {
        List<net.minecraft.world.Container> buses = new ArrayList<>();
        forNearby(level, controllerPos, pos -> {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof ItemBusBlockEntity bus) buses.add(bus);
        });
        var c=(ApiMachineControllerBlockEntity)level.getBlockEntity(controllerPos);return dev.oriontech.neoforge.me.MePorts.items(c,PartRole.ITEM_OUTPUT,dev.oriontech.neoforge.me.MePorts.items(c,PartRole.ITEM_INPUT,buses));
    }

    private static List<net.neoforged.neoforge.fluids.capability.IFluidHandler> fluidInputs(ServerLevel level,BlockPos controllerPos){var hatches=new ArrayList<FluidHatchBlockEntity>();forNearby(level,controllerPos,pos->{if(level.getBlockEntity(pos) instanceof FluidHatchBlockEntity h&&h.role()==PartRole.FLUID_INPUT)hatches.add(h);});var c=(ApiMachineControllerBlockEntity)level.getBlockEntity(controllerPos);return dev.oriontech.neoforge.me.MePorts.fluids(c,PartRole.FLUID_INPUT,hatches);}
    private static boolean canDrainSteam(List<net.neoforged.neoforge.fluids.capability.IFluidHandler> hatches,int amount){long available=0;for(var h:hatches){available+=h.drain(new FluidStack(ModFluids.STEAM.get(),amount),net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE).getAmount();if(available>=amount)return true;}return false;}
    private static void drainSteam(List<net.neoforged.neoforge.fluids.capability.IFluidHandler> hatches,int amount){int left=amount;for(var h:hatches){left-=h.drain(new FluidStack(ModFluids.STEAM.get(),left),net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).getAmount();if(left==0)break;}}

    private static void moveInputBusItems(ApiMachineControllerBlockEntity controller,
                                          List<net.minecraft.world.Container> buses) {
        for (net.minecraft.world.Container bus : buses) {
            if (dev.oriontech.neoforge.me.MePorts.role(bus) != PartRole.ITEM_INPUT) continue;
            for (int busSlot = 0; busSlot < bus.getContainerSize(); busSlot++) {
                ItemStack offered = bus.getItem(busSlot);
                if (offered.isEmpty()||!SteamFurnaceInventory.acceptsInput(controller.getLevel().getRecipeManager(),offered)) continue;
                int left = offered.getCount();
                for (int slot = 0; slot < 3 && left > 0; slot++) {
                    if(!dev.oriontech.neoforge.filter.SlotFilters.allows(controller,slot,offered))continue;
                    Object value = controller.getVariable(SteamFurnaceInventory.variableName(slot));
                    ItemStack stored = ItemStack.EMPTY;
                    if (value instanceof String encoded && !encoded.isBlank()) {
                        try {
                            stored = ItemStack.parseOptional(controller.getLevel().registryAccess(),
                                    net.minecraft.nbt.TagParser.parseTag(encoded));
                        } catch (Exception ignored) {
                            stored = ItemStack.EMPTY;
                        }
                    }
                    if (!stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, offered)) continue;
                    int capacity = stored.isEmpty() ? offered.getMaxStackSize()
                            : stored.getMaxStackSize() - stored.getCount();
                    int moved = Math.min(left, capacity);
                    if (moved <= 0) continue;
                    stored = stored.isEmpty() ? offered.copyWithCount(moved)
                            : stored.copyWithCount(stored.getCount() + moved);
                    controller.setVariable(SteamFurnaceInventory.variableName(slot),
                            stored.save(controller.getLevel().registryAccess()).toString());
                    left -= moved;
                }
                if (left != offered.getCount()) {
                    if (left <= 0) bus.setItem(busSlot, ItemStack.EMPTY);
                    else {
                        offered.shrink(offered.getCount() - left);
                        bus.setItem(busSlot, offered);
                    }
                }
            }
        }
    }

    private static void forNearby(ServerLevel level, BlockPos origin, java.util.function.Consumer<BlockPos> consumer) {
        if (!(level.getBlockEntity(origin) instanceof ApiMachineControllerBlockEntity controller)) return;
        var definition = dev.kmutliblock.multiblock.MultiblockDefinitions.get(MACHINE_ID).orElse(null);
        if (definition == null) return;
        var structure = definition.structure(controller.formedStructureId());
        if (structure == null) return;
        var facing = controller.getBlockState().getValue(dev.kmutliblock.block.MachineControllerBlock.FACING);
        // 인접한 다른 기계의 해치를 사용하지 않고 실제 구조의 교체 가능한 A 위치만 조회한다.
        for (int x = 0; x < structure.width(); x++) {
            for (int y = 0; y < structure.height(); y++) {
                for (int z = 0; z < structure.depth(); z++) {
                    if (structure.keyAt(x, y, z) != 'A') continue;
                    BlockPos pos = dev.kmutliblock.multiblock.MultiblockValidator.toWorldPos(
                            origin, facing, structure.controllerOffset(), x, y, z);
                    if (level.hasChunkAt(pos)) consumer.accept(pos);
                }
            }
        }
    }

    private static int activeDuration(ApiMachineControllerBlockEntity controller){
        int saved=readBatchInt(controller,"batch_duration_ticks",0);if(saved>0)return saved;
        var recipe=findBatchRecipe(controller);return recipe==null?DRIVER_DURATION_TICKS:recipe.value().durationTicks();
    }
    private static int activeSteamPerTick(ApiMachineControllerBlockEntity controller){
        int saved=readBatchInt(controller,"batch_steam_per_tick",0);if(saved>0)return saved;
        var recipe=findBatchRecipe(controller);return recipe==null?10:recipe.value().steamPerTick();
    }
    private static ItemStack activeOutput(ApiMachineControllerBlockEntity controller){
        Object itemValue=controller.getVariable("batch_output_item");Object countValue=controller.getVariable("batch_output_count");
        if(itemValue instanceof String encoded&&!encoded.isBlank())try{
            var id=ResourceLocation.parse(encoded);var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
            int count=countValue instanceof String value?Integer.parseInt(value):1;
            if(item!=net.minecraft.world.item.Items.AIR&&count>0)return new ItemStack(item,count);
        }catch(RuntimeException ignored){}
        var recipe=findBatchRecipe(controller);if(recipe!=null)return recipe.value().itemOutput().stack();
        return new ItemStack(ModItems.STEEL_INGOT.get());
    }
    private static int readBatchInt(ApiMachineControllerBlockEntity controller,String key,int fallback){
        Object value=controller.getVariable(key);try{if(value instanceof Number number)return number.intValue();if(value instanceof String text&&!text.isBlank())return Integer.parseInt(text);}catch(NumberFormatException ignored){}return fallback;
    }
    private static net.minecraft.world.item.crafting.RecipeHolder<dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe> findBatchRecipe(ApiMachineControllerBlockEntity controller){
        if(controller.getLevel()==null)return null;Object value=controller.getVariable("batch_recipe");
        if(value instanceof String text&&!text.isBlank())try{var id=ResourceLocation.parse(text);return controller.getLevel().getRecipeManager().getAllRecipesFor(ModGenerators.STEAM_FURNACE_TYPE.get()).stream().filter(holder->holder.id().equals(id)).findFirst().orElse(null);}catch(IllegalArgumentException ignored){}
        Object kind=controller.getVariable("batch_kind");if(kind instanceof String text&&!text.isBlank())return SteamFurnaceInventory.recipes(controller.getLevel().getRecipeManager()).stream().filter(holder->holder.id().getPath().endsWith("/"+text)||holder.id().getPath().equals(text)).findFirst().orElse(null);
        return null;
    }
}


