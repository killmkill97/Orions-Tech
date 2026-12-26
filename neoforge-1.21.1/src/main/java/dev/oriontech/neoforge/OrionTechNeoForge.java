package dev.oriontech.neoforge;

import com.mojang.logging.LogUtils;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModCreativeTabs;
import dev.oriontech.neoforge.registry.ModFluids;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModMenus;
import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTab.TabVisibility;

@Mod(OrionTech.MOD_ID)
public final class OrionTechNeoForge {
    private static final String PLATFORM = "NeoForge / Minecraft 1.21.1";

    public OrionTechNeoForge(IEventBus modEventBus, net.neoforged.fml.ModContainer container) {
        dev.oriontech.neoforge.substation.Substation.register(modEventBus);
        new dev.kmutliblock.Kmutliblock(modEventBus);
        new dev.spacedcore.SpacedCore(modEventBus, container);
        dev.oriontech.neoforge.registry.CasingConnectionPredicate.register();
        dev.oriontech.neoforge.me.MeHatches.initialize(modEventBus);
        dev.oriontech.neoforge.registry.ModS7Core.initialize();
        dev.oriontech.neoforge.voidstorage.VoidStorage.initialize(modEventBus);
        dev.oriontech.neoforge.isolator.CausalIsolator.initialize();
        dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorage.initialize(modEventBus);
        modEventBus.addListener(dev.oriontech.neoforge.superstorage.SuperChestInteractions::register);
        modEventBus.addListener(dev.oriontech.neoforge.tool.MachineRotation::register);
        dev.oriontech.neoforge.rash.SurrealRash.initialize(modEventBus);
        dev.oriontech.neoforge.registry.ModTanks.COMPONENTS.register(modEventBus);
        dev.oriontech.neoforge.registry.ModSuperStorage.COMPONENTS.register(modEventBus);
        dev.oriontech.neoforge.battery.EnergyBatteryItem.COMPONENTS.register(modEventBus);
        modEventBus.addListener(dev.oriontech.neoforge.battery.EnergyBatteryItem::capabilities);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, dev.oriontech.neoforge.material.NoiseSettings.SPEC, "orionstech-noise-client.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, dev.oriontech.neoforge.material.LifeSettings.SPEC, "orionstech-life-client.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, dev.oriontech.neoforge.machine.MachineHazardConfig.SPEC, "orionstech-hazards-server.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, dev.oriontech.neoforge.machine.MachineGuiConfig.SPEC, "orionstech-machines-client.toml");
        dev.oriontech.neoforge.vfx.ModParticles.PARTICLES.register(modEventBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, dev.oriontech.neoforge.vfx.FogConfig.SPEC, "orionstech-utility-fog-client.toml");
        dev.oriontech.neoforge.registry.ModHvParts.initialize();
        dev.oriontech.neoforge.registry.ModMvMachines.initialize(); dev.oriontech.neoforge.registry.ModHvMachines.initialize(); dev.oriontech.neoforge.registry.ModUpperTiers.initialize(); dev.oriontech.neoforge.registry.ModNeodymium.initialize(); dev.oriontech.neoforge.registry.ModAdvancedWires.initialize();
        dev.oriontech.neoforge.registry.ModCircuits.initialize();
        dev.oriontech.neoforge.registry.ModMachineTools.initialize();
        dev.oriontech.neoforge.registry.ModMoltenMetals.initialize();
        dev.oriontech.neoforge.registry.ModMolds.initialize();
        dev.oriontech.neoforge.registry.ModNoiseMaterials.initialize();
        dev.oriontech.neoforge.registry.ModRubberTrees.initialize();
        dev.oriontech.neoforge.registry.ModPipes.initialize();
        dev.oriontech.neoforge.registry.ModItemPipes.initialize();
        dev.oriontech.neoforge.registry.ModTanks.initialize();dev.oriontech.neoforge.registry.ModSuperStorage.initialize();dev.oriontech.neoforge.pump.Pump.initialize();
        dev.oriontech.neoforge.registry.ModBubbles.initialize();
        dev.oriontech.neoforge.registry.ModWormholes.initialize();
        dev.oriontech.neoforge.registry.ModLongDistance.initialize();
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.logistics.LongDistanceNetworkData::chunkLoad);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.logistics.LongDistanceNetworkData::chunkUnload);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.wormhole.WormholeRuntime::tick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.wormhole.WormholeRuntime::chunkLoad);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.wormhole.WormholeRuntime::chunkUnload);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.wormhole.WormholeRuntime::unload);
        dev.oriontech.neoforge.registry.ModBoilers.initialize();
        dev.oriontech.neoforge.trash.TrashCan.initialize();
        modEventBus.addListener(dev.oriontech.neoforge.trash.TrashCan::capabilities);
        modEventBus.addListener(dev.oriontech.neoforge.pipe.PipePortSync::register);
        modEventBus.addListener(dev.oriontech.neoforge.trash.TrashFilterPayload::register);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.trash.TrashCan::interact);
        dev.oriontech.neoforge.registry.ModGenerators.initialize();dev.oriontech.neoforge.registry.ModTransformers.initialize();
        dev.oriontech.neoforge.registry.ModDiodes.initialize();
        dev.oriontech.neoforge.grid.GridController.initialize();
        dev.oriontech.neoforge.grid.OvercurrentFuse.initialize();
        modEventBus.addListener(dev.oriontech.neoforge.grid.OvercurrentFuse::capabilities);
        dev.oriontech.neoforge.registry.ModTurboChargers.initialize();
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModTurboChargers::capabilities);
        dev.oriontech.neoforge.registry.ModBatteryBuffers.initialize();
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModBatteryBuffers::capabilities);
        dev.oriontech.neoforge.registry.ModMetalStorage.initialize();
        dev.oriontech.neoforge.registry.ModFrames.initialize();
        dev.oriontech.neoforge.registry.ModS7Entities.initialize();
        dev.oriontech.neoforge.registry.ModCnc.initialize();
        dev.oriontech.neoforge.pressure.Pressure.initialize();
        dev.oriontech.neoforge.heat.Heat.initialize();
        dev.oriontech.neoforge.optical.OpticalDataCable.initialize();
        dev.oriontech.neoforge.creative.CreativeRegulator.initialize();
        dev.oriontech.neoforge.registry.ModRotors.initialize();
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.AddReloadListenerEvent event) ->
                event.addListener(new dev.oriontech.neoforge.heat.Coolants()));
        dev.oriontech.neoforge.registry.ModAirCompressor.initialize();
        dev.oriontech.neoforge.registry.ModDataBank.initialize();
        dev.oriontech.neoforge.registry.ModLargeGasTurbine.initialize();
        dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.initialize();
        dev.oriontech.neoforge.registry.ModDronePort.initialize();
        dev.oriontech.neoforge.registry.ModSolidCasings.initialize(); dev.oriontech.neoforge.registry.ModLaserPrecisionBlocks.initialize(); dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver.initialize(); dev.oriontech.neoforge.registry.ModVacuumCooler.initialize(); dev.oriontech.neoforge.registry.ModLargeChemicalReactor.initialize();
        dev.oriontech.neoforge.registry.ModLargeElectrolyzer.initialize();
        dev.oriontech.neoforge.registry.ModMetalForming.initialize(); dev.oriontech.neoforge.registry.ModTower.initialize(); dev.oriontech.neoforge.registry.ModPetroleum.initialize();
        dev.oriontech.neoforge.registry.ModMineralDrills.initialize(); dev.oriontech.neoforge.registry.ModFluidDrill.initialize();
        dev.oriontech.neoforge.registry.ModWires.initialize();
        dev.oriontech.neoforge.registry.ModBronzeHatches.initialize();
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModBronzeHatches::capabilities);
        dev.oriontech.neoforge.registry.ModPlanetOres.initialize();
        dev.oriontech.neoforge.registry.ModOres.initialize();dev.oriontech.neoforge.registry.ModSulfurOre.initialize();
        dev.oriontech.neoforge.registry.ModOreProcessing.initialize();dev.oriontech.neoforge.registry.ModOreProcessing.LOOT.register(modEventBus);
        dev.oriontech.neoforge.registry.ModOreProcessing.SERIALIZERS.register(modEventBus);
        dev.oriontech.neoforge.registry.ModGenerators.TYPES.register(modEventBus);
        dev.oriontech.neoforge.registry.ModGenerators.SERIALIZERS.register(modEventBus);
        dev.oriontech.neoforge.registry.ModMolds.SERIALIZERS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.BLOCK_ENTITIES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        modEventBus.addListener(dev.oriontech.neoforge.multiblock.StructureSync::register);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.multiblock.StructureSync::sync);
        modEventBus.addListener(dev.oriontech.neoforge.distillation.TowerSync::register); NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.distillation.TowerSync::sync);
        modEventBus.addListener(dev.oriontech.neoforge.ebf.EbfRecipeSync::register);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.ebf.EbfRecipeSync::sync);
        ModFluids.FLUIDS.register(modEventBus);
        ModFluids.FLUID_TYPES.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::filterGridCreativeContent);
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModTanks::capabilities);modEventBus.addListener(dev.oriontech.neoforge.pump.Pump::capabilities);
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModSuperStorage::capabilities);
        modEventBus.addListener(ModFluids::capabilities);
        modEventBus.addListener(ModBlocks::machineCapabilities);
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModLongDistance::capabilities);
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModBoilers::capabilities);
        modEventBus.addListener(dev.oriontech.neoforge.registry.ModGenerators::capabilities);
        modEventBus.addListener(dev.oriontech.neoforge.redstone.ControlMenu::register);
        modEventBus.addListener(dev.oriontech.neoforge.redstone.TimerMenu::register);
        modEventBus.addListener(dev.oriontech.neoforge.drone.DroneMenu::register);
        modEventBus.addListener(dev.oriontech.neoforge.tank.SelectTankFluidPayload::register);modEventBus.addListener(dev.oriontech.neoforge.menu.FluidClearPayload::register);
        modEventBus.addListener(dev.oriontech.neoforge.suspensor.SuspensorPayload::register);
        modEventBus.addListener(dev.oriontech.neoforge.battery.BatteryPayload::register);
        modEventBus.addListener(dev.oriontech.neoforge.disassembler.DisassemblerPayload::register);
        modEventBus.addListener(dev.oriontech.neoforge.itempipe.SetArmFilterPayload::register);modEventBus.addListener(dev.oriontech.neoforge.filter.FilterPackets::register);
        modEventBus.addListener(dev.oriontech.neoforge.clipboard.ClipboardNotes::register);
        modEventBus.addListener(dev.oriontech.neoforge.drill.VeinFinderSync::register);
        modEventBus.addListener(dev.oriontech.neoforge.databank.DataBankMenu::register);
        modEventBus.addListener(dev.oriontech.neoforge.heat.HeatMonitor::register);
        modEventBus.addListener(dev.oriontech.neoforge.heat.CoolantCatalog::register);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.heat.CoolantCatalog::sync);
        modEventBus.addListener(dev.oriontech.neoforge.creative.RegulatorMenu::register);
        modEventBus.addListener(dev.oriontech.neoforge.grid.EnergyRegulatorMenu::register);
        modEventBus.addListener(dev.oriontech.neoforge.wormhole.WormholeView::register);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.wormhole.WormholePower::neighbor);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.itempipe.ItemPipeBlock::interact);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.itempipe.ItemPipeNetworks::tick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.itempipe.ItemPipeNetworks::chunkLoad);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.itempipe.ItemPipeNetworks::chunkUnload);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.itempipe.ItemPipeNetworks::unload);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.deprogrammer.HostileEntityDeprogrammerRuntime::targetChange);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.deprogrammer.HostileEntityDeprogrammerRuntime::entityTick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.registry.ModTanks::interact);NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.registry.ModSuperStorage::interact);NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.pump.Pump::interact);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.registry.ModBoilers::interact);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.registry.ModGenerators::interact);NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.transformer.TransformerInteractions::interact);
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.ebf.EbfGasRecipes::rebuild);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) ->
                dev.oriontech.neoforge.multiblock.InheritedMachineRecipes.rebuild(e.getServer().getRecipeManager()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent e) -> {
            if (e.getPlayer() == null) dev.oriontech.neoforge.multiblock.InheritedMachineRecipes.rebuild(e.getPlayerList().getServer().getRecipeManager());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.AddReloadListenerEvent event)->{event.addListener(dev.oriontech.neoforge.filter.ChanceMultiblockOutputs.listener());event.addListener(dev.oriontech.neoforge.ebf.EbfData.coilListener());event.addListener(dev.oriontech.neoforge.ebf.EbfData.recipeListener());});
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.recipe.OreCookingRecipes::registerDustRoutes);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,dev.oriontech.neoforge.clipboard.ClipboardItem::interact);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,dev.oriontech.neoforge.tool.ToolInteractions::hammer);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,dev.oriontech.neoforge.hatch.HatchConversions::interact);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.tool.ToolInteractions::drops);
        NeoForge.EVENT_BUS.addListener(this::openSteamFurnaceMenu);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.multiblock.MultiblockCamouflage::tick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.pipe.PipeNetworks::tick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.machine.DustMeltingRules::tick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.pipe.PipeBlock::wrenchInteraction);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.optical.OpticalDataCable::interact);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.pipe.PipeNetworks::chunkLoad);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.pipe.PipeNetworks::chunkUnload);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.pipe.PipeNetworks::unload);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,dev.oriontech.neoforge.bubble.BubbleRuntime::interact);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::entityTick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::playerTick);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::teleport);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::place);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::breakBlock);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::clonePlayer);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::login);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::respawn);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::piston);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::explosion);
        NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.bubble.BubbleRuntime::dimensionChanged);
        if (Boolean.getBoolean("orionstech.verifyFurnace")) {
            NeoForge.EVENT_BUS.addListener(dev.oriontech.neoforge.multiblock.FurnaceVerification::tick);
        }
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            dev.oriontech.neoforge.registry.ModItemPipes.setupArms();
            dev.oriontech.neoforge.registry.ModRubberTrees.commonSetup();
            SteamFurnaceRuntime.register();
            dev.oriontech.neoforge.coke.CokeOvenRuntime.register();
            dev.oriontech.neoforge.ebf.EbfRuntime.register(); dev.oriontech.neoforge.distillation.TowerRuntime.register();
            dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime.register();
            dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime.register();
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(dev.oriontech.neoforge.registry.ModS7Entities.ID,
                    () -> dev.oriontech.neoforge.registry.ModS7Entities.ITEM.get().getDefaultInstance());
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(dev.oriontech.neoforge.registry.ModCnc.ID,
                    () -> dev.oriontech.neoforge.registry.ModCnc.ITEM.get().getDefaultInstance());
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(dev.oriontech.neoforge.registry.ModAirCompressor.ID,
                    () -> dev.oriontech.neoforge.registry.ModAirCompressor.ITEM.get().getDefaultInstance());
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(dev.oriontech.neoforge.registry.ModDataBank.ID,
                    () -> dev.oriontech.neoforge.registry.ModDataBank.ITEM.get().getDefaultInstance());
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID,
                    () -> dev.oriontech.neoforge.registry.ModLargeGasTurbine.ITEM.get().getDefaultInstance());
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ID,
                    () -> dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ITEM.get().getDefaultInstance());
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(dev.oriontech.neoforge.registry.ModDronePort.ID,
                    () -> dev.oriontech.neoforge.registry.ModDronePort.ITEM.get().getDefaultInstance());
            dev.oriontech.neoforge.vacuum.VacuumCoolerRuntime.register();
            dev.oriontech.neoforge.registry.ModLargeChemicalReactor.registerRuntime();
            dev.oriontech.neoforge.registry.ModLargeElectrolyzer.registerRuntime();
            dev.oriontech.neoforge.registry.ModMetalForming.registerRuntime();
            dev.oriontech.neoforge.drill.MineralDrillRuntime.register(); dev.oriontech.neoforge.drill.FluidDrillRuntime.register();
            // 코일은 GE 기본 프로필에서 이미 등록되었다. CoilTier의 지연 초기화가
            // 아래의 전압 이름 변경 뒤에 일어나면 kanthal/nichrome이 목록에서 빠진다.
            dev.kmutliblock.coil.CoilTier.orderedIds();
            dev.gridengineering.energy.VoltageTiers.installProfile(
                    ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "power_tiers"), 10_000,
                    java.util.List.of(new dev.gridengineering.energy.VoltageTiers.TierDefinition("LV", 32),
                            new dev.gridengineering.energy.VoltageTiers.TierDefinition("MV", 128),
                            new dev.gridengineering.energy.VoltageTiers.TierDefinition("HV", 512),
                            new dev.gridengineering.energy.VoltageTiers.TierDefinition("EV", 2_048),
                            new dev.gridengineering.energy.VoltageTiers.TierDefinition("IV", 8_192),
                            new dev.gridengineering.energy.VoltageTiers.TierDefinition("LuV", 32_768)));
        });
        LogUtils.getLogger().info(OrionTech.initializationMessage(PLATFORM));
    }

    private void openSteamFurnaceMenu(PlayerInteractEvent.RightClickBlock event) {
        var clickedState = event.getLevel().getBlockState(event.getPos());
        if (clickedState.getBlock() instanceof dev.oriontech.neoforge.substation.block.SubstationControllerBlock) {
            if (!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
                event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (event.getEntity() instanceof ServerPlayer player
                    && event.getLevel().getBlockEntity(event.getPos()) instanceof dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity controller) {
                player.openMenu(controller);
            }
            return;
        }
        boolean precisionEngraver = clickedState.is(dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver.BLOCK.get());
        boolean vacuumCooler = clickedState.is(dev.oriontech.neoforge.registry.ModVacuumCooler.BLOCK.get());
        boolean chemicalReactor = clickedState.is(dev.oriontech.neoforge.registry.ModLargeChemicalReactor.BLOCK.get());
        if (precisionEngraver || vacuumCooler || chemicalReactor
                || clickedState.is(dev.oriontech.neoforge.registry.ModLargeElectrolyzer.BLOCK.get())
                || clickedState.is(dev.oriontech.neoforge.registry.ModMetalForming.BLOCK.get())) {
            if (!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
                event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (!event.getLevel().isClientSide && event.getEntity() instanceof ServerPlayer player
                    && event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller) {
                controller.refreshStructure((net.minecraft.server.level.ServerLevel) event.getLevel());
                player.openMenu(new SimpleMenuProvider(
                                (id, inventory, openPlayer) -> new dev.oriontech.neoforge.multiblock.RecipeMultiblockMenu(
                                        id, inventory, event.getPos(), controller.targetDefinitionId()), clickedState.getBlock().getName()),
                        buffer -> { buffer.writeBlockPos(event.getPos()); buffer.writeResourceLocation(controller.targetDefinitionId()); });
            }
            return;
        }
        if(event.getLevel().getBlockState(event.getPos()).is(dev.oriontech.neoforge.registry.ModFluidDrill.BLOCK.get())){
            if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
            event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
            if(!event.getLevel().isClientSide&&event.getEntity() instanceof ServerPlayer player&&event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller){
                controller.refreshStructure((net.minecraft.server.level.ServerLevel)event.getLevel());
                player.openMenu(new SimpleMenuProvider((id,inventory,p)->new dev.oriontech.neoforge.drill.FluidDrillMenu(id,inventory,event.getPos()),event.getLevel().getBlockState(event.getPos()).getBlock().getName()),buffer->buffer.writeBlockPos(event.getPos()));
            }return;
        }
        if(dev.oriontech.neoforge.registry.ModMineralDrills.DRILLS.stream().anyMatch(d->event.getLevel().getBlockState(event.getPos()).is(d.block().get()))){
            if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
            event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
            if(!event.getLevel().isClientSide&&event.getEntity() instanceof ServerPlayer player&&event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller){
                controller.refreshStructure((net.minecraft.server.level.ServerLevel)event.getLevel());
                player.openMenu(new SimpleMenuProvider((id,inventory,p)->new dev.oriontech.neoforge.drill.MineralDrillMenu(id,inventory,event.getPos()),event.getLevel().getBlockState(event.getPos()).getBlock().getName()),buffer->buffer.writeBlockPos(event.getPos()));
            }return;
        }
        if(event.getLevel().getBlockState(event.getPos()).is(ModBlocks.LARGE_FURNACE_CONTROLLER.get())){
            if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
            event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
            if(!event.getLevel().isClientSide&&event.getEntity() instanceof ServerPlayer player&&event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller){
                controller.refreshStructure((net.minecraft.server.level.ServerLevel)event.getLevel());
                player.openMenu(new SimpleMenuProvider((id,inventory,p)->new dev.oriontech.neoforge.largefurnace.LargeFurnaceMenu(id,inventory,event.getPos()),Component.translatable("block.orionstech.large_furnace_controller")),buffer->buffer.writeBlockPos(event.getPos()));
            }return;
        }
        if(event.getLevel().getBlockState(event.getPos()).is(dev.oriontech.neoforge.registry.ModTower.BLOCK.get())){
            if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
            event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
            if(!event.getLevel().isClientSide&&event.getEntity() instanceof ServerPlayer player&&event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller){
                controller.refreshStructure((net.minecraft.server.level.ServerLevel)event.getLevel());
                player.openMenu(new SimpleMenuProvider((id,inventory,p)->new dev.oriontech.neoforge.distillation.TowerMenu(id,inventory,event.getPos()),Component.translatable("block.orionstech.distillation_tower_controller")),buffer->buffer.writeBlockPos(event.getPos()));
            }return;
        }
        if(event.getLevel().getBlockState(event.getPos()).is(ModBlocks.ELECTRIC_BLAST_FURNACE_CONTROLLER.get())
                || event.getLevel().getBlockState(event.getPos()).is(ModBlocks.TMC_CONTROLLER.get())){
            if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
            event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
            if(!event.getLevel().isClientSide&&event.getEntity() instanceof ServerPlayer player&&event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller){
                controller.refreshStructure((net.minecraft.server.level.ServerLevel)event.getLevel());
                player.openMenu(new SimpleMenuProvider((id,inventory,p)->new dev.oriontech.neoforge.ebf.EbfMenu(id,inventory,event.getPos()),controller.getBlockState().getBlock().getName()),buffer->buffer.writeBlockPos(event.getPos()));
            }return;
        }
        if(event.getLevel().getBlockState(event.getPos()).is(ModBlocks.COKE_OVEN_CONTROLLER.get())){
            if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
            event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
            if(!event.getLevel().isClientSide&&event.getEntity() instanceof ServerPlayer player&&event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller){
                controller.refreshStructure((net.minecraft.server.level.ServerLevel)event.getLevel());
                player.openMenu(new SimpleMenuProvider((id,inventory,p)->new dev.oriontech.neoforge.coke.CokeOvenMenu(id,inventory,event.getPos()),Component.translatable("block.orionstech.coke_oven_controller")),buffer->buffer.writeBlockPos(event.getPos()));
            }return;
        }
        if (event.getLevel().getBlockState(event.getPos()).getBlock() instanceof SingleMachineBlock
                && event.getLevel().getBlockEntity(event.getPos()) instanceof SingleMachineBlockEntity machine) {
            if(dev.oriontech.neoforge.me.module.ModuleAttachment.interact(event,machine)) return;
            if (!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
                event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (!event.getLevel().isClientSide && event.getEntity() instanceof ServerPlayer player) {
                player.openMenu(machine, buffer -> {
                    buffer.writeBlockPos(event.getPos());
                    buffer.writeEnum(machine.kind());
                });
            }
            return;
        }
        if (event.getLevel().getBlockState(event.getPos()).is(ModBlocks.STEAM_FURNACE_CONTROLLER.get())) {
            if (!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
                // 이벤트를 취소하면 아이템 useOn까지 막힌다. 기본 블록 GUI만 막는다.
                event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (!event.getLevel().isClientSide && event.getEntity() instanceof ServerPlayer player
                    && event.getLevel().getBlockEntity(event.getPos()) instanceof ApiMachineControllerBlockEntity controller) {
                controller.refreshStructure((net.minecraft.server.level.ServerLevel) event.getLevel());
                player.openMenu(new SimpleMenuProvider(
                        (containerId, inventory, openPlayer) -> new dev.oriontech.neoforge.menu.SteamFurnaceMenu(
                                containerId, inventory, event.getPos(), controller),
                        Component.translatable("container.orionstech.steam_furnace")),
                        (RegistryFriendlyByteBuf buffer) -> buffer.writeBlockPos(event.getPos()));
            }
            return;
        }

        if (!event.getLevel().isClientSide && event.getEntity() instanceof ServerPlayer player
                && event.getLevel().getBlockEntity(event.getPos()) instanceof FluidHatchBlockEntity hatch
                && hatch.role() == PartRole.FLUID_INPUT
                && player.getItemInHand(event.getHand()).is(ModItems.STEAM_BUCKET.get())) {
            FluidStack steam = new FluidStack(ModFluids.STEAM.get(), 1000);
            if (hatch.fillFluid(steam, false) == 1000) {
                hatch.fillFluid(steam, true);
                if (!player.getAbilities().instabuild) {
                    player.setItemInHand(event.getHand(), new ItemStack(Items.BUCKET));
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        }
    }

    /** GE 항목은 등록 상태를 유지하면서 허용한 전선과 공구만 크리에이티브 목록에 남긴다. */
    private void filterGridCreativeContent(BuildCreativeModeTabContentsEvent event) {
        filterEntries(event, event.getParentEntries(), TabVisibility.PARENT_TAB_ONLY);
        filterEntries(event, event.getSearchEntries(), TabVisibility.SEARCH_TAB_ONLY);
    }

    private static void filterEntries(BuildCreativeModeTabContentsEvent event,
                                      java.util.Collection<ItemStack> entries,
                                      TabVisibility visibility) {
        for (ItemStack stack : java.util.List.copyOf(entries)) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (id.getNamespace().equals("gridengineering") && !isAllowedGridItem(id.getPath())) {
                event.remove(stack, visibility);
            }
        }
    }

    public static boolean isAllowedGridItem(String path) {
        if (path.endsWith("wire_cutter") || path.equals("network_monitor") || path.equals("test_battery")) return true;
        return path.matches("(?:coated_)?(?:copper|tin|iron|nickel|gold|steel|electrum)_wire(?:_\\d+mm)?");
    }

    private void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(OrionTech.MOD_ID)
                .then(dev.oriontech.neoforge.drill.MineralChunkCommand.command()).then(dev.oriontech.neoforge.drill.FluidChunkCommand.command())
                .then(dev.oriontech.neoforge.bubble.BubbleRuntime.commands())
                .executes(context -> {
                    context.getSource().sendSuccess(
                            () -> Component.translatable("command.orionstech.info", PLATFORM), false);
                    return 1;
                }));
        event.getDispatcher().register(Commands.literal("ot").then(dev.oriontech.neoforge.drill.MineralChunkCommand.command()).then(dev.oriontech.neoforge.drill.FluidChunkCommand.command()));
    }
}




















