package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.pipe.*;
import dev.oriontech.neoforge.grid.PrecisionEnergyRegulator;
import dev.oriontech.neoforge.pipe.PipeBlock;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.*;
import java.util.*;

/** 재질 목록에 추가하면 세 가지 크기를 동일한 등록 경로에서 생성한다. */
public final class ModPipes {
    public static final List<PipeMaterial> MATERIALS = List.of(PipeMaterial.BRONZE, PipeMaterial.IRON,
            PipeMaterial.POLYETHYLENE, PipeMaterial.POLYPROPYLENE, PipeMaterial.STEEL, PipeMaterial.STAINLESS_STEEL, PipeMaterial.ALUMINUM,
            PipeMaterial.TITANIUM, PipeMaterial.TUNGSTEN_STEEL, PipeMaterial.TUNGSTEN, PipeMaterial.OSMIRIDIUM);
    public static final List<DeferredBlock<PipeBlock>> BLOCKS = new ArrayList<>();
    public static final List<DeferredItem<Item>> ITEMS = new ArrayList<>();
    static {
        for (PipeMaterial material : MATERIALS) for (PipeSize size : PipeSize.values()) {
            String id = material.id() + "_" + size.id + "_fluid_pipe";
            var block = ModBlocks.BLOCKS.register(id, () -> new PipeBlock(BlockBehaviour.Properties.of()
                    .strength(1.5F, 4F).sound(SoundType.METAL).noOcclusion(), material, size));
            BLOCKS.add(block);
            ITEMS.add(ModItems.ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties())));
        }
    }
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipeBlockEntity>> PIPE_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("fluid_pipe_pump", () -> BlockEntityType.Builder.of(
                    PipeBlockEntity::new, BLOCKS.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    public static final DeferredBlock<PrecisionValve> VALVE =
            ModBlocks.BLOCKS.register("precision_fluid_valve", () -> new PrecisionValve(false));
    public static final DeferredItem<BlockItem> VALVE_ITEM = ModItems.ITEMS.registerSimpleBlockItem(VALVE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PrecisionValve.ValveEntity>> VALVE_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("precision_fluid_valve", () -> BlockEntityType.Builder.of(
                    PrecisionValve.ValveEntity::new, VALVE.get()).build(null));
    public static final DeferredBlock<PrecisionValve> ITEM_VALVE =
            ModBlocks.BLOCKS.register("precision_item_valve", () -> new PrecisionValve(true));
    public static final DeferredItem<BlockItem> ITEM_VALVE_ITEM = ModItems.ITEMS.registerSimpleBlockItem(ITEM_VALVE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PrecisionValve.ValveEntity>> ITEM_VALVE_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("precision_item_valve", () -> BlockEntityType.Builder.of(
                    PrecisionValve.ValveEntity::new, ITEM_VALVE.get()).build(null));
    public static final DeferredBlock<PrecisionEnergyRegulator> ENERGY_REGULATOR =
            ModBlocks.BLOCKS.register("precision_energy_regulator", PrecisionEnergyRegulator::new);
    public static final DeferredItem<BlockItem> ENERGY_REGULATOR_ITEM = ModItems.ITEMS.registerSimpleBlockItem(ENERGY_REGULATOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PrecisionEnergyRegulator.Unit>> ENERGY_REGULATOR_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("precision_energy_regulator", () -> BlockEntityType.Builder.of(
                    PrecisionEnergyRegulator.Unit::new, ENERGY_REGULATOR.get()).build(null));
    public static final List<DeferredItem<Item>> PUMPS = Arrays.stream(dev.oriontech.neoforge.machine.PowerTier.values())
            .map(tier -> ModItems.ITEMS.registerSimpleItem(tier.name().toLowerCase(Locale.ROOT)+"_pump")).toList();
    public static int pumpTier(ItemStack stack) {
        for (int i=0;i<PUMPS.size();i++) if (stack.is(PUMPS.get(i).get())) return i;
        return -1;
    }
    public static void initialize() {}
    private ModPipes() {}
}
