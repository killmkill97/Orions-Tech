package dev.oriontech.neoforge.client;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.material.MetalTints;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import java.util.*;
@EventBusSubscriber(modid=OrionTech.MOD_ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class AdvancedMaterialColors {
 @SubscribeEvent public static void items(RegisterColorHandlersEvent.Item event){
  event.register((stack,index)->MetalTints.MANGANESE,ModItems.MANGANESE_DUST.get());
  event.register((stack,index)->MetalTints.CHROMIUM,ModItems.CHROMIUM_DUST.get());
  event.register((stack,index)->MetalTints.ILMENITE,ModItems.ILMENITE_DUST.get());
  event.register((stack,index)->MetalTints.PHOSPHORUS,ModItems.PHOSPHORUS_DUST.get());
  event.register((stack,index)->MetalTints.ANTIMONY,ModItems.ANTIMONY_INGOT.get(),ModItems.ANTIMONY_DUST.get());
  event.register((stack,index)->MetalTints.LEAD_TIN_BISMUTH_ALLOY,ModItems.LEAD_TIN_BISMUTH_ALLOY_INGOT.get(),ModItems.LEAD_TIN_BISMUTH_ALLOY_DUST.get());
  event.register((stack,index)->MetalTints.MOLYBDENUM_CARBIDE,ModItems.MOLYBDENUM_CARBIDE_INGOT.get(),ModItems.MOLYBDENUM_CARBIDE_DUST.get());
  event.register((stack,index)->MetalTints.VANADIUM_SILICIDE,ModItems.VANADIUM_SILICIDE_INGOT.get(),ModItems.VANADIUM_SILICIDE_DUST.get());
  event.register((stack,index)->MetalTints.MAGNESIUM_DIBORIDE,ModItems.MAGNESIUM_DIBORIDE_INGOT.get(),ModItems.MAGNESIUM_DIBORIDE_DUST.get());
  event.register((stack,index)->MetalTints.BISMUTH,ModItems.BISMUTH_INGOT.get(),ModItems.BISMUTH_DUST.get());
  event.register((stack,index)->index==0?MetalTints.SAMARIUM:0xFFFFFFFF,
      ModItems.SAMARIUM_INGOT.get(),ModItems.SAMARIUM_DUST.get(),ModItems.SAMARIUM_ROD.get(),ModItems.SAMARIUM_MAGNETIC_ROD.get());
  event.register((stack,index)->MetalTints.NIOBIUM_TITANIUM,
      ModItems.NIOBIUM_TITANIUM_INGOT.get(),ModItems.NIOBIUM_TITANIUM_DUST.get(),
      ModItems.NIOBIUM_TITANIUM_PLATE.get(),ModItems.NIOBIUM_TITANIUM_FOIL.get());
  event.register((stack,index)->MetalTints.VANADIUM,ModItems.VANADIUM_INGOT.get(),ModItems.VANADIUM_DUST.get());
  event.register((stack,index)->MetalTints.BORON,ModItems.BORON_DUST.get());
  event.register((stack,index)->MetalTints.BATTERY_ALLOY,ModItems.BATTERY_ALLOY_INGOT.get(),ModItems.BATTERY_ALLOY_PLATE.get(),ModItems.BATTERY_ALLOY_FOIL.get(),ModItems.BATTERY_ALLOY_DUST.get());
  event.register((stack,index)->MetalTints.CHROMIUM,ModItems.CHROMIUM_FOIL.get());
  event.register((stack,index)->MetalTints.CHROMIUM,ModItems.CHROMIUM_INGOT.get());
  event.register((stack,index)->MetalTints.MANGANESE,ModItems.MANGANESE_INGOT.get());
  event.register((stack,index)->0xFFF2F1EA,ModItems.MAGNESIUM_CHLORIDE_DUST.get());
  event.register((stack,index)->index==0?MetalTints.TITANIUM:0xFFFFFFFF,ModItems.HOT_TITANIUM_INGOT.get());
  event.register((stack,index)->0xFF353535,ModItems.CARBON_DUST.get());
  event.register((stack,index)->0xFFF5F3ED,ModItems.SALT_DUST.get());
  event.register((stack,index)->0xFFD3D0C6,ModItems.SODIUM_DUST.get());
  var colors=Map.ofEntries(
      Map.entry("nichrome",MetalTints.NICHROME), Map.entry("titanium",MetalTints.TITANIUM),
      Map.entry("tungsten_steel",MetalTints.TUNGSTEN_STEEL), Map.entry("tungsten",MetalTints.TUNGSTEN),
      Map.entry("kanthal",MetalTints.KANTHAL), Map.entry("molybdenum",MetalTints.MOLYBDENUM),
      Map.entry("lithium",MetalTints.LITHIUM), Map.entry("magnesium",MetalTints.MAGNESIUM),
      Map.entry("niobium",MetalTints.NIOBIUM),
      Map.entry("osmiridium",MetalTints.OSMIRIDIUM), Map.entry("rhodium",MetalTints.RHODIUM),
      Map.entry("platinum",MetalTints.PLATINUM), Map.entry("rhodium_platinum",MetalTints.RHODIUM_PLATINUM));
  for(var metal:colors.entrySet())for(String form:List.of("ingot","plate","foil","dust","ring","rotor","rod"))event.register((stack,index)->metal.getValue(),BuiltInRegistries.ITEM.get(ResourceLocation.parse("orionstech:"+metal.getKey()+"_"+form)));
  event.register((stack,index)->index==0?MetalTints.NEODYMIUM:0xFFFFFFFF,ModItems.NEODYMIUM_INGOT.get(),ModItems.NEODYMIUM_DUST.get(),ModItems.RAW_NEODYMIUM.get(),ModItems.NEODYMIUM_ROD.get(),ModItems.NEODYMIUM_MAGNETIC_ROD.get(),ModNeodymium.ORE_ITEM.get(),ModNeodymium.DEEPSLATE_ITEM.get());
  for(var part:ModUpperTiers.PARTS)event.register((stack,index)->ModUpperTiers.tint(part,index),part.item().get());
  for(var wire:ModAdvancedWires.WIRES)event.register((stack,index)->wire.material().tint(),wire.item().get());
 }
 @SubscribeEvent public static void blocks(RegisterColorHandlersEvent.Block event){
  event.register((state,level,pos,index)->MetalTints.NEODYMIUM,ModNeodymium.ORE.get(),ModNeodymium.DEEPSLATE.get());
  for(var wire:ModAdvancedWires.WIRES)event.register((state,level,pos,index)->wire.material().tint(),wire.block().get());
 }
 private AdvancedMaterialColors(){}
}
