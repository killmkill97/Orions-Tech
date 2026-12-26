package dev.kmutliblock.block.entity;

import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.ebf.TmcBatch;
import dev.oriontech.neoforge.multiblock.MetalForming;
import dev.oriontech.neoforge.registry.ModMetalForming;
import dev.oriontech.neoforge.registry.ModLargeElectrolyzer;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import dev.oriontech.neoforge.multiblock.InheritedMachineRecipes;
import dev.oriontech.neoforge.pressure.RecipePressure;
import dev.oriontech.neoforge.heat.MachineHeat;

import dev.kmutliblock.block.CoilBlock;
import dev.oriontech.neoforge.multiblock.ActiveCasingBlock;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.multiblock.MachineDefinition;
import dev.kmutliblock.multiblock.MachineVariableStore;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.multiblock.MultiblockScanResult;
import dev.kmutliblock.multiblock.StructureDefinition;
import dev.kmutliblock.multiblock.MultiblockValidator;
import dev.kmutliblock.multiblock.MultiblockRuntimeBehavior;
import dev.kmutliblock.multiblock.MultiblockRuntimeBehaviors;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.oriontech.neoforge.redstone.ControlSensors;
import dev.kmutliblock.recipe.MultiblockRecipeCallbacks;
import dev.kmutliblock.registry.ApiContent;
import dev.oriontech.neoforge.me.MeDeviceEntity;
import dev.oriontech.neoforge.me.MeMultiblocks;
import dev.oriontech.neoforge.registry.ModCnc;
import dev.oriontech.neoforge.validation.CncValidation;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import org.jetbrains.annotations.Nullable;

/** Lightweight controller implementation for data-defined multiblocks. */
public final class ApiMachineControllerBlockEntity extends BlockEntity implements MenuProvider, IMenuProviderExtension, ControlSensors.Source {
    private static final String DEFINITION_TAG = "Definition";
    private static final String SELECTED_DEFINITION_TAG = "SelectedDefinition";
    private static final String RECIPE_TAG = "Recipe";
    private static final String PROGRESS_TAG = "Progress";
    private static final String FORMED_STRUCTURE_TAG = "FormedStructure";
    private static final String VARIABLES_TAG = "MachineVariables";
    private static final String ACTIVE_RECIPE_DATA_TAG = "ActiveRecipeData";
    private static final String HOOK_START_TAG = "RecipeHookStart";
    private static final String HOOK_TICK_TAG = "RecipeHookTick";
    private static final String HOOK_FINISH_TAG = "RecipeHookFinish";
    private static final String HOOK_FAIL_TAG = "RecipeHookFail";
    private static final String FUNCTION_SPEED_TAG = "FunctionRecipeSpeed";
    private static final String FUNCTION_SPEED_REMAINDER_TAG = "FunctionRecipeSpeedRemainder";
    private static final String FUNCTION_ENERGY_TAG = "FunctionRecipeEnergy";
    private static final String FUNCTION_OUTPUT_COUNTS_TAG = "FunctionRecipeOutputCounts";
    private static final String FUNCTION_STATE_INITIALIZED_TAG = "FunctionRecipeStateInitialized";
    private static final String MACHINE_FRONT_TEXTURE_TAG = "MachineFrontTexture";
    private static final String MACHINE_BASE_TEXTURE_TAG = "MachineBaseTexture";
    private static final int SCAN_INTERVAL = 20;

    private boolean formed;
    private int scanDelay;
    private int progress;
    private @Nullable ResourceLocation formedDefinition;
    private @Nullable String formedStructureId;
    private @Nullable ResourceLocation selectedDefinition;
    private @Nullable ResourceLocation machineFrontTexture;
    private @Nullable ResourceLocation machineBaseTexture;
    private @Nullable ResourceLocation activeRecipe;
    private @Nullable MultiblockRecipe activeRecipeSnapshot;
    public final @Nullable dev.oriontech.neoforge.databank.DataBank bank;
    public final @Nullable MachineHeat thermal;
    public final RecipePressure recipePressure = new RecipePressure();
    private ControlSensors sensors = ControlSensors.NONE;
    private ControlSensors inputSensors;

    /** Custom devices may supply their own readings instead of the standard pressure inputs. */
    public void setControlSensors(ControlSensors sensors) {
        this.sensors = java.util.Objects.requireNonNull(sensors);
        inputSensors = null;
    }

    @Override public ControlSensors controlSensors() {
        if (sensors.pressure() != ControlSensors.Pressure.NONE || !recipePressure.hasInputs()) return sensors;
        if (inputSensors == null) {
            inputSensors = sensors.withPressure(ControlSensors.Pressure.INPUT, () -> recipePressure.displayed(
                    activeRecipe == null ? null : MultiblockRecipeRegistry.get(activeRecipe).orElse(activeRecipeSnapshot)));
        }
        return inputSensors;
    }

    private int batchParallel = 1;
    public int batchParallel() { return this.batchParallel; }
    public @Nullable MultiblockRecipe completedThisTick;
    private String activeHookStart = "";
    private String activeHookTick = "";
    private String activeHookFinish = "";
    private String activeHookFail = "";
    private double functionRecipeSpeed = 1.0D;
    private double functionRecipeSpeedRemainder;
    private long functionRecipeEnergyPerTick;
    private List<Integer> functionRecipeOutputCounts = List.of();
    private boolean functionRecipeStateInitialized;
    private final MachineVariableStore variables = new MachineVariableStore();
    private List<BlockPos> partPositions = List.of();
    private List<BlockPos> activeCasings = List.of();
    private List<MeDeviceEntity> meDevices = List.of();
    private boolean activeCraftingModule;

    public boolean hasActiveCraftingModule() {
        return formed && activeCraftingModule;
    }

    public List<MeDeviceEntity> meDevices() {
        return this.meDevices;
    }

    private void replaceParts(List<BlockPos> positions) {
        // The same coordinates can now contain different blocks. Commit both lists together.
        if (thermal != null && positions.isEmpty()) thermal.detach();
        this.partPositions = positions;
        if (positions.isEmpty()) activeCraftingModule = false;
        if (positions.isEmpty() && level instanceof ServerLevel server) recipePressure.bind(server, List.of(), null);
        if (compressor!=null && level instanceof ServerLevel server) compressor.bind(server,positions);
        if (bank != null && level instanceof ServerLevel server) bank.bind(server, positions);
        if (turbine != null && level instanceof ServerLevel server) turbine.bind(server, positions);
        this.meDevices = MeMultiblocks.bindParts(this, positions);
    }
    public final dev.oriontech.neoforge.pressure.AirCompressor compressor;
    public final dev.oriontech.neoforge.turbine.LargeTurbine turbine;
    public final dev.oriontech.neoforge.drone.DronePort drone;
    public final @Nullable CncValidation cnc;
    private ModCnc.View cncView = ModCnc.View.SOLAR_SYSTEM;
    private boolean cncMagnified;

    public ModCnc.View cncView() { return cncView; }
    public boolean cncMagnified() { return cncMagnified; }

    public void selectCncView(ModCnc.View view, boolean magnified) {
        if (cnc == null || !(level instanceof ServerLevel) || (view == cncView && magnified == cncMagnified)) return;
        cncView = view;
        cncMagnified = magnified;
        syncToClient();
    }

    private void readCnc(CompoundTag tag) {
        cncView = ModCnc.View.read(tag.getString("CncView"));
        cncMagnified = tag.getBoolean("CncMagnified");
    }

    private void writeCnc(CompoundTag tag) {
        tag.putString("CncView", cncView.key());
        tag.putBoolean("CncMagnified", cncMagnified);
    }

    public @Nullable dev.kmutliblock.item.MultiblockConstructionTerminalItem.BuildTask construction;
    public List<BlockPos> droneParts() { return this.partPositions; }
    public boolean droneBlocked() { return controls.present() && controls.blocked(); }
    private final dev.oriontech.neoforge.redstone.ControlGroup controls=new dev.oriontech.neoforge.redstone.ControlGroup(this);
    public boolean redstonePaused(){return controls.paused;}
    public void recordControlProgress(int progress,int duration){controls.progress(progress,duration);}
    @Override public void onLoad() {
        super.onLoad();
        if (compressor!=null && level!=null && level.isClientSide)
            dev.oriontech.neoforge.pressure.ImpellerRenderer.update(this,formed);
    }

    @Override public void setBlockState(BlockState state) {
        if (state.is(getBlockState().getBlock())
                && state.getValue(MachineControllerBlock.FACING) != getBlockState().getValue(MachineControllerBlock.FACING)) {
            scanDelay = 0;
        }
        if (compressor!=null && level!=null && level.isClientSide && state.is(getBlockState().getBlock())
                && state.getValue(MachineControllerBlock.ACTIVE)!=getBlockState().getValue(MachineControllerBlock.ACTIVE))
            dev.oriontech.neoforge.pressure.ImpellerRenderer.transition(this,getBlockState().getValue(MachineControllerBlock.ACTIVE));
        super.setBlockState(state);
    }

    @Override public void onChunkUnloaded(){
        construction = null;
        if (compressor != null) {
            compressor.close();
            if (level!=null && level.isClientSide) dev.oriontech.neoforge.pressure.ImpellerRenderer.update(this,false);
        }
        if (turbine != null) turbine.close();
        if (bank != null) bank.close();
        if (thermal != null) thermal.detach();
        if (cnc != null) cnc.close();
        controls.onChunkUnloaded();
        super.onChunkUnloaded();
    }
    @Override public void setRemoved(){
        construction = null;
        if (compressor != null) {
            compressor.close();
            if (level!=null && level.isClientSide) dev.oriontech.neoforge.pressure.ImpellerRenderer.update(this,false);
        }
        if (turbine != null) turbine.close();
        if (bank != null) bank.close();
        if (thermal != null) thermal.detach();
        if (cnc != null) cnc.close();
        controls.clear();
        super.setRemoved();
    }
    private List<Component> errors = List.of();

    public ApiMachineControllerBlockEntity(BlockPos pos, BlockState state) {
        this(ApiContent.MACHINE_CONTROLLER_BLOCK_ENTITY.get(), pos, state);
    }

    public ApiMachineControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.cnc = state.getBlock() instanceof MachineControllerBlock block && ModCnc.ID.equals(block.machineId())
                ? new CncValidation() : null;
        var turbineId = state.getBlock() instanceof MachineControllerBlock block ? block.machineId() : null;
        this.turbine = dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID.equals(turbineId)
                ? new dev.oriontech.neoforge.turbine.LargeGasTurbine(this)
                : dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ID.equals(turbineId)
                ? new dev.oriontech.neoforge.turbine.LargeCombustionTurbine(this) : null;
        this.compressor = state.getBlock() instanceof MachineControllerBlock block
                && dev.oriontech.neoforge.registry.ModAirCompressor.ID.equals(block.machineId())
                ? new dev.oriontech.neoforge.pressure.AirCompressor(this) : null;
        var id = state.getBlock() instanceof MachineControllerBlock block ? block.machineId() : null;
        this.bank = dev.oriontech.neoforge.registry.ModDataBank.ID.equals(id) ? new dev.oriontech.neoforge.databank.DataBank(this) : null;
        this.thermal = bank != null ? new MachineHeat(this, 200, 300)
                : ModMetalForming.ID.equals(id) ? new MachineHeat(this, MetalForming.NORMAL)
                : (EbfRuntime.TMC.equals(id) || ModLargeElectrolyzer.ID.equals(id)) ? new MachineHeat(this) : null;
        // Formation can replace the thermal body when the configured capacity changes.
        if (thermal != null) sensors = sensors.withHeat(() -> thermal.body.heat());
        if (compressor != null) sensors = sensors.withPressure(ControlSensors.Pressure.PEAK_OUTPUT, compressor::highestPressure);
        this.drone = state.getBlock() instanceof MachineControllerBlock block
                && dev.oriontech.neoforge.registry.ModDronePort.ID.equals(block.machineId())
                ? new dev.oriontech.neoforge.drone.DronePort(this) : null;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ApiMachineControllerBlockEntity controller) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (controller.cnc != null) {
            if (controller.construction != null && controller.construction.tick(serverLevel, controller)) {
                controller.construction = null;
            }
            if (!controller.isRemoved()) controller.updateCnc(serverLevel);
            return;
        }
        if (controller.turbine != null) {
            boolean ready = controller.turbine.ready(serverLevel);
            boolean controlled = ready && controller.controls.present();
            if (controlled) controller.controls.begin(controller);
            controller.setActive(ready && controller.turbine.run(serverLevel));
            if (controlled) controller.controls.finish(controller);
            else if (!ready && controller.controls.present()) controller.controls.generationStopped();
            return;
        }
        if (controller.bank != null) {
            boolean ready = controller.bank.ready(serverLevel);
            boolean controlled = ready && controller.controls.present();
            if (controlled) controller.controls.begin(controller);
            boolean active = ready && controller.bank.run(serverLevel);
            if (!controller.isRemoved()) {
                controller.setActive(active);
                if (controlled) {
                    if (active) controller.recordControlProgress(1, 1);
                    controller.controls.finish(controller);
                }
            }
            return;
        }
        if (controller.compressor != null) {
            boolean ready=controller.compressor.ready(serverLevel);
            boolean controlled=ready && controller.controls.present();
            if (controlled) controller.controls.begin(controller);
            boolean working=ready && controller.compressor.run();
            if (!controller.isRemoved()) {
                controller.setActive(working);
                if (controlled) controller.controls.finish(controller);
            }
            return;
        }
        if (controller.drone != null) {
            boolean ready = controller.drone.ready(serverLevel);
            boolean controlled = ready && controller.controls.present();
            if (controlled) controller.controls.begin(controller);
            controller.setActive(controller.drone.tick(serverLevel, ready));
            if (controlled) controller.controls.finish(controller);
            return;
        }
        controller.completedThisTick = null;
        boolean wasFormed = controller.formed;
        ResourceLocation previousRecipe = controller.activeRecipe;
        if (--controller.scanDelay <= 0) {
            controller.scanDelay = SCAN_INTERVAL;
            controller.scan(serverLevel);
        }
        if (controller.formed) {
            if(controller.controls.present())controller.controls.begin(controller);
            if (controller.thermal != null) controller.thermal.begin();
            if (controller.thermal != null && controller.thermal.trip(serverLevel)) {
                if (!controller.isRemoved()) controller.setActive(false);
            } else if(controller.redstonePaused())controller.setActive(false);
            else controller.tickRecipes(serverLevel);
            if(controller.controls.present())controller.controls.finish(controller);
        }
        if (wasFormed != controller.formed || !java.util.Objects.equals(previousRecipe, controller.activeRecipe)) {
            controller.syncToClient();
        }
    }

    @Override
    public Component getDisplayName() {
        if (drone != null || cnc != null || compressor != null || turbine != null || bank != null) return getBlockState().getBlock().getName();
        ResourceLocation definitionId = this.targetDefinitionId();
        if (definitionId != null) {
            Component name = MultiblockDefinitions.get(definitionId)
                    .map(MachineDefinition::displayName).orElse(null);
            if (name != null) return name;
        }
        return Component.translatable("container.kmutliblock.machine_controller");
    }

    private void updateCnc(ServerLevel level) {
        Direction facing = getBlockState().getValue(MachineControllerBlock.FACING);
        if (!cnc.update(level, worldPosition, facing)) return;
        formed = cnc.status() == CncValidation.Status.VALID;
        formedDefinition = formed ? ModCnc.ID : null;
        formedStructureId = formed ? "main" : null;
        setActive(formed);
        syncToClient();
    }

    public String currentRecipeId() {
        return this.activeRecipe == null ? "" : this.activeRecipe.toString();
    }

    public String statusMessage() {
        return this.errors.isEmpty() ? "" : this.errors.getFirst().getString();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        if (bank != null) return new dev.oriontech.neoforge.databank.DataBankMenu(containerId, this, player);
        return new dev.kmutliblock.menu.MachineControllerMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        if (bank != null) return;
        buffer.writeBlockPos(this.worldPosition);
        buffer.writeUtf(this.currentRecipeId());
        buffer.writeUtf(this.statusMessage());
        if (turbine != null) buffer.writeByte(turbine instanceof dev.oriontech.neoforge.turbine.LargeCombustionTurbine ? 2 : 1);
    }

    public ContainerData menuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case 0 -> ApiMachineControllerBlockEntity.this.isFormed() ? 1 : 0;
                    case 1 -> compressor!=null ? compressor.status : cnc == null ? ApiMachineControllerBlockEntity.this.progress : cnc.mismatches();
                    case 2 -> cnc == null ? ApiMachineControllerBlockEntity.this.processTime() : cnc.status().ordinal();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) { }

            @Override
            public int getCount() { return 3; }
        };
    }

    public void refreshStructure(ServerLevel level) {
        if (cnc != null) {
            updateCnc(level);
            return;
        }
        if (bank != null && !bank.loaded(level)) return;
        if (compressor != null && !compressor.loaded(level)) return;
        if (turbine != null && !turbine.loaded(level)) return;
        if (drone != null && !drone.loaded(level)) return;
        this.scan(level);
        if (drone == null) this.syncToClient();
    }

    private void syncToClient() {
        if (this.level != null && !this.level.isClientSide()) {
            this.setChanged();
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void validateAndReport(ServerLevel level, Player player) {
        if (cnc != null) {
            updateCnc(level);
            player.sendSystemMessage(cnc.status().message(cnc.mismatches()));
            return;
        }
        if (bank != null && !bank.loaded(level)) return;
        if (compressor != null && !compressor.loaded(level)) return;
        if (turbine != null && !turbine.loaded(level)) return;
        if (drone != null && !drone.loaded(level)) return;
        MultiblockScanResult result = this.scan(level);
        if (result.formed()) {
            player.sendSystemMessage(Component.translatable("multiblock.kmutliblock.generated_formed", this.formedDefinition));
            player.sendSystemMessage(Component.translatable("multiblock.kmutliblock.parts", result.partCounts()));
        } else {
            player.sendSystemMessage(Component.translatable("multiblock.kmutliblock.not_formed"));
            result.errors().forEach(player::sendSystemMessage);
        }
    }

    public boolean isFormed() {
        if (cnc != null && level instanceof ServerLevel)
            return cnc.verified(getBlockState().getValue(MachineControllerBlock.FACING));
        return this.formed;
    }

    public Object getVariable(String id) { return this.variables.get(id); }

    public boolean setVariable(String id, Object value) {
        Object previous = this.variables.get(id);
        boolean accepted = this.variables.set(id, value);
        if (accepted && !java.util.Objects.deepEquals(previous, this.variables.get(id))) this.syncToClient();
        else if (accepted) this.setChanged();
        return accepted;
    }

    public String formedDefinitionId() {
        return this.formedDefinition == null ? "" : this.formedDefinition.toString();
    }

    public String formedStructureId() {
        return this.formedStructureId == null ? "" : this.formedStructureId;
    }

    @Nullable public ResourceLocation machineFrontTexture() { return this.machineFrontTexture; }
    @Nullable public ResourceLocation machineBaseTexture() { return this.machineBaseTexture; }

    /** Returns the pattern ID pinned to this controller, or its block's fixed ID. */
    @Nullable
    public ResourceLocation targetDefinitionId() {
        if (this.selectedDefinition != null) return this.selectedDefinition;
        return this.getBlockState().getBlock() instanceof MachineControllerBlock block ? block.machineId() : null;
    }

    public int processProgress() {
        return this.progress;
    }

    public boolean isRecipeProcessing() {
        return this.formed && this.activeRecipe != null
                && this.getBlockState().hasProperty(MachineControllerBlock.ACTIVE)
                && this.getBlockState().getValue(MachineControllerBlock.ACTIVE);
    }

    public int processTime() {
        return this.activeRecipe == null ? 0
                : MultiblockRecipeRegistry.get(this.activeRecipe).map(MultiblockRecipe::durationTicks).orElse(0);
    }

    public void clearConnectedParts(Level level) {
        if (!level.isClientSide) bindActiveCasings(level, List.of());
        controls.clear();
        if (level instanceof ServerLevel serverLevel) this.failActiveRecipe(serverLevel);
        for (BlockPos partPos : this.partPositions) {
            if ((drone != null || compressor != null || turbine != null || bank != null) && !level.hasChunkAt(partPos)) continue;
            BlockState partState = level.getBlockState(partPos);
            if (partState.getBlock() instanceof CoilBlock && partState.hasProperty(CoilBlock.ACTIVE)) {
                level.setBlock(partPos, level.getBlockState(partPos).setValue(CoilBlock.ACTIVE, false), 3);
            }
            if (level.getBlockEntity(partPos) instanceof CasingCamouflagedHatchBlockEntity hatch) {
                hatch.setMultiblockCasing(null);
            }
        }
        this.replaceParts(List.of());
    }

    private MultiblockScanResult scan(ServerLevel level) {
        MachineControllerBlock block = (MachineControllerBlock) this.getBlockState().getBlock();
        ResourceLocation requestedId = this.selectedDefinition != null ? this.selectedDefinition : block.machineId();
        List<MachineDefinition> candidates = requestedId == null
                ? MultiblockDefinitions.all()
                : MultiblockDefinitions.get(requestedId).stream().toList();
        MultiblockScanResult last = null;
        MachineDefinition selected = null;
        StructureDefinition selectedStructure = null;
        for (MachineDefinition candidate : candidates) {
            // Only the dedicated CNC controller can own this section subscription.
            if (ModCnc.ID.equals(candidate.id())) continue;
            if (dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID.equals(candidate.id())
                    && !(turbine instanceof dev.oriontech.neoforge.turbine.LargeGasTurbine)) continue;
            if (dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ID.equals(candidate.id())
                    && !(turbine instanceof dev.oriontech.neoforge.turbine.LargeCombustionTurbine)) continue;
            if (bank == null && dev.oriontech.neoforge.registry.ModDataBank.ID.equals(candidate.id())) continue;
            if (compressor==null && dev.oriontech.neoforge.registry.ModAirCompressor.ID.equals(candidate.id())) continue;
            Direction facing = this.getBlockState().getValue(MachineControllerBlock.FACING);
            for (StructureDefinition structure : candidate.structures().values()) {
                MultiblockScanResult result = MultiblockValidator.validate(
                        level, this.worldPosition, facing, candidate, structure);
                if (result.formed()) {
                    MultiblockRuntimeBehavior behavior = MultiblockRuntimeBehaviors.get(candidate.id());
                    Component extraError = behavior == null ? null
                            : behavior.validateFormation(level, this, facing, structure);
                    if (extraError != null) {
                        result = new MultiblockScanResult(candidate.id(), false, result.partPositions(),
                                result.partCounts(), List.of(extraError));
                    }
                }
                last = result;
                if (result.formed()) {
                    selected = candidate;
                    selectedStructure = structure;
                    break;
                }
            }
            if (selected != null) break;
        }
        if (selected == null || selectedStructure == null || last == null) {
            if (thermal == null || !thermal.tripped) this.failActiveRecipe(level);
            boolean textureChanged = this.updateMachineTextures(requestedId == null
                    ? null : MultiblockDefinitions.get(requestedId).orElse(null));
            boolean errorsChanged = last == null
                    ? !this.errors.equals(List.of(Component.translatable("multiblock.kmutliblock.no_definition")))
                    : !this.errors.equals(last.errors());
            this.updateHatchCasings(level, this.partPositions, List.of(), null);
            bindActiveCasings(level, List.of());
            boolean stateChanged = this.formed || this.formedDefinition != null || this.activeRecipe != null
                    || !this.partPositions.isEmpty() || errorsChanged || textureChanged;
            controls.clear();
            this.formed = false;
            this.formedDefinition = null;
            this.formedStructureId = null;
            this.replaceParts(List.of());
            this.errors = last == null
                    ? List.of(Component.translatable("multiblock.kmutliblock.no_definition"))
                    : last.errors();
            if (this.errors.isEmpty()) {
                this.errors = List.of(Component.translatable("multiblock.kmutliblock.not_formed"));
            }
            if (thermal == null || !thermal.tripped) this.clearActiveRecipe();
            this.setActive(false);
            this.setChanged();
            if (stateChanged) this.syncToClient();
            return last == null
                    ? MultiblockScanResult.missing(requestedId, this.errors.getFirst())
                    : last;
        }

        boolean structureChanged = !selected.id().equals(this.formedDefinition)
                || !selectedStructure.id().equals(this.formedStructureId);
        if (structureChanged && (thermal == null || !thermal.tripped)) this.failActiveRecipe(level);
        boolean textureChanged = this.updateMachineTextures(selected);
        boolean stateChanged = !this.formed || structureChanged
                || !this.errors.equals(last.errors()) || textureChanged;
        this.updateHatchCasings(level, this.partPositions, last.partPositions(), selectedStructure.casing());
        this.formed = true;
        this.formedDefinition = selected.id();
        this.formedStructureId = selectedStructure.id();
        this.variables.migrate(selected.variables());
        this.activeCraftingModule = last.partCounts().getOrDefault(PartRole.ACTIVE_CRAFTING, 0) > 0;
        this.replaceParts(last.partPositions());
        if (thermal != null) thermal.bind(level, selected, last.partPositions());
        boolean pressurePorts = selectedStructure.allowedParts().contains(PartRole.PRESSURE_INPUT)
                || selectedStructure.keyAllowedParts().values().stream().anyMatch(roles -> roles.contains(PartRole.PRESSURE_INPUT));
        recipePressure.bind(level, pressurePorts ? last.partPositions() : List.of(), selected.pressure());
        bindActiveCasings(level, last.activeCasings());
        controls.bind(this.partPositions);
        this.errors = last.errors();
        this.setChanged();
        if (stateChanged) this.syncToClient();
        return last;
    }

    private boolean updateMachineTextures(@Nullable MachineDefinition definition) {
        ResourceLocation front = definition == null ? null : definition.machineFrontTexture();
        ResourceLocation base = definition == null ? null : definition.machineBaseTexture();
        if (java.util.Objects.equals(this.machineFrontTexture, front)
                && java.util.Objects.equals(this.machineBaseTexture, base)) return false;
        this.machineFrontTexture = front;
        this.machineBaseTexture = base;
        return true;
    }

    private void updateHatchCasings(
            ServerLevel level,
            List<BlockPos> previousParts,
            List<BlockPos> currentParts,
            @Nullable ResourceLocation casing
    ) {
        java.util.Set<BlockPos> current = java.util.Set.copyOf(currentParts);
        for (BlockPos pos : previousParts) {
            if (!current.contains(pos) && level.getBlockEntity(pos) instanceof CasingCamouflagedHatchBlockEntity hatch) {
                hatch.setMultiblockCasing(null);
            }
        }
        for (BlockPos pos : currentParts) {
            if (level.getBlockEntity(pos) instanceof CasingCamouflagedHatchBlockEntity hatch) {
                hatch.setMultiblockCasing(casing);
            }
        }
    }

    private void tickRecipes(ServerLevel level) {
        if (dev.oriontech.neoforge.registry.ModS7Entities.ID.equals(this.formedDefinition)) {
            boolean filled=dev.oriontech.neoforge.multiblock.S7Entities.replenish(level, this.partPositions);
            if(filled)controls.progress(1,1);
            this.setActive(filled);
            return;
        }
        if (this.activeRecipe != null) {
            MultiblockRecipe active = MultiblockRecipeRegistry.get(this.activeRecipe).orElse(null);
            if (active == null) {
                this.failActiveRecipe(level);
                this.setActive(false);
                return;
            }
            if (EbfRuntime.isTmc(this) || RecipeMultiblockOverclockRuntime.supportsParallel(formedDefinition)) {
                if (this.activeRecipeSnapshot == null)
                    this.activeRecipeSnapshot = TmcBatch.scale(active, this.batchParallel);
                active = this.activeRecipeSnapshot;
            }
            this.ensureFunctionRecipeState(active);
            this.tickGenericRecipe(level, active);
            return;
        }

        MultiblockRecipe candidate = this.findMultiblockRecipe(level);
        if (candidate != null && (EbfRuntime.isTmc(this) || RecipeMultiblockOverclockRuntime.supportsParallel(formedDefinition))) {
            var batch = TmcBatch.plan(this, candidate, probe -> {
                this.batchParallel = probe.copies();
                try {
                    return recipePressure.available(probe.recipe(), probe.copies())
                            && this.canConsumeInputs(level, probe.recipe()) && this.canFitOutputs(level, probe.recipe());
                } finally {
                    this.batchParallel = 1;
                }
            });
            candidate = batch.recipe();
            this.batchParallel = batch.copies();
        }
        if (candidate != null && this.consumeInputs(level, candidate)) {
            this.activeRecipe = candidate.id();
            this.activeRecipeSnapshot = candidate;
            this.activeHookStart = candidate.onStart();
            this.activeHookTick = candidate.onProcessingTick();
            this.activeHookFinish = candidate.onFinish();
            this.activeHookFail = candidate.onFail();
            this.progress = 0;
            this.initializeFunctionRecipeState(candidate);
            this.setChanged();
            MultiblockRecipeCallbacks.invokeHook(this.activeHookStart, this, level, this.worldPosition, candidate);
            this.tickGenericRecipe(level, candidate);
            return;
        }
        this.batchParallel = 1;

        this.setActive(false);
    }

    private void tickGenericRecipe(ServerLevel level, MultiblockRecipe recipe) {
        MultiblockRecipe outputRecipe = this.effectiveFunctionRecipe(recipe);
        if (this.progress >= recipe.durationTicks()) {
            if (this.insertOutputs(level, outputRecipe)) {
                MultiblockRecipeCallbacks.invokeHook(this.activeHookFinish, this, level, this.worldPosition, recipe);
                this.clearActiveRecipe();
                this.setActive(false);
                this.setChanged();
            } else {
                this.setActive(false);
            }
            return;
        }
        if (!this.canFitOutputs(level, outputRecipe)) {
            this.setActive(false);
            return;
        }
        if (!recipePressure.available(recipe, batchParallel) || !this.consumeEnergy(this.functionRecipeEnergyPerTick)) {
            this.setActive(false);
            return;
        }
        MultiblockRuntimeBehavior behavior = this.formedDefinition == null ? null
                : MultiblockRuntimeBehaviors.get(this.formedDefinition);
        if (behavior != null) {
            MultiblockRuntimeBehavior.ProcessingResult decision = behavior.beforeRecipeProgress(level, this, recipe);
            if (decision != MultiblockRuntimeBehavior.ProcessingResult.CONTINUE) {
                this.failActiveRecipe(level);
                this.setActive(false);
                this.setChanged();
                if (decision == MultiblockRuntimeBehavior.ProcessingResult.DESTROY_CONTROLLER) {
                    level.removeBlock(this.worldPosition, false);
                }
                return;
            }
        }
        this.functionRecipeSpeedRemainder += this.functionRecipeSpeed;
        int progressDelta = (int) Math.min(Integer.MAX_VALUE, Math.floor(this.functionRecipeSpeedRemainder));
        boolean running = progressDelta > 0 || thermal != null && thermal.working;
        if (running && !recipePressure.progress(recipe, batchParallel)) {
            this.functionRecipeSpeedRemainder -= progressDelta;
            this.setActive(false);
            return;
        }
        if (thermal != null && thermal.trip(level)) {
            this.functionRecipeSpeedRemainder -= progressDelta;
            if (!isRemoved()) this.setActive(false);
            return;
        }
        if (progressDelta > 0) {
            this.progress = (int) Math.min(Integer.MAX_VALUE, (long) this.progress + progressDelta);
            this.functionRecipeSpeedRemainder -= progressDelta;
            controls.progress(this.progress,recipe.durationTicks());
        }
        this.setActive(running || thermal == null);
        MultiblockRecipeCallbacks.invokeHook(this.activeHookTick, this, level, this.worldPosition, recipe);
        this.setChanged();
        if (this.progress >= recipe.durationTicks()) {
            if (this.insertOutputs(level, this.effectiveFunctionRecipe(recipe))) {
                MultiblockRecipeCallbacks.invokeHook(this.activeHookFinish, this, level, this.worldPosition, recipe);
                this.clearActiveRecipe();
                // Keep the casings lit through the final work tick, including one-tick batches.
                if (thermal != null) this.completedThisTick = recipe;
                else this.setActive(false);
            } else {
                this.setActive(false);
            }
        }
    }

    @Nullable
    private MultiblockRecipe findMultiblockRecipe(ServerLevel level) {
        if (this.formedDefinition == null) return null;
        boolean defaultPressureReady = recipePressure.available(null, 1);
        boolean forming = ModMetalForming.ID.equals(this.formedDefinition);
        if (forming && !defaultPressureReady) return null;
        var candidates = forming ? MetalForming.candidates(this, this.itemBuses(level, PartRole.ITEM_INPUT))
                : ModLargeElectrolyzer.ID.equals(formedDefinition) && !MeMultiblocks.hasDevices(this)
                ? InheritedMachineRecipes.electrolyzerCandidates(this.itemBuses(level, PartRole.ITEM_INPUT),
                        this.fluidHatches(level, PartRole.FLUID_INPUT))
                : MultiblockRecipeRegistry.forMultiblock(this.formedDefinition);
        for (MultiblockRecipe recipe : candidates) {
            if (!(recipe.pressure() == null ? defaultPressureReady : recipePressure.available(recipe, 1))) continue;
            if (!MultiblockRecipeCallbacks.testCondition(recipe, this, level, this.worldPosition)) continue;
            if (this.canConsumeInputs(level, recipe) && this.canFitOutputs(level, recipe)) return recipe;
        }
        return null;
    }

    private boolean canConsumeInputs(ServerLevel level, MultiblockRecipe recipe) {
        Map<Item, Integer> items = itemRequirements(recipe.itemInputs(), true);
        Map<Fluid, Integer> fluids = fluidRequirements(recipe.fluidInputs());
        if (items == null || fluids == null) return false;
        List<ItemBusBlockEntity> inputBuses = this.itemBuses(level, PartRole.ITEM_INPUT);
        for (Map.Entry<Item, Integer> requirement : items.entrySet()) {
            int remaining = requirement.getValue();
            for (ItemBusBlockEntity bus : inputBuses) {
                remaining -= bus.extractMatching(requirement.getKey(), remaining, true);
                if (remaining <= 0) break;
            }
            if (remaining > 0) return false;
        }
        List<FluidHatchBlockEntity> inputHatches = this.fluidHatches(level, PartRole.FLUID_INPUT);
        for (Map.Entry<Fluid, Integer> requirement : fluids.entrySet()) {
            int remaining = requirement.getValue();
            for (FluidHatchBlockEntity hatch : inputHatches) {
                FluidStack stored = hatch.storedFluid();
                if (stored.is(requirement.getKey())) remaining -= Math.min(remaining, stored.getAmount());
                if (remaining <= 0) break;
            }
            if (remaining > 0) return false;
        }
        return true;
    }

    private boolean consumeInputs(ServerLevel level, MultiblockRecipe recipe) {
        if (!this.canConsumeInputs(level, recipe)) return false;
        Map<Item, Integer> items = itemRequirements(recipe.itemInputs(), false);
        Map<Fluid, Integer> fluids = fluidRequirements(recipe.fluidInputs());
        for (Map.Entry<Item, Integer> requirement : items.entrySet()) {
            int remaining = requirement.getValue();
            for (ItemBusBlockEntity bus : this.itemBuses(level, PartRole.ITEM_INPUT)) {
                remaining -= bus.extractMatching(requirement.getKey(), remaining, false);
                if (remaining <= 0) break;
            }
            if (remaining > 0) return false; // All checks ran on the server thread immediately before extraction.
        }
        for (Map.Entry<Fluid, Integer> requirement : fluids.entrySet()) {
            int remaining = requirement.getValue();
            for (FluidHatchBlockEntity hatch : this.fluidHatches(level, PartRole.FLUID_INPUT)) {
                FluidStack stored = hatch.storedFluid();
                if (!stored.is(requirement.getKey())) continue;
                int moved = Math.min(remaining, stored.getAmount());
                if (moved > 0 && hatch.drainFluid(requirement.getKey(), moved, true)) remaining -= moved;
                if (remaining <= 0) break;
            }
            if (remaining > 0) return false;
        }
        return true;
    }

    private static @Nullable Map<Item, Integer> itemRequirements(List<MultiblockRecipe.ItemInput> inputs, boolean includeCatalysts) {
        Map<Item, Integer> required = new LinkedHashMap<>();
        for (MultiblockRecipe.ItemInput input : inputs) {
            if (!includeCatalysts && !input.consumed()) continue;
            Item item = BuiltInRegistries.ITEM.getOptional(input.itemId()).orElse(null);
            if (item == null) return null;
            required.merge(item, input.count(), Integer::sum);
        }
        return required;
    }

    private static @Nullable Map<Fluid, Integer> fluidRequirements(List<MultiblockRecipe.FluidInput> inputs) {
        Map<Fluid, Integer> required = new LinkedHashMap<>();
        for (MultiblockRecipe.FluidInput input : inputs) {
            Fluid fluid = BuiltInRegistries.FLUID.getOptional(input.fluidId()).orElse(null);
            if (fluid == null) return null;
            required.merge(fluid, input.amountMb(), Integer::sum);
        }
        return required;
    }

    private boolean canFitOutputs(ServerLevel level, MultiblockRecipe recipe) {
        List<ItemBusBlockEntity> outputBuses = this.itemBuses(level, PartRole.ITEM_OUTPUT);
        Map<ItemBusBlockEntity, Map<Integer, ItemStack>> virtualItems = new LinkedHashMap<>();
        for (ItemBusBlockEntity bus : outputBuses) {
            Map<Integer, ItemStack> slots = new LinkedHashMap<>();
            bus.storedItems().forEach(entry -> slots.put(entry.getKey(), entry.getValue().copy()));
            virtualItems.put(bus, slots);
        }
        for (MultiblockRecipe.ItemOutput output : recipe.itemOutputs()) {
            Item item = BuiltInRegistries.ITEM.getOptional(output.itemId()).orElse(null);
            if (item == null || !simulateItemInsert(virtualItems, new ItemStack(item, output.count()))) return false;
        }

        List<FluidHatchBlockEntity> fluidOutputs = this.fluidHatches(level, PartRole.FLUID_OUTPUT);
        Map<FluidHatchBlockEntity, FluidStack> virtualFluids = new LinkedHashMap<>();
        fluidOutputs.forEach(hatch -> virtualFluids.put(hatch, hatch.storedFluid()));
        Map<Fluid, Integer> fluidResults = fluidOutputs(recipe.fluidOutputs());
        if (fluidResults == null) return false;
        for (Map.Entry<Fluid, Integer> output : fluidResults.entrySet()) {
            int remaining = output.getValue();
            for (FluidHatchBlockEntity hatch : fluidOutputs) {
                FluidStack current = virtualFluids.get(hatch);
                Fluid filter = hatch.outputFilter();
                if (filter != net.minecraft.world.level.material.Fluids.EMPTY && filter != output.getKey()) continue;
                if (!current.isEmpty() && !current.is(output.getKey())) continue;
                long capacity = hatch.capacityMb();
                int space = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, capacity - current.getAmount()));
                int moved = Math.min(remaining, space);
                if (moved > 0) {
                    virtualFluids.put(hatch, current.isEmpty() ? new FluidStack(output.getKey(), moved)
                            : current.copyWithAmount(current.getAmount() + moved));
                    remaining -= moved;
                }
                if (remaining <= 0) break;
            }
            if (remaining > 0) return false;
        }
        return true;
    }

    private static boolean simulateItemInsert(Map<ItemBusBlockEntity, Map<Integer, ItemStack>> buses, ItemStack output) {
        ItemStack remaining = output.copy();
        for (Map.Entry<ItemBusBlockEntity, Map<Integer, ItemStack>> entry : buses.entrySet()) {
            ItemBusBlockEntity bus = entry.getKey();
            Map<Integer, ItemStack> slots = entry.getValue();
            for (Map.Entry<Integer, ItemStack> slot : slots.entrySet()) {
                ItemStack existing = slot.getValue();
                if (!ItemStack.isSameItemSameComponents(existing, remaining)) continue;
                int limit = bus.getMaxStackSize(existing);
                int moved = Math.min(remaining.getCount(), limit - existing.getCount());
                if (moved > 0) {
                    existing.grow(moved);
                    remaining.shrink(moved);
                }
                if (remaining.isEmpty()) return true;
            }
            for (int slot = 0; slot < bus.getContainerSize() && !remaining.isEmpty(); slot++) {
                if (slots.containsKey(slot)) continue;
                int moved = Math.min(remaining.getCount(), bus.getMaxStackSize(remaining));
                slots.put(slot, remaining.copyWithCount(moved));
                remaining.shrink(moved);
            }
            if (remaining.isEmpty()) return true;
        }
        return remaining.isEmpty();
    }

    private boolean insertOutputs(ServerLevel level, MultiblockRecipe recipe) {
        if (!this.canFitOutputs(level, recipe)) return false;
        for (MultiblockRecipe.ItemOutput output : recipe.itemOutputs()) {
            Item item = BuiltInRegistries.ITEM.getOptional(output.itemId()).orElse(null);
            if (item == null) return false;
            ItemStack remaining = new ItemStack(item, output.count());
            for (ItemBusBlockEntity bus : this.itemBuses(level, PartRole.ITEM_OUTPUT)) {
                remaining = bus.insertFromController(remaining);
                if (remaining.isEmpty()) break;
            }
            if (!remaining.isEmpty()) return false;
        }
        Map<Fluid, Integer> fluidResults = fluidOutputs(recipe.fluidOutputs());
        if (fluidResults == null) return false;
        for (Map.Entry<Fluid, Integer> output : fluidResults.entrySet()) {
            FluidStack remaining = new FluidStack(output.getKey(), output.getValue());
            for (FluidHatchBlockEntity hatch : this.fluidHatches(level, PartRole.FLUID_OUTPUT)) {
                int moved = hatch.fillFluid(remaining, true);
                if (moved > 0) remaining.shrink(moved);
                if (remaining.isEmpty()) break;
            }
            if (!remaining.isEmpty()) return false;
        }
        return true;
    }

    private static @Nullable Map<Fluid, Integer> fluidOutputs(List<MultiblockRecipe.FluidOutput> outputs) {
        Map<Fluid, Integer> required = new LinkedHashMap<>();
        for (MultiblockRecipe.FluidOutput output : outputs) {
            Fluid fluid = BuiltInRegistries.FLUID.getOptional(output.fluidId()).orElse(null);
            if (fluid == null) return null;
            required.merge(fluid, output.amountMb(), Integer::sum);
        }
        return required;
    }

    private List<ItemBusBlockEntity> itemBuses(ServerLevel level, PartRole role) {
        return this.partPositions.stream().map(level::getBlockEntity)
                .filter(ItemBusBlockEntity.class::isInstance).map(ItemBusBlockEntity.class::cast)
                .filter(bus -> bus.role() == role).toList();
    }

    private List<FluidHatchBlockEntity> fluidHatches(ServerLevel level, PartRole role) {
        return this.partPositions.stream().map(level::getBlockEntity)
                .filter(FluidHatchBlockEntity.class::isInstance).map(FluidHatchBlockEntity.class::cast)
                .filter(hatch -> hatch.role() == role).toList();
    }

    private void failActiveRecipe(ServerLevel level) {
        if (this.activeRecipe != null) {
            MultiblockRecipe recipe = MultiblockRecipeRegistry.get(this.activeRecipe).orElse(this.activeRecipeSnapshot);
            MultiblockRecipeCallbacks.invokeHook(this.activeHookFail, this, level, this.worldPosition, recipe);
        }
        this.clearActiveRecipe();
    }

    private void clearActiveRecipe() {
        this.activeRecipe = null;
        this.batchParallel = 1;
        this.activeRecipeSnapshot = null;
        this.progress = 0;
        this.activeHookStart = "";
        this.activeHookTick = "";
        this.activeHookFinish = "";
        this.activeHookFail = "";
        this.functionRecipeSpeed = 1.0D;
        this.functionRecipeSpeedRemainder = 0.0D;
        this.functionRecipeEnergyPerTick = 0L;
        this.functionRecipeOutputCounts = List.of();
        this.functionRecipeStateInitialized = false;
    }

    private void initializeFunctionRecipeState(MultiblockRecipe recipe) {
        this.functionRecipeSpeed = 1.0D;
        this.functionRecipeSpeedRemainder = 0.0D;
        this.functionRecipeEnergyPerTick = recipe.energyPerTick();
        this.functionRecipeOutputCounts = recipe.itemOutputs().stream().map(MultiblockRecipe.ItemOutput::count).toList();
        this.functionRecipeStateInitialized = true;
    }

    private void ensureFunctionRecipeState(MultiblockRecipe recipe) {
        if (!this.functionRecipeStateInitialized || this.functionRecipeOutputCounts.size() != recipe.itemOutputs().size()) {
            this.initializeFunctionRecipeState(recipe);
        }
    }

    private MultiblockRecipe effectiveFunctionRecipe(MultiblockRecipe recipe) {
        if (!recipe.id().equals(this.activeRecipe)
                || this.functionRecipeOutputCounts.size() != recipe.itemOutputs().size()) return recipe;
        return recipe.withItemOutputCounts(this.functionRecipeOutputCounts);
    }

    public double functionRecipeSpeed() { return this.functionRecipeSpeed; }
    public long functionRecipeEnergyPerTick() { return this.functionRecipeEnergyPerTick; }
    public int functionRecipeOutputCount(MultiblockRecipe recipe, int index) {
        if (index < 0 || index >= recipe.itemOutputs().size()) {
            throw new IllegalArgumentException("Recipe item output index out of range: " + index);
        }
        return this.effectiveFunctionRecipe(recipe).itemOutputs().get(index).count();
    }

    public void setFunctionRecipeSpeed(double value) {
        this.functionRecipeSpeed = requireFiniteNonNegative(value, "recipe speed");
        this.setChanged();
    }

    public void setFunctionRecipeEnergyPerTick(double value) {
        if (!Double.isFinite(value) || value < 0.0D || value > Long.MAX_VALUE) {
            throw new IllegalArgumentException("Recipe FE/t must be a finite non-negative number");
        }
        this.functionRecipeEnergyPerTick = (long) Math.ceil(value);
        this.setChanged();
    }

    public void setFunctionRecipeOutputCount(MultiblockRecipe recipe, int index, double value) {
        if (index < 0 || index >= recipe.itemOutputs().size()) {
            throw new IllegalArgumentException("Recipe item output index out of range: " + index);
        }
        if (!Double.isFinite(value) || value < 0.0D || value > Integer.MAX_VALUE || value != Math.rint(value)) {
            throw new IllegalArgumentException("Recipe output count must be a non-negative integer");
        }
        this.ensureFunctionRecipeState(recipe);
        List<Integer> updated = new ArrayList<>(this.functionRecipeOutputCounts);
        updated.set(index, (int) value);
        this.functionRecipeOutputCounts = List.copyOf(updated);
        this.setChanged();
    }

    public void setFunctionRecipeProgress(double value) {
        if (!Double.isFinite(value) || value < 0.0D || value > Integer.MAX_VALUE || value != Math.rint(value)) {
            throw new IllegalArgumentException("Recipe progress must be a non-negative integer tick count");
        }
        this.progress = (int) value;
        this.setChanged();
    }

    public long totalEnergyCapacity() {
        long total = 0L;
        for (EnergyInputHatchBlockEntity hatch : this.energyHatches()) {
            total = saturatedAdd(total, hatch.capacity());
        }
        return total;
    }

    public long totalStoredEnergy() {
        long total = 0L;
        for (EnergyInputHatchBlockEntity hatch : this.energyHatches()) {
            total = saturatedAdd(total, hatch.storedEnergy());
        }
        return total;
    }

    private static long saturatedAdd(long left, long right) {
        if (right > 0L && left > Long.MAX_VALUE - right) return Long.MAX_VALUE;
        return left + right;
    }

    private static double requireFiniteNonNegative(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0D) {
            throw new IllegalArgumentException(name + " must be a finite non-negative number");
        }
        return value;
    }

    private boolean consumeEnergy(long amount) {
        if (amount <= 0L) return true;
        List<EnergyInputHatchBlockEntity> hatches = this.energyHatches();
        long available = hatches.stream().mapToLong(EnergyInputHatchBlockEntity::storedEnergy).sum();
        if (available < amount) return false;
        long remaining = amount;
        for (EnergyInputHatchBlockEntity hatch : hatches) {
            long take = Math.min(remaining, hatch.storedEnergy());
            if (take > 0L) hatch.consumeEnergy(take, false);
            remaining -= take;
            if (remaining <= 0L) break;
        }
        return true;
    }

    private List<EnergyInputHatchBlockEntity> energyHatches() {
        if (this.level == null) return List.of();
        return this.partPositions.stream().map(this.level::getBlockEntity)
                .filter(EnergyInputHatchBlockEntity.class::isInstance)
                .map(EnergyInputHatchBlockEntity.class::cast).toList();
    }

    private void bindActiveCasings(Level level, List<BlockPos> positions) {
        if (activeCasings.isEmpty() && positions.isEmpty()) return;
        if (!activeCasings.equals(positions)) {
            var current = java.util.Set.copyOf(positions);
            for (BlockPos pos : activeCasings)
                if (!current.contains(pos)) ActiveCasingBlock.setActive(level, pos, false);
            activeCasings = positions;
        }
        boolean active = getBlockState().getValue(MachineControllerBlock.ACTIVE);
        for (BlockPos pos : activeCasings) ActiveCasingBlock.setActive(level, pos, active);
    }

    private void setActive(boolean active) {
        if (this.level == null) return;
        BlockState state = this.getBlockState();
        if (state.hasProperty(MachineControllerBlock.ACTIVE) && state.getValue(MachineControllerBlock.ACTIVE) != active) {
            this.level.setBlock(this.worldPosition, state.setValue(MachineControllerBlock.ACTIVE, active), 3);
            for (BlockPos pos : activeCasings) ActiveCasingBlock.setActive(level, pos, active);
        }
    }

    private static @Nullable ResourceLocation readDefinition(CompoundTag tag, String key) {
        if (!tag.contains(key)) return null;
        String value = tag.getString(key);
        if ("kmutliblock:test_multiblock".equals(value)) return dev.kmutliblock.registry.ApiContent.TEST_MULTIBLOCK_ID;
        return ResourceLocation.tryParse(value);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (turbine != null) turbine.load(tag);
        if (tag.contains("ActiveCasings"))
            activeCasings = java.util.Arrays.stream(tag.getLongArray("ActiveCasings")).mapToObj(BlockPos::of).toList();
        if (drone != null && tag.contains("Drone")) drone.read(tag.getCompound("Drone"), registries);
        if (cnc != null) readCnc(tag);
        this.formedDefinition = readDefinition(tag, DEFINITION_TAG);
        this.formedStructureId = tag.contains(FORMED_STRUCTURE_TAG) ? tag.getString(FORMED_STRUCTURE_TAG) : null;
        this.selectedDefinition = readDefinition(tag, SELECTED_DEFINITION_TAG);
        this.machineFrontTexture = tag.contains(MACHINE_FRONT_TEXTURE_TAG)
                ? ResourceLocation.tryParse(tag.getString(MACHINE_FRONT_TEXTURE_TAG)) : null;
        this.machineBaseTexture = tag.contains(MACHINE_BASE_TEXTURE_TAG)
                ? ResourceLocation.tryParse(tag.getString(MACHINE_BASE_TEXTURE_TAG)) : null;
        this.activeRecipe = tag.contains(RECIPE_TAG) ? ResourceLocation.tryParse(tag.getString(RECIPE_TAG)) : null;
        this.activeRecipeSnapshot = null;
        recipePressure.load(tag);
        if (thermal != null) thermal.load(tag);
        if (bank != null) bank.load(tag);
        this.batchParallel = this.activeRecipe == null ? 1 : Math.clamp(tag.getInt("BatchParallel"), 1, 64);
        if (this.activeRecipe != null && tag.contains(ACTIVE_RECIPE_DATA_TAG)) {
            try {
                com.google.gson.JsonObject snapshot = com.google.gson.JsonParser.parseString(
                        tag.getString(ACTIVE_RECIPE_DATA_TAG)).getAsJsonObject();
                this.activeRecipeSnapshot = dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener
                        .parseRecipe(this.activeRecipe, snapshot);
            } catch (RuntimeException exception) {
                dev.kmutliblock.Kmutliblock.LOGGER.warn("Could not restore active recipe snapshot {}", this.activeRecipe, exception);
            }
        }
        this.progress = Math.max(0, tag.getInt(PROGRESS_TAG));
        this.activeHookStart = tag.getString(HOOK_START_TAG);
        this.activeHookTick = tag.getString(HOOK_TICK_TAG);
        this.activeHookFinish = tag.getString(HOOK_FINISH_TAG);
        this.activeHookFail = tag.getString(HOOK_FAIL_TAG);
        this.functionRecipeSpeed = tag.contains(FUNCTION_SPEED_TAG) ? tag.getDouble(FUNCTION_SPEED_TAG) : 1.0D;
        this.functionRecipeSpeedRemainder = tag.getDouble(FUNCTION_SPEED_REMAINDER_TAG);
        this.functionRecipeEnergyPerTick = tag.contains(FUNCTION_ENERGY_TAG)
                ? tag.getLong(FUNCTION_ENERGY_TAG) : 0L;
        this.functionRecipeOutputCounts = tag.contains(FUNCTION_OUTPUT_COUNTS_TAG)
                ? java.util.Arrays.stream(tag.getIntArray(FUNCTION_OUTPUT_COUNTS_TAG)).boxed().toList() : List.of();
        this.functionRecipeStateInitialized = tag.getBoolean(FUNCTION_STATE_INITIALIZED_TAG);
        if (tag.contains(VARIABLES_TAG, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            this.variables.load(tag.getCompound(VARIABLES_TAG));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (turbine != null) turbine.save(tag);
        if (!activeCasings.isEmpty()) tag.putLongArray("ActiveCasings", activeCasings.stream().mapToLong(BlockPos::asLong).toArray());
        if (drone != null) tag.put("Drone", drone.save(registries));
        if (cnc != null) writeCnc(tag);
        if (this.formedDefinition != null) tag.putString(DEFINITION_TAG, this.formedDefinition.toString());
        if (this.formedStructureId != null) tag.putString(FORMED_STRUCTURE_TAG, this.formedStructureId);
        if (this.selectedDefinition != null) tag.putString(SELECTED_DEFINITION_TAG, this.selectedDefinition.toString());
        if (this.machineFrontTexture != null) tag.putString(MACHINE_FRONT_TEXTURE_TAG, this.machineFrontTexture.toString());
        if (this.machineBaseTexture != null) tag.putString(MACHINE_BASE_TEXTURE_TAG, this.machineBaseTexture.toString());
        recipePressure.save(tag);
        if (thermal != null) thermal.save(tag);
        if (bank != null) bank.save(tag);
        if (this.batchParallel > 1) tag.putInt("BatchParallel", this.batchParallel);
        if (this.activeRecipe != null) tag.putString(RECIPE_TAG, this.activeRecipe.toString());
        if (this.activeRecipeSnapshot != null) {
            com.google.gson.JsonObject snapshot = dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener
                    .toJson(this.activeRecipeSnapshot);
            tag.putString(ACTIVE_RECIPE_DATA_TAG, snapshot.toString());
        }
        tag.putInt(PROGRESS_TAG, Math.max(0, this.progress));
        tag.putString(HOOK_START_TAG, this.activeHookStart);
        tag.putString(HOOK_TICK_TAG, this.activeHookTick);
        tag.putString(HOOK_FINISH_TAG, this.activeHookFinish);
        tag.putString(HOOK_FAIL_TAG, this.activeHookFail);
        tag.putDouble(FUNCTION_SPEED_TAG, this.functionRecipeSpeed);
        tag.putDouble(FUNCTION_SPEED_REMAINDER_TAG, this.functionRecipeSpeedRemainder);
        tag.putLong(FUNCTION_ENERGY_TAG, this.functionRecipeEnergyPerTick);
        tag.putIntArray(FUNCTION_OUTPUT_COUNTS_TAG, this.functionRecipeOutputCounts.stream().mapToInt(Integer::intValue).toArray());
        tag.putBoolean(FUNCTION_STATE_INITIALIZED_TAG, this.functionRecipeStateInitialized);
        tag.put(VARIABLES_TAG, this.variables.save());
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (drone != null) tag.put("DroneView", drone.viewTag());
        if (cnc != null) writeCnc(tag);
        tag.putBoolean("Formed", this.formed);
        tag.putString("ActiveRecipe", this.currentRecipeId());
        tag.putInt("Progress", this.progress);
        tag.putString("StatusMessage", this.statusMessage());
        tag.put(VARIABLES_TAG, this.variables.save());
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (drone != null) drone.readView(tag.getCompound("DroneView"));
        if (cnc != null) readCnc(tag);
        this.formed = tag.getBoolean("Formed");
        if (compressor!=null && level!=null && level.isClientSide)
            dev.oriontech.neoforge.pressure.ImpellerRenderer.update(this,formed);
        this.activeRecipe = tag.contains("ActiveRecipe")
                ? ResourceLocation.tryParse(tag.getString("ActiveRecipe")) : null;
        this.progress = Math.max(0, tag.getInt("Progress"));
        String status = tag.getString("StatusMessage");
        this.errors = status.isEmpty() ? List.of() : List.of(Component.literal(status));
        if (tag.contains(VARIABLES_TAG, Tag.TAG_COMPOUND)) this.variables.load(tag.getCompound(VARIABLES_TAG));
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet,
            HolderLookup.Provider registries) {
        if (drone != null || cnc != null || compressor != null || turbine != null) handleUpdateTag(packet.getTag(), registries);
        else super.onDataPacket(connection, packet, registries);
    }
}
