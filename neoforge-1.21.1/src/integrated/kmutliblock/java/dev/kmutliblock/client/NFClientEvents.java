package dev.kmutliblock.client;

import dev.kmutliblock.Kmutliblock;
import dev.kmutliblock.block.CoilBlock;
import dev.kmutliblock.registry.ApiContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

@SuppressWarnings("removal")
@EventBusSubscriber(modid = Kmutliblock.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NFClientEvents {
    private static final int GLOW = 0xFFE865;
    private static final int GLOW_ALPHA = 128;
    // These connected models must see a formed hatch as its displayed casing on both sides of a seam.
    private static final java.util.Set<String> CAMOUFLAGE_NEIGHBOR_MODELS = java.util.Set.of(
            "observatory", "celestial_control_tower", "optical_sensor", "data_hatch",
            "computing_heat_vent", "data_storage",
            "substation_casing", "substation_controller", "active_transformer", "high_current_safety_casing",
            "laser_distributor", "s7_entities_controller", "basement_universe_expandable_ontologically_oriented_casing",
            "large_gas_turbine_controller", "turbine_casing", "turbine_gearbox_casing",
            "large_combustion_generator_controller", "combustion_casing", "combustion_gearbox_casing", "titanium_air_intake",
            "air_compressor_controller", "pressure_resistant_casing",
            "drone_port_controller", "drone_casing", "drone_beacon",
            "ontological_expander", "ontological_sustainer", "basement_universe_generator", "field_stabilizer",
            "basement_universal_near_absolute_zero_hyperoptical_cooling_unit");

    private NFClientEvents() { }

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        ApiContent.COILS.values().forEach(block -> event.register((state, level, pos, tintIndex) -> {
            if (tintIndex != 0) return 0xFFFFFFFF;
            int base = block.get().tintColor();
            if (!state.getValue(CoilBlock.ACTIVE)) return base;
            int inv = 255 - GLOW_ALPHA;
            return (((base >> 16 & 255) * inv + (GLOW >> 16 & 255) * GLOW_ALPHA) / 255 << 16)
                    | (((base >> 8 & 255) * inv + (GLOW >> 8 & 255) * GLOW_ALPHA) / 255 << 8)
                    | ((base & 255) * inv + (GLOW & 255) * GLOW_ALPHA) / 255;
        }, block.get()));
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        ApiContent.COILS.values().forEach(block -> event.register(
                (stack, tintIndex) -> tintIndex == 0 ? block.get().tintColor() : 0xFFFFFFFF,
                block.get()));
    }

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ApiContent.MACHINE_CONTROLLER_MENU.get(), MachineControllerScreen::new);
        event.register(ApiContent.ITEM_BUS_MENU.get(), ItemBusScreen::new);
        event.register(ApiContent.FLUID_HATCH_MENU.get(), FluidHatchScreen::new);
        event.register(ApiContent.ENERGY_INPUT_HATCH_MENU.get(), EnergyInputHatchScreen::new);
        event.register(ApiContent.PARALLEL_HATCH_MENU.get(), ParallelHatchScreen::new);
    }

    @SubscribeEvent
    public static void registerBlockEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ApiContent.ENERGY_INPUT_HATCH_BLOCK_ENTITY.get(), context -> new dev.oriontech.neoforge.client.LaserPowerRenderer<>());
        event.registerBlockEntityRenderer(ApiContent.ENERGY_OUTPUT_HATCH_BLOCK_ENTITY.get(), context -> new dev.oriontech.neoforge.client.LaserPowerRenderer<>());
        event.registerBlockEntityRenderer(ApiContent.LASER_DISTRIBUTOR_ENTITY.get(), context -> new dev.oriontech.neoforge.client.LaserPowerRenderer<>());
        event.registerBlockEntityRenderer(ApiContent.MACHINE_CONTROLLER_BLOCK_ENTITY.get(), MachineControllerSkinRenderer::new);
    }

    @SubscribeEvent
    public static void modifyHatchModels(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((id, model) -> {
            String path = id.id().getPath();
            if (id.id().getNamespace().equals(Kmutliblock.MOD_ID) && !id.getVariant().equals("inventory")
                    && (path.endsWith("_casing") || path.endsWith("_controller") || CAMOUFLAGE_NEIGHBOR_MODELS.contains(path))) {
                return CasingCamouflageModel.withCamouflagedNeighbors(model);
            }
            boolean hatch = path.endsWith("_rotor_holder") || path.startsWith("item_input_bus_") || path.startsWith("item_output_bus_")
                    || path.startsWith("super_item_input_hatch_") || path.startsWith("super_item_output_hatch_")
                    || path.startsWith("super_fluid_input_hatch_") || path.startsWith("super_fluid_output_hatch_")
                    || path.startsWith("fluid_input_hatch_") || path.startsWith("fluid_output_hatch_")
                    || path.startsWith("energy_input_hatch_") || path.startsWith("energy_output_hatch_")
                    || path.startsWith("laser_input_hatch_") || path.startsWith("laser_output_hatch_")
                    || path.equals("data_access_input_hatch") || path.equals("data_access_output_hatch") || path.equals("snet_hatch")
                    || path.equals("active_crafting_module")
                    || path.equals("heat_hatch") || path.startsWith("pressure_input_hatch_") || path.startsWith("pressure_output_hatch_")
                    || path.startsWith("laser_collector_input_hatch_")
                    || path.startsWith("parallel_hatch_") || path.equals("redstone_control_hatch") || path.equals("configuration_hatch");
            return id.id().getNamespace().equals(Kmutliblock.MOD_ID)
                    && !id.getVariant().equals("inventory") && hatch ? new CasingCamouflageModel(model) : model;
        });
    }
}
