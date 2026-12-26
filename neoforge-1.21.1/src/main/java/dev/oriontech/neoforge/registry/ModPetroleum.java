package dev.oriontech.neoforge.registry;
import dev.oriontech.neoforge.fluid.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.*;
import java.util.List;
public final class ModPetroleum {
 public record Product(String id,int color,DeferredHolder<FluidType,FluidType> type,DeferredHolder<Fluid,StoredLiquid> fluid,DeferredItem<Item> bucket){}
 public static final Product SBR=register("styrene_butadiene_rubber",0xFF4D4745,940);
 public static final Product COAL_TAR=register("coal_tar",0xFF33252A,1180);
 public static final Product PHOTORESIST=register("photoresist",0xFFAE512A,1050);
 public static final Product LIQUID_OXYGEN=register("liquid_oxygen",0xFF90C8FF,1141,90);
 public static final List<Product> PRODUCTS=List.of(register("diesel",0xFFB59A4D,830),register("sulfuric_acid",0xFFE1DA91,1840),register("polyethylene",0x80FFFFFF,920),register("salt_water",0xFF89BCCB,1025),register("crude_oil",0xFF29231C,900),register("refinery_gas",0xFFC8C5A0,2),register("naphtha",0xFFD4C88B,750),register("light_oil",0xFFBD9C44,850),register("heavy_oil",0xFF4B3928,980),register("benzene",0xFFD3CB9B,879),register("ethylene",0xFFD5E0CF,1),
        register("titanium_tetrachloride",0xFFE5ECED,1730),
        register("butane",0xFFACB9C6,3),
        register("propane",0xFFA1C9D8,2),
        register("propylene",0xFF97B7B6,2),
        register("butadiene",0xFFA5D8CA,2),
        register("toluene",0xFFD6AF75,870),
        register("ethylbenzene",0xFFCCA378,870),
        register("styrene",0xFFC197AB,910),
        SBR,
        register("lpg",0xFF8EA4B5,2),
        LIQUID_OXYGEN,
        register("distilled_water",0xFFA8DFF6,1000),
        register("ethylene_glycol",0xFF9CDEBB,1110),
        register("silicone_oil",0xFFF4EACC,960),
        register("liquid_sodium",0xFFD8DCEA,930,371),
        register("supercoolant",0xFF32EAF5,1000),
        register("carbon_monoxide",0xFFA7B2B9,1),
        register("methane",0xFFC3DED9,1),
        register("chloroform",0xFFD9E4C6,1480),
        register("hydrochloric_acid",0xFFE1ED95,1180),
        register("ferric_chloride",0xFFAC591E,1400),
        register("hydrogen_fluoride",0xFFBBE7BF,1),
        register("r_22",0xFF90CADE,4),
        register("tetrafluoroethylene",0xFFC2EEF4,4),
        register("dimethyl_ether",0xFFB5EBD4,2),
        register("gasoline",0xFFF6C465,740),
        register("kerosene",0xFFF1D998,800),
        register("refined_kerosene",0xFFF6E5AE,800),
        register("low_sulfur_refined_kerosene",0xFFFBF2CF,800),
        register("nitrous_oxide",0xFFACD4FF,2),
        register("industrial_ethanol",0xFFE6F6F1,790),
        register("isobutene",0xFFCCDED9,3),
        register("etbe",0xFFDDE5AF,745),
        register("high_octane_gasoline",0xFFFF934C,760),
        register("hexadecane",0xFFD3BF85,775),
        register("dodecane",0xFFE5CD9E,750),
        register("decane",0xFFE7DBAB,730),
        COAL_TAR,
        register("phenol",0xFFEDD7D6,1060),
        register("naphthalene",0xFFE6E9FA,1160),
        register("anthracene",0xFFA4ABDB,1250),
        register("coal_tar_pitch",0xFF221D26,1300),
        register("naphthoquinone",0xFFE8A345,1420),
        register("dnq_sensitizer",0xFFD66A25,1200),
        PHOTORESIST,
        register("cetane_boosted_diesel",0xFFC9973D,830),
        register("polytetrafluoroethylene",dev.oriontech.neoforge.material.MetalTints.POLYTETRAFLUOROETHYLENE,2200),
        register("polypropylene",dev.oriontech.neoforge.material.MetalTints.POLYPROPYLENE,900));
 private static Product register(String id,int color,int density){
  return register(id,color,density,293);
 }
 private static Product register(String id,int color,int density,int temperature){
  DeferredHolder<FluidType,FluidType> type=ModFluids.FLUID_TYPES.register(id,()->new FluidType(FluidType.Properties.create().temperature(temperature).density(density).viscosity(1000)){});
  var fluid=ModFluids.FLUIDS.register(id,()->new StoredLiquid(type,()->net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("orionstech:"+id+"_bucket"))));
  DeferredItem<Item> bucket=ModItems.ITEMS.register(id+"_bucket",()->new StoredLiquidBucketItem(fluid.get(),new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
  return new Product(id,color,type,fluid,bucket);
 }public static void initialize(){}
}





