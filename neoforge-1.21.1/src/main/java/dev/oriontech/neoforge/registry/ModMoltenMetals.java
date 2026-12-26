package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.fluid.StoredLiquid;
import dev.oriontech.neoforge.fluid.StoredLiquidBucketItem;
import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.*;
import net.minecraft.world.level.material.Fluid;
import java.util.List;

/** 온도는 섭씨로 정의하며 저장용 유체만 등록한다. 합금/특수 금속은 임시 게임 수치다. */
public final class ModMoltenMetals {
    public record Metal(String id,int tint,int celsius,DeferredHolder<FluidType,FluidType> type,
                        DeferredHolder<Fluid,StoredLiquid> fluid,DeferredItem<Item> bucket) {}
    public static final List<Metal> METALS=List.of(
        register("titanium",MetalTints.TITANIUM,1668),register("tungsten_steel",MetalTints.TUNGSTEN_STEEL,3500),register("tungsten",MetalTints.TUNGSTEN,3422),register("kanthal",MetalTints.KANTHAL,1500),register("graphene",MetalTints.GRAPHENE,3800),register("stainless_steel",MetalTints.STAINLESS_STEEL,1450),register("electrum",MetalTints.ELECTRUM,1000),register("computronium",MetalTints.COMPUTRONIUM,1800),register("tin",MetalTints.TIN,232),register("brass",MetalTints.BRASS,930),
        register("bronze",MetalTints.BRONZE,950),register("steel",MetalTints.STEEL,1500),
        register("iron",MetalTints.IRON,1538),register("gold",0xFFF2CC35,1064),register("copper",0xFFD47A45,1085),
        register("cupronickel",MetalTints.CUPRONICKEL,1170),register("invar",MetalTints.INVAR,1425),
        register("nickel",MetalTints.NICKEL,1455),register("silver",MetalTints.SILVER,962),
        register("zinc",MetalTints.ZINC,420),register("aluminum",MetalTints.ALUMINUM,660),register("lead",MetalTints.LEAD,327),register("solder_alloy",MetalTints.SOLDER_ALLOY,183),
        register("q_ball",MetalTints.Q_BALL,2500),register("magmatter",0xFFFFFFFF,6000),register("molybdenum",MetalTints.MOLYBDENUM,2623),register("lithium",MetalTints.LITHIUM,181),
        register("osmiridium",MetalTints.OSMIRIDIUM,2500),
        register("niobium",MetalTints.NIOBIUM,2500),
        register("niobium_titanium",MetalTints.NIOBIUM_TITANIUM,1700),
        register("rhodium",MetalTints.RHODIUM,1964),
        register("platinum",MetalTints.PLATINUM,1768),
        register("palladium",MetalTints.PALLADIUM,1555),
        register("gallium",MetalTints.GALLIUM,30),
        register("rhodium_platinum",MetalTints.RHODIUM_PLATINUM,1850),
        register("battery_alloy",MetalTints.BATTERY_ALLOY,300),
        register("inconel_718",MetalTints.INCONEL_718,1350),
        register("chromoly_steel",MetalTints.CHROMOLY_STEEL,1500),
        register("magnalium",MetalTints.MAGNALIUM,600),
        register("nickel_aluminide",MetalTints.NICKEL_ALUMINIDE,1640),
        register("duralumin",MetalTints.DURALUMIN,640),
        register("titanium_palladium",MetalTints.TITANIUM_PALLADIUM,1650),
        register("aluminum_bronze",MetalTints.ALUMINUM_BRONZE,1040),
        register("silumin",MetalTints.SILUMIN,580),
        register("naval_brass",MetalTints.NAVAL_BRASS,900),
        register("manganese_steel",MetalTints.MANGANESE_STEEL,1400),
        register("nichrome",MetalTints.NICHROME,1400),register("magnesium",MetalTints.MAGNESIUM,650));
    private static Metal register(String id,int tint,int celsius){
        String name="molten_"+id;
        DeferredHolder<FluidType,FluidType> type=ModFluids.FLUID_TYPES.register(name,()->new FluidType(FluidType.Properties.create()
            .temperature((int)Math.round(celsius+273.15)).density(7000).viscosity(6000)){});
        var fluid=ModFluids.FLUIDS.register(name,()->new StoredLiquid(type,()->net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("orionstech",name+"_bucket"))));
        DeferredItem<Item> bucket=ModItems.ITEMS.register(name+"_bucket",()->new StoredLiquidBucketItem(fluid.get(),
            new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
        return new Metal(id,tint,celsius,type,fluid,bucket);
    }
    public static void initialize(){}
    private ModMoltenMetals(){}
}



