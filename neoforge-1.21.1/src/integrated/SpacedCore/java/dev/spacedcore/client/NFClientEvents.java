package dev.spacedcore.client;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.block.RocketFuelTankBlock;
import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.OrbitDimensions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.GrassColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

@EventBusSubscriber(modid = SpacedCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NFClientEvents {
    private static final int GE_COPPER_WIRE_TINT = 0xC87533;
    private static final int TITANIUM_WIRE_TINT = 0x9BAED0;

    private NFClientEvents() { }

    @SubscribeEvent
    public static void registerPlanetShader(net.neoforged.neoforge.client.event.RegisterShadersEvent event)
            throws java.io.IOException {
        PlanetRenderer.register(event);
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "space_suit_oxygen"), SpaceSuitHud::render);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "space_travel"), SpaceTravelHud::render);
    }

    private static final int CREATIVE_ROCKET_TINT = 0xFFB16AFF;

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> CREATIVE_ROCKET_TINT,
                NFContent.CREATIVE_ROCKET_ENGINE_ITEM.get(), NFContent.CREATIVE_ROCKET_FUEL_TANK_ITEM.get());
        event.register((stack, tintIndex) -> NFMaterial.TITANIUM_STEEL.color(), NFContent.SPACE_STRUCTURE_BLOCK_ITEM.get());
        NFContent.materialItems().forEach(item -> event.register(
                (stack, tintIndex) -> tintIndex == 0 ? item.get().material().color() : 0xFFFFFFFF,
                item.get()
        ));
        event.register((stack, tintIndex) -> GE_COPPER_WIRE_TINT, NFContent.COPPER_WIRE_ITEM.get());
        event.register((stack, tintIndex) -> TITANIUM_WIRE_TINT, NFContent.TITANIUM_WIRE_ITEM.get());
        event.register((stack, tintIndex) -> tintIndex == 0 ? GrassColor.get(0.5D, 1.0D) : 0xFFFFFFFF, NFContent.MARS_GRASS_ITEM.get());
        NFContent.oreBlocks().forEach(block -> event.register(
                (stack, tintIndex) -> tintIndex == 0 ? block.get().material().color() : 0xFFFFFFFF,
                block.get().asItem()
        ));
    }

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        var colors = event.getBlockColors();
        event.register((state, level, pos, tintIndex) -> {
            int base = state.is(NFContent.CREATIVE_ROCKET_FUEL_TANK.get()) ? CREATIVE_ROCKET_TINT : -1;
            if (level == null || pos == null) return base;
            var displayed = RocketFuelTankBlock.appearance(level, pos, state);
            return displayed.is(state.getBlock()) ? base : colors.getColor(displayed, level, pos, tintIndex);
        }, NFContent.ROCKET_FUEL_TANK.get(), NFContent.ROCKET_OXIDIZER_TANK.get(), NFContent.CREATIVE_ROCKET_FUEL_TANK.get());
        event.register((state, level, pos, tint) -> CREATIVE_ROCKET_TINT, NFContent.CREATIVE_ROCKET_ENGINE.get());
        event.register((state, level, pos, tintIndex) -> NFMaterial.TITANIUM_STEEL.color(), NFContent.SPACE_STRUCTURE_BLOCK.get());
        event.register(
                (state, level, pos, tintIndex) -> tintIndex == 0
                        ? level != null && pos != null ? BiomeColors.getAverageGrassColor(level, pos) : GrassColor.get(0.5D, 1.0D)
                        : 0xFFFFFFFF,
                NFContent.MARS_GRASS.get()
        );
        // Match Grid Engineering's copper wire tint exactly (WireMaterial.COPPER).
        event.register((state, level, pos, tintIndex) -> GE_COPPER_WIRE_TINT, NFContent.COPPER_WIRE.get());
        event.register((state, level, pos, tintIndex) -> TITANIUM_WIRE_TINT, NFContent.TITANIUM_WIRE.get());
        event.register(
                (state, level, pos, tintIndex) -> tintIndex == 0 ? NFContent.FLUID_PIPE_TITANIUM.get().tintColor() : 0xFFFFFFFF,
                NFContent.FLUID_PIPE_TITANIUM.get()
        );
        NFContent.oreBlocks().forEach(block -> event.register(
                (state, level, pos, tintIndex) -> tintIndex == 0 ? block.get().material().color() : 0xFFFFFFFF,
                block.get()
        ));
    }

    @SubscribeEvent
    public static void registerTankModels(ModelEvent.ModifyBakingResult event) {
        var tank = NFContent.ROCKET_FUEL_TANK.getId();
        event.getModels().replaceAll((id, model) -> (id.id().equals(tank) || id.id().equals(NFContent.ROCKET_OXIDIZER_TANK.getId()) || id.id().equals(NFContent.CREATIVE_ROCKET_FUEL_TANK.getId()))
                && id.getVariant().contains("camo=true")
                ? new RocketFuelTankModel(model) : model);
    }

    @SubscribeEvent
    public static void registerDimensionSpecialEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(SpaceTravelEffects.ID, new SpaceTravelEffects());
        event.register(OrbitDimensions.EFFECTS, new SpaceTravelEffects());
        event.register(MoonEffects.ID, MoonEffects.INSTANCE);
        event.register(MarsEffects.ID, MarsEffects.INSTANCE);
    }

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(NFContent.ITEM_BUS_MENU.get(), ItemBusScreen::new);
        event.register(NFContent.FLUID_HATCH_MENU.get(), FluidHatchScreen::new);
        event.register(NFContent.FLUID_TANK_MENU.get(), FluidTankScreen::new);
        event.register(NFContent.CREATIVE_FLUID_TANK_MENU.get(), CreativeFluidTankScreen::new);
        event.register(NFContent.ENERGY_INPUT_HATCH_MENU.get(), EnergyInputHatchScreen::new);
        event.register(NFContent.OBSERVATORY_MENU.get(), ObservatoryScreen::new);
        event.register(NFContent.ROCKET_FACILITY_MENU.get(), RocketFacilityScreen::new);
        event.register(NFContent.ROCKET_FLUID_LOADER_MENU.get(), RocketFluidLoaderScreen::new);
        event.register(NFContent.MISSION_MENU.get(), MissionScreen::new);
        event.register(NFContent.ROCKET_MENU.get(), RocketScreen::new);
        event.register(NFContent.ROCKET_ITEM_LOADER_MENU.get(), RocketItemLoaderScreen::new);
        event.register(NFContent.RECIPE_WORKBENCH_MENU.get(), RecipeWorkbenchScreen::new);
    }

    @SubscribeEvent
    public static void registerParticleProviders(RegisterParticleProvidersEvent event) { }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(NFContent.ROCKET_ENTITY.get(), RocketRenderer::new);
        event.registerEntityRenderer(NFContent.CELESTIAL_BODY.get(), CelestialBodyRenderer::new);
        event.registerBlockEntityRenderer(NFContent.FLUID_TANK_BLOCK_ENTITY.get(), FluidTankRenderer::new);
        event.registerBlockEntityRenderer(NFContent.CREATIVE_FLUID_TANK_BLOCK_ENTITY.get(), CreativeFluidTankRenderer::new);
        event.registerBlockEntityRenderer(NFContent.ROCKET_FUEL_TANK_BLOCK_ENTITY.get(), RocketFuelTankRenderer::new);
    }
}
