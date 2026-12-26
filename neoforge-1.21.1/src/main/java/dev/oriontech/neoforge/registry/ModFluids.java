package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.fluid.StoredLiquidBucketItem;
import dev.spacedcore.item.GasBucketItem;
import dev.spacedcore.fluid.NFGasFluid;
import dev.spacedcore.fluid.NFGasFluidType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 증기 용광로에 사용하는 Spaced Core 가스 방식 증기 유체. */
public final class ModFluids {
    public static final net.minecraft.resources.ResourceLocation STORED_FLUID_TEXTURE =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "block/fluid/fluid1");

    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, OrionTech.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, OrionTech.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> STEAM_TYPE = FLUID_TYPES.register("steam",
            () -> new NFGasFluidType(FluidType.Properties.create()
                    .density(1000)
                    .viscosity(1000)
                    .temperature(373), 0xFFB9DCE8));

    public static final DeferredHolder<Fluid, NFGasFluid> STEAM = FLUIDS.register("steam",
            () -> new NFGasFluid(STEAM_TYPE, () -> ModItems.STEAM_BUCKET.get()));

    public static final DeferredHolder<FluidType, FluidType> OXYGEN_TYPE = FLUID_TYPES.register("oxygen", () -> new NFGasFluidType(FluidType.Properties.create().temperature(293).density(-1).viscosity(100), 0xFFA0CDE8));
    public static final DeferredHolder<Fluid, NFGasFluid> OXYGEN = FLUIDS.register("oxygen", () -> new NFGasFluid(OXYGEN_TYPE, () -> ModItems.OXYGEN_BUCKET.get()));
    public static final DeferredHolder<FluidType, FluidType> NITROGEN_TYPE = FLUID_TYPES.register("nitrogen", () -> new NFGasFluidType(FluidType.Properties.create().temperature(293).density(-1).viscosity(100), 0xFFDDEAF0));
    public static final DeferredHolder<Fluid, NFGasFluid> NITROGEN = FLUIDS.register("nitrogen", () -> new NFGasFluid(NITROGEN_TYPE, () -> ModItems.NITROGEN_BUCKET.get()));
    public static final DeferredHolder<FluidType, FluidType> HYDROGEN_TYPE = FLUID_TYPES.register("hydrogen", () -> new NFGasFluidType(FluidType.Properties.create().temperature(293).density(-1).viscosity(100), 0xFFE7EDF0));
    public static final DeferredHolder<Fluid, NFGasFluid> HYDROGEN = FLUIDS.register("hydrogen", () -> new NFGasFluid(HYDROGEN_TYPE, () -> ModItems.HYDROGEN_BUCKET.get()));
    public static final DeferredHolder<FluidType, FluidType> XENON_TYPE = FLUID_TYPES.register("xenon", () -> new NFGasFluidType(FluidType.Properties.create().temperature(293).density(-1).viscosity(100), 0xFF9DDCFF));
    public static final DeferredHolder<Fluid, NFGasFluid> XENON = FLUIDS.register("xenon", () -> new NFGasFluid(XENON_TYPE, () -> ModItems.XENON_BUCKET.get()));
    public static final DeferredHolder<FluidType, FluidType> ARGON_TYPE = FLUID_TYPES.register("argon", () -> new NFGasFluidType(FluidType.Properties.create().temperature(293).density(-1).viscosity(100), 0xFFE6E8EF));
    public static final DeferredHolder<FluidType, FluidType> CHLORINE_TYPE = FLUID_TYPES.register("chlorine", () -> new NFGasFluidType(FluidType.Properties.create().temperature(293).density(-1).viscosity(100), 0xFFB5FF66));
    public static final DeferredHolder<Fluid, NFGasFluid> ARGON = FLUIDS.register("argon", () -> new NFGasFluid(ARGON_TYPE, () -> ModItems.ARGON_BUCKET.get()));
    public static final DeferredHolder<Fluid, NFGasFluid> CHLORINE = FLUIDS.register("chlorine", () -> new NFGasFluid(CHLORINE_TYPE, () -> ModItems.CHLORINE_BUCKET.get()));
    public static final DeferredHolder<FluidType, FluidType> LIQUID_RUBBER_TYPE = FLUID_TYPES.register("liquid_rubber", () -> new FluidType(FluidType.Properties.create().temperature(293).density(1100).viscosity(3000)) {});
    public static final DeferredHolder<Fluid, dev.oriontech.neoforge.fluid.StoredLiquid> LIQUID_RUBBER = FLUIDS.register("liquid_rubber", () -> new dev.oriontech.neoforge.fluid.StoredLiquid(LIQUID_RUBBER_TYPE, () -> ModItems.LIQUID_RUBBER_BUCKET.get()));
    public static final DeferredHolder<FluidType, FluidType> LIQUID_GLASS_TYPE = FLUID_TYPES.register("liquid_glass", () -> new FluidType(FluidType.Properties.create().temperature(1673).density(2500).viscosity(6000)) {});
    public static final DeferredHolder<Fluid, dev.oriontech.neoforge.fluid.StoredLiquid> LIQUID_GLASS = FLUIDS.register("liquid_glass", () -> new dev.oriontech.neoforge.fluid.StoredLiquid(LIQUID_GLASS_TYPE, () -> ModItems.LIQUID_GLASS_BUCKET.get()));
    public static final DeferredHolder<FluidType, FluidType> LIQUID_AIR_TYPE = FLUID_TYPES.register("liquid_air", () -> new FluidType(FluidType.Properties.create().temperature(80).density(870).viscosity(1000)) {});
    public static final DeferredHolder<Fluid, dev.oriontech.neoforge.fluid.StoredLiquid> LIQUID_AIR = FLUIDS.register("liquid_air", () -> new dev.oriontech.neoforge.fluid.StoredLiquid(LIQUID_AIR_TYPE, () -> ModItems.LIQUID_AIR_BUCKET.get()));
    private ModFluids() {
    }
    public static final DeferredHolder<FluidType, FluidType> CREOSOTE_TYPE = FLUID_TYPES.register("creosote", () ->
            new FluidType(FluidType.Properties.create().temperature(293).density(1100).viscosity(3000)) {});
    public static final DeferredHolder<Fluid, dev.oriontech.neoforge.fluid.StoredLiquid> CREOSOTE = FLUIDS.register("creosote", () ->
            new dev.oriontech.neoforge.fluid.StoredLiquid(CREOSOTE_TYPE, () -> ModItems.CREOSOTE_BUCKET.get()));

    /** Only a full, matching bucket may be replaced by an empty bucket during transfer. */
    public static Fluid bucketFluid(ItemStack stack) {
        if (!(stack.getItem() instanceof BucketItem)) return Fluids.EMPTY;
        return FluidUtil.getFluidContained(stack)
                .filter(fluid -> fluid.getAmount() == FluidType.BUCKET_VOLUME && stack.is(fluid.getFluid().getBucket()))
                .map(FluidStack::getFluid).orElse(Fluids.EMPTY);
    }

    public static void capabilities(RegisterCapabilitiesEvent event) {
        // NeoForge only supplies the default wrapper for the exact BucketItem class.
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof GasBucketItem || item instanceof StoredLiquidBucketItem) {
                event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new FluidBucketWrapper(stack), item);
            }
        }
    }
}



