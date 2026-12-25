package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.redstone.*;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.block.MachineHullBlock;
import dev.oriontech.neoforge.block.BlackHoleBlock;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Orion's Tech 블록 등록부. */
public final class ModBlocks {
    public static final net.minecraft.resources.ResourceLocation STEAM_FURNACE_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "steam_furnace");
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(OrionTech.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, OrionTech.MOD_ID);

    public static final DeferredBlock<ControlHatch> REDSTONE_CONTROL_HATCH = BLOCKS.register("redstone_control_hatch",
            () -> new ControlHatch(BlockBehaviour.Properties.of().strength(3,6).sound(SoundType.METAL)));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ControlHatch.Entity>> REDSTONE_ENTITY =
            BLOCK_ENTITIES.register("redstone_control_hatch", () -> BlockEntityType.Builder.of(ControlHatch.Entity::new,REDSTONE_CONTROL_HATCH.get()).build(null));
    public static final DeferredBlock<SignalCable> REDSTONE_CABLE = BLOCKS.register("redstone_cable", () -> new SignalCable());
    public static final DeferredBlock<SignalCable> FIXED_REDSTONE_CABLE = BLOCKS.register("constant_redstone_cable", () -> new SignalCable(SignalCable.Mode.FIXED));
    public static final DeferredBlock<SignalCable> REPEATER_REDSTONE_CABLE = BLOCKS.register("repeater_redstone_cable", () -> new SignalCable(SignalCable.Mode.REPEATER));
    static {
        // Old chunk palettes describe boosting lines. Preserve every face and the saved power.
        BLOCKS.addAlias(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID,"fixed_redstone_cable"),
                REPEATER_REDSTONE_CABLE.getId());
    }
    public static final DeferredBlock<LogicGate> NOT_GATE = BLOCKS.register("not_gate", () -> new LogicGate(LogicGate.Op.NOT));
    public static final DeferredBlock<LogicGate> AND_GATE = BLOCKS.register("and_gate", () -> new LogicGate(LogicGate.Op.AND));
    public static final DeferredBlock<LogicGate> OR_GATE = BLOCKS.register("or_gate", () -> new LogicGate(LogicGate.Op.OR));
    public static final DeferredBlock<LogicGate> XOR_GATE = BLOCKS.register("xor_gate", () -> new LogicGate(LogicGate.Op.XOR));
    public static final DeferredBlock<MemoryGate.Latch> RS_LATCH = BLOCKS.register("rs_latch", MemoryGate.Latch::new);
    public static final DeferredBlock<MemoryGate.Toggle> MEMORY_TOGGLE = BLOCKS.register("memory_toggle", MemoryGate.Toggle::new);
    public static final DeferredBlock<TimerBlock> TIMER = BLOCKS.register("timer", TimerBlock::new);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<TimerBlock.Entity>> TIMER_ENTITY =
            BLOCK_ENTITIES.register("timer", () -> BlockEntityType.Builder.of(TimerBlock.Entity::new,TIMER.get()).build(null));

    public static final DeferredBlock<Block> RAINBOW_BLOCK = BLOCKS.register("rainbow_block",
            () -> new Block(BlockBehaviour.Properties.of().strength(1.5F,6).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<BlackHoleBlock> BLACK_HOLE = BLOCKS.register("black_hole",
            () -> new BlackHoleBlock(BlockBehaviour.Properties.of().noCollission().noOcclusion().strength(-1F, 3600000F)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlackHoleBlock.Anchor>> BLACK_HOLE_ENTITY =
            BLOCK_ENTITIES.register("black_hole", () -> BlockEntityType.Builder.of(BlackHoleBlock.Anchor::new, BLACK_HOLE.get()).build(null));

    public static final DeferredBlock<Block> REFRACTORY_BRICKS = BLOCKS.register(
            "refractory_bricks",
            () -> new Block(BlockBehaviour.Properties.of()
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.STONE)
                    .requiresCorrectToolForDrops()));

    public static final DeferredBlock<Block> HEATPROOF_CASING = BLOCKS.register("heatproof_casing", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> CUPRONICKEL_COIL = BLOCKS.register("cupronickel_coil", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> KANTHAL_COIL = BLOCKS.register("kanthal_coil", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> NICHROME_COIL = BLOCKS.register("nichrome_coil", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredBlock<Block> LV_CASING = BLOCKS.register("lv_casing", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredBlock<MachineHullBlock> LV_HULL = BLOCKS.register("lv_hull", () -> new MachineHullBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops()));

    public static final DeferredBlock<SingleMachineBlock> LV_BENDER = BLOCKS.register("lv_bender", () ->
            new SingleMachineBlock(machineProperties(), MachineKind.BENDER, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_COMPRESSOR = BLOCKS.register("lv_compressor", () ->
            new SingleMachineBlock(machineProperties(), MachineKind.COMPRESSOR, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_WIREMILL = BLOCKS.register("lv_wiremill", () ->
            new SingleMachineBlock(machineProperties(), MachineKind.WIREMILL, PowerTier.LV));

    public static final DeferredBlock<SingleMachineBlock> LV_ELECTROLYZER = BLOCKS.register("lv_electrolyzer", () -> new SingleMachineBlock(machineProperties(), MachineKind.ELECTROLYZER, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_CHEMICAL_REACTOR = BLOCKS.register("lv_chemical_reactor", () -> new SingleMachineBlock(machineProperties(), MachineKind.CHEMICAL_REACTOR, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_MIXER = BLOCKS.register("lv_mixer", () -> new SingleMachineBlock(machineProperties(), MachineKind.MIXER, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_ALLOY_SMELTER = BLOCKS.register("lv_alloy_smelter", () -> new SingleMachineBlock(machineProperties(), MachineKind.ALLOY_SMELTER, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_ASSEMBLER = BLOCKS.register("lv_assembler", () -> new SingleMachineBlock(machineProperties(), MachineKind.ASSEMBLER, PowerTier.LV));

    public static final DeferredBlock<SingleMachineBlock> LV_ROCK_GENERATOR = BLOCKS.register("lv_rock_generator", () -> new SingleMachineBlock(machineProperties(), MachineKind.ROCK_GENERATOR, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_CRUSHER = BLOCKS.register("lv_crusher", () -> new SingleMachineBlock(machineProperties(), MachineKind.CRUSHER, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_LATHE = BLOCKS.register("lv_lathe", () -> new SingleMachineBlock(machineProperties(), MachineKind.LATHE, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_EXTRUDER = BLOCKS.register("lv_extruder", () -> new SingleMachineBlock(machineProperties(), MachineKind.EXTRUDER, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_EXTRACTOR = BLOCKS.register("lv_extractor", () -> new SingleMachineBlock(machineProperties(), MachineKind.EXTRACTOR, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_FLUID_SOLIDIFIER = BLOCKS.register("lv_fluid_solidifier", () -> new SingleMachineBlock(machineProperties(), MachineKind.FLUID_SOLIDIFIER, PowerTier.LV));
    public static final DeferredBlock<SingleMachineBlock> LV_CIRCUIT_ASSEMBLER = BLOCKS.register("lv_circuit_assembler", () -> new SingleMachineBlock(machineProperties(), MachineKind.CIRCUIT_ASSEMBLER, PowerTier.LV));

    public static final DeferredBlock<MachineControllerBlock> STEAM_FURNACE_CONTROLLER = BLOCKS.register(
            "steam_furnace_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of()
                    .strength(3.5F, 6.0F)
                    .sound(SoundType.METAL), STEAM_FURNACE_ID,
                    ModBlocks::steamFurnaceControllerEntity));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ApiMachineControllerBlockEntity>>
            STEAM_FURNACE_CONTROLLER_ENTITY = BLOCK_ENTITIES.register("steam_furnace_controller",
            ModBlocks::createSteamFurnaceControllerEntityType);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SingleMachineBlockEntity>>
            SINGLE_MACHINE_ENTITY = BLOCK_ENTITIES.register("single_machine", ModBlocks::createSingleMachineEntityType);

    private static BlockEntityType<SingleMachineBlockEntity> createSingleMachineEntityType() {
        return BlockEntityType.Builder.of(
                    (pos, state) -> new SingleMachineBlockEntity(SINGLE_MACHINE_ENTITY.get(), pos, state,
                            ((SingleMachineBlock) state.getBlock()).kind(),
                            ((SingleMachineBlock) state.getBlock()).tier()),
                    java.util.stream.Stream.concat(java.util.stream.Stream.of(LV_BENDER.get(), LV_COMPRESSOR.get(), LV_WIREMILL.get(), LV_ELECTROLYZER.get(), LV_CHEMICAL_REACTOR.get(), LV_MIXER.get(), LV_ALLOY_SMELTER.get(), LV_ASSEMBLER.get(), LV_CRUSHER.get(), LV_ROCK_GENERATOR.get(), LV_LATHE.get(), LV_EXTRUDER.get(), LV_EXTRACTOR.get(), LV_FLUID_SOLIDIFIER.get(), LV_CIRCUIT_ASSEMBLER.get()),java.util.stream.Stream.concat(ModMvMachines.MACHINES.stream().map(m->m.block().get()),java.util.stream.Stream.concat(ModHvMachines.MACHINES.stream().map(m->m.block().get()),ModUpperTiers.MACHINES.stream().map(m->m.block().get())))).toArray(Block[]::new)).build(null);
    }

    private static BlockBehaviour.Properties machineProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F)
                .sound(SoundType.METAL).requiresCorrectToolForDrops().lightLevel(state ->
                        state.getValue(SingleMachineBlock.ACTIVE) ? 7 : 0);
    }

    private static BlockEntityType<ApiMachineControllerBlockEntity> steamFurnaceControllerEntity() {
        return STEAM_FURNACE_CONTROLLER_ENTITY.get();
    }

    private static BlockEntityType<ApiMachineControllerBlockEntity> createSteamFurnaceControllerEntityType() {
        return BlockEntityType.Builder.of(
                (pos, state) -> new ApiMachineControllerBlockEntity(steamFurnaceControllerEntity(), pos, state),
                STEAM_FURNACE_CONTROLLER.get()).build(null);
    }

    public static void machineCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, SINGLE_MACHINE_ENTITY.get(), (be, side) -> be.itemHandler());
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, SINGLE_MACHINE_ENTITY.get(), (be, side) -> be.kind().fluidSlots() > 0 ? be.fluids() : null);
    }
    public static final net.minecraft.resources.ResourceLocation EBF_ID=net.minecraft.resources.ResourceLocation.parse("orionstech:electric_blast_furnace");
    public static final DeferredBlock<MachineControllerBlock> ELECTRIC_BLAST_FURNACE_CONTROLLER=BLOCKS.register("electric_blast_furnace_controller",()->new MachineControllerBlock(BlockBehaviour.Properties.of().strength(3.5F,6F).sound(SoundType.METAL),EBF_ID,()->ModBlocks.EBF_ENTITY.get()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApiMachineControllerBlockEntity>> EBF_ENTITY=BLOCK_ENTITIES.register("electric_blast_furnace_controller",()->BlockEntityType.Builder.of((pos,state)->new ApiMachineControllerBlockEntity(ModBlocks.EBF_ENTITY.get(),pos,state),ELECTRIC_BLAST_FURNACE_CONTROLLER.get()).build(null));
    public static final net.minecraft.resources.ResourceLocation TMC_ID=net.minecraft.resources.ResourceLocation.parse("orionstech:thermobaric_metallurgical_complex");
    public static final DeferredBlock<MachineControllerBlock> TMC_CONTROLLER=BLOCKS.register("thermobaric_metallurgical_complex_controller",()->new MachineControllerBlock(BlockBehaviour.Properties.of().strength(3.5F,6F).sound(SoundType.METAL),TMC_ID,()->ModBlocks.TMC_ENTITY.get()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApiMachineControllerBlockEntity>> TMC_ENTITY=BLOCK_ENTITIES.register("thermobaric_metallurgical_complex_controller",()->BlockEntityType.Builder.of((pos,state)->new ApiMachineControllerBlockEntity(ModBlocks.TMC_ENTITY.get(),pos,state),TMC_CONTROLLER.get()).build(null));
    public static final DeferredBlock<MachineControllerBlock> LARGE_FURNACE_CONTROLLER=BLOCKS.register("large_furnace_controller",()->new MachineControllerBlock(BlockBehaviour.Properties.of().strength(3.5F,6F).sound(SoundType.METAL),dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime.ID,()->ModBlocks.LARGE_FURNACE_ENTITY.get()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApiMachineControllerBlockEntity>> LARGE_FURNACE_ENTITY=BLOCK_ENTITIES.register("large_furnace_controller",()->BlockEntityType.Builder.of((pos,state)->new ApiMachineControllerBlockEntity(ModBlocks.LARGE_FURNACE_ENTITY.get(),pos,state),LARGE_FURNACE_CONTROLLER.get()).build(null));
    private ModBlocks() {
    }
    public static final net.minecraft.resources.ResourceLocation COKE_OVEN_ID = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "coke_oven");
    public static final DeferredBlock<MachineControllerBlock> COKE_OVEN_CONTROLLER = BLOCKS.register("coke_oven_controller", () ->
            new MachineControllerBlock(BlockBehaviour.Properties.of().strength(3.5F,6F).sound(SoundType.STONE), COKE_OVEN_ID, () -> ModBlocks.COKE_OVEN_ENTITY.get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ApiMachineControllerBlockEntity>> COKE_OVEN_ENTITY = BLOCK_ENTITIES.register("coke_oven_controller", () ->
            BlockEntityType.Builder.of((pos,state) -> new ApiMachineControllerBlockEntity(ModBlocks.COKE_OVEN_ENTITY.get(),pos,state), COKE_OVEN_CONTROLLER.get()).build(null));
}










