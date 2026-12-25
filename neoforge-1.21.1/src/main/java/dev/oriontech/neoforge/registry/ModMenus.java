package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.grid.EnergyRegulatorMenu;
import dev.oriontech.neoforge.isolator.CausalIsolator;
import dev.oriontech.neoforge.battery.TurboChargerMenu;
import dev.oriontech.neoforge.turbine.RotorHolderMenu;
import dev.oriontech.neoforge.battery.BatteryBufferMenu;
import dev.oriontech.neoforge.menu.SteamFurnaceMenu;
import dev.oriontech.neoforge.menu.SingleMachineMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;
import net.neoforged.neoforge.network.IContainerFactory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.network.IContainerFactory;

/** 기계 전용 GUI 등록부. */
public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, OrionTech.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<CausalIsolator.Menu>> CAUSAL_ISOLATOR =
            MENUS.register(CausalIsolator.ID, () -> new MenuType<>((IContainerFactory<CausalIsolator.Menu>)
                    CausalIsolator.Menu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.redstone.TimerMenu>> TIMER =
            MENUS.register("timer", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.redstone.TimerMenu>)
                    dev.oriontech.neoforge.redstone.TimerMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.redstone.ControlMenu>> REDSTONE_CONTROL =
            MENUS.register("redstone_control", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.redstone.ControlMenu>)
                    dev.oriontech.neoforge.redstone.ControlMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<RotorHolderMenu>> ROTOR_HOLDER = MENUS.register(
            "rotor_holder", () -> new MenuType<>(RotorHolderMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<TurboChargerMenu>> TURBO_CHARGER = MENUS.register(
            "turbo_charger", () -> new MenuType<>(TurboChargerMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<BatteryBufferMenu>> BATTERY_BUFFER = MENUS.register(
            "battery_buffer", () -> new MenuType<>(BatteryBufferMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.trash.TrashMenu>> TRASH_CAN=MENUS.register("trash_can",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.trash.TrashMenu>)dev.oriontech.neoforge.trash.TrashMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.heat.HeatMonitor.Menu>> HEAT_MONITOR =
            MENUS.register("heat_monitor", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.heat.HeatMonitor.Menu>)
                    dev.oriontech.neoforge.heat.HeatMonitor.Menu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.drill.VeinFinderMenu>> VEIN_FINDER=MENUS.register("vein_finder",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.drill.VeinFinderMenu>)dev.oriontech.neoforge.drill.VeinFinderMenu::new,FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<SteamFurnaceMenu>> STEAM_FURNACE = MENUS.register(
            "steam_furnace",
            () -> new MenuType<>((IContainerFactory<SteamFurnaceMenu>) SteamFurnaceMenu::new,
                    FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.me.module.ModuleMenu>> MACHINE_MODULE = MENUS.register(
            "machine_module", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.me.module.ModuleMenu>) dev.oriontech.neoforge.me.module.ModuleMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<SingleMachineMenu>> SINGLE_MACHINE = MENUS.register(
            "single_machine",
            () -> new MenuType<>((IContainerFactory<SingleMachineMenu>) SingleMachineMenu::new,
                    FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.tank.FluidTankMenu>> FLUID_TANK = MENUS.register(
            "fluid_tank", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.tank.FluidTankMenu>)
                    dev.oriontech.neoforge.tank.FluidTankMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.superstorage.SuperTankMenu>> SUPER_TANK = MENUS.register(
            "super_tank", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.superstorage.SuperTankMenu>)
                    dev.oriontech.neoforge.superstorage.SuperTankMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.superstorage.SuperChestMenu>> SUPER_CHEST = MENUS.register(
            "super_chest", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.superstorage.SuperChestMenu>)
                    dev.oriontech.neoforge.superstorage.SuperChestMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.boiler.BoilerMenu>> BOILER = MENUS.register(
            "boiler", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.boiler.BoilerMenu>)
                    dev.oriontech.neoforge.boiler.BoilerMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.generator.GeneratorMenu>> GENERATOR = MENUS.register(
            "generator", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.generator.GeneratorMenu>)
                    dev.oriontech.neoforge.generator.GeneratorMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<dev.oriontech.neoforge.coke.CokeOvenMenu>> COKE_OVEN = MENUS.register("coke_oven", () -> new MenuType<>((IContainerFactory<dev.oriontech.neoforge.coke.CokeOvenMenu>)dev.oriontech.neoforge.coke.CokeOvenMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.largefurnace.LargeFurnaceMenu>> LARGE_FURNACE=MENUS.register("large_furnace",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.largefurnace.LargeFurnaceMenu>)dev.oriontech.neoforge.largefurnace.LargeFurnaceMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.drill.MineralDrillMenu>> MINERAL_DRILL=MENUS.register("mineral_drill",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.drill.MineralDrillMenu>)dev.oriontech.neoforge.drill.MineralDrillMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.ebf.EbfMenu>> EBF=MENUS.register("electric_blast_furnace",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.ebf.EbfMenu>)dev.oriontech.neoforge.ebf.EbfMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.distillation.TowerMenu>> TOWER=MENUS.register("distillation_tower",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.distillation.TowerMenu>)dev.oriontech.neoforge.distillation.TowerMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.drill.FluidDrillMenu>> FLUID_DRILL=MENUS.register("fluid_drill",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.drill.FluidDrillMenu>)dev.oriontech.neoforge.drill.FluidDrillMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.multiblock.RecipeMultiblockMenu>> RECIPE_MULTIBLOCK=MENUS.register("recipe_multiblock",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.multiblock.RecipeMultiblockMenu>)dev.oriontech.neoforge.multiblock.RecipeMultiblockMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.transformer.TransformerMenu>> TRANSFORMER=MENUS.register("transformer",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.transformer.TransformerMenu>)dev.oriontech.neoforge.transformer.TransformerMenu::new,FeatureFlags.DEFAULT_FLAGS));
    private ModMenus() {
    }
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.voidstorage.VoidStorageMenu>> VOID_STORAGE=MENUS.register("void_bubble_storage",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.voidstorage.VoidStorageMenu>)dev.oriontech.neoforge.voidstorage.VoidStorageMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorageMenu>> VOID_FLUID_STORAGE=MENUS.register("void_bubble_fluid_storage",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorageMenu>)dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorageMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.itempipe.RobotArmMenu>> ROBOT_ARM=MENUS.register("pipe_robot_arm",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.itempipe.RobotArmMenu>)dev.oriontech.neoforge.itempipe.RobotArmMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<EnergyRegulatorMenu>> ENERGY_REGULATOR =
            MENUS.register("precision_energy_regulator", () -> new MenuType<>(
                    (IContainerFactory<EnergyRegulatorMenu>)EnergyRegulatorMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.pump.PumpMenu>> PUMP=MENUS.register("pump",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.pump.PumpMenu>)dev.oriontech.neoforge.pump.PumpMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<dev.oriontech.neoforge.logistics.LongDistanceTerminalMenu>> LONG_DISTANCE_TERMINAL = MENUS.register("long_distance_terminal",()->new MenuType<>((IContainerFactory<dev.oriontech.neoforge.logistics.LongDistanceTerminalMenu>)dev.oriontech.neoforge.logistics.LongDistanceTerminalMenu::new,FeatureFlags.DEFAULT_FLAGS));
}




