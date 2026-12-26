package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.material.MetalTints;
import dev.oriontech.neoforge.recipe.OreCookingRecipes;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.*;
import java.util.*;

/** 모든 원석 보유 금속에 동일하게 적용하는 네 단계 제련/가공 명세. */
public final class ModOreProcessing {
    public enum Stage {
        CRUSHED("crushed",2),WASHED("washed",4),CONCENTRATED("concentrated",8),SUPERCONCENTRATED("superconcentrated",16);
        private final String id;private final int yield;
        Stage(String id,int yield){this.id=id;this.yield=yield;}
        public String id(){return id;}public int yield(){return yield;}
    }
    public record Source(String metal,int tint,java.util.function.Supplier<? extends Item> raw,DeferredItem<? extends Item> crushed,boolean byproductOnly){
        public Item dust(){
            if(metal.equals("redstone"))return Items.REDSTONE;
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("orionstech",metal+"_dust"));
        }
        public Item product(){
            if(metal.equals("ilmenite") || metal.equals("phosphorus") || metal.equals("boron") || metal.equals("fluorite") || metal.equals("redstone"))return dust();
            if(metal.equals("coal"))return Items.COAL;if(metal.equals("sulfur"))return ModItems.SULFUR_DUST.get();
            var registry=net.minecraft.core.registries.BuiltInRegistries.ITEM;var id=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("orionstech",metal+"_ingot");
            return registry.containsKey(id)?registry.get(id):registry.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(metal+"_ingot"));
        }
    }
    public record Form(Source ore,Stage stage,DeferredItem<? extends Item> item){
        public int yield(){
            if(ore.byproductOnly())return Math.max(1,stage.yield()/2);
            return switch(ore.metal()){
                case "coal","sulfur","redstone" -> stage.yield()*2;
                default -> stage.yield();
            };
        }
    }
    public static final DeferredItem<Item> RAW_COAL=ModItems.ITEMS.registerSimpleItem("raw_coal");
    public static final DeferredItem<Item> RAW_SULFUR=ModItems.ITEMS.registerSimpleItem("raw_sulfur");
    public static final DeferredItem<Item> RAW_REDSTONE=ModItems.ITEMS.registerSimpleItem("raw_redstone");
    public static final DeferredItem<Item> RAW_ILMENITE=ModItems.ITEMS.registerSimpleItem("raw_ilmenite");
    public static final DeferredItem<Item> RAW_CHROMIUM=ModItems.ITEMS.registerSimpleItem("raw_chromium");
    public static final DeferredItem<Item> RAW_MANGANESE=ModItems.ITEMS.registerSimpleItem("raw_manganese");
    public static final DeferredItem<Item> RAW_MAGNESIUM=ModItems.ITEMS.registerSimpleItem("raw_magnesium");
    public static final DeferredItem<Item> RAW_PLATINUM=ModItems.ITEMS.registerSimpleItem("raw_platinum");
    public static final DeferredItem<Item> RAW_ZIRCONIUM=ModItems.ITEMS.registerSimpleItem("raw_zirconium");
    public static final List<Source> SOURCES=sources();
    private static List<Source> sources(){
        var result=new ArrayList<Source>();for(var ore:ModOres.ORES)result.add(new Source(ore.metal(),ore.tint(),()->ore.raw().get(),ore.crushed(),false));
        result.add(extra("iron",MetalTints.IRON,()->Items.RAW_IRON));result.add(extra("copper",0xFFD47A45,()->Items.RAW_COPPER));result.add(extra("gold",0xFFF2CC35,()->Items.RAW_GOLD));
        result.add(extra("neodymium",MetalTints.NEODYMIUM,()->ModItems.RAW_NEODYMIUM.get()));
        result.add(byproduct("chromium",MetalTints.CHROMIUM,RAW_CHROMIUM));result.add(byproduct("manganese",MetalTints.MANGANESE,RAW_MANGANESE));result.add(byproduct("molybdenum",MetalTints.MOLYBDENUM));
        result.add(byproduct("lithium",MetalTints.LITHIUM));
        result.add(byproduct("magnesium",MetalTints.MAGNESIUM,RAW_MAGNESIUM));
        result.add(extra("platinum",MetalTints.PLATINUM,RAW_PLATINUM));
        result.add(extra("zirconium",MetalTints.ZIRCONIUM,RAW_ZIRCONIUM));
        result.add(byproduct("antimony",MetalTints.ANTIMONY));
        result.add(byproduct("bismuth",MetalTints.BISMUTH));
        result.add(byproduct("niobium",MetalTints.NIOBIUM));
        result.add(byproduct("vanadium",MetalTints.VANADIUM));
        result.add(byproduct("boron",MetalTints.BORON));
        result.add(byproduct("fluorite",MetalTints.FLUORITE));
        result.add(byproduct("ilmenite",MetalTints.ILMENITE,RAW_ILMENITE));
        result.add(byproduct("phosphorus",MetalTints.PHOSPHORUS));
        result.add(extra("coal",0xFF454545,()->RAW_COAL.get()));
        result.add(extra("sulfur",ModSulfurOre.TINT,()->RAW_SULFUR.get()));
        result.add(extra("redstone",0xFFE52A20,()->RAW_REDSTONE.get()));
        return List.copyOf(result);
    }
    private static Source extra(String id,int tint,java.util.function.Supplier<? extends Item> raw){return new Source(id,tint,raw,ModItems.ITEMS.registerSimpleItem("crushed_raw_"+id),false);}
    private static Source byproduct(String id,int tint){return byproduct(id,tint,null);}
    private static Source byproduct(String id,int tint,DeferredItem<Item> raw){
        return new Source(id,tint,raw,ModItems.ITEMS.registerSimpleItem("crushed_raw_"+id),true);
    }
    public static Source source(String metal){return SOURCES.stream().filter(source->source.metal().equals(metal)).findFirst().orElseThrow();}
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,OrionTech.MOD_ID);
    public static final DeferredHolder<RecipeSerializer<?>,RecipeSerializer<OreCookingRecipes.Smelting>> SMELTING=SERIALIZERS.register("ore_smelting",()->OreCookingRecipes.smeltingSerializer());
    public static final DeferredHolder<RecipeSerializer<?>,RecipeSerializer<dev.oriontech.neoforge.recipe.MetalDustSmelting>> METAL_DUST_SMELTING=SERIALIZERS.register("metal_dust_smelting",()->new net.minecraft.world.item.crafting.SimpleCookingSerializer<>(dev.oriontech.neoforge.recipe.MetalDustSmelting::new,200));
    public static final DeferredHolder<RecipeSerializer<?>,RecipeSerializer<OreCookingRecipes.Blasting>> BLASTING=SERIALIZERS.register("ore_blasting",()->OreCookingRecipes.blastingSerializer());
    public static final List<Form> FORMS=create();
    private static List<Form> create(){
        var result=new ArrayList<Form>();
        for(var ore:SOURCES)for(var stage:Stage.values())result.add(new Form(ore,stage,stage==Stage.CRUSHED?ore.crushed():ModItems.ITEMS.registerSimpleItem(stage.id()+"_"+ore.metal()+"_ore")));
        return List.copyOf(result);
    }
    public static Form form(Source ore,Stage stage){return FORMS.stream().filter(f->f.ore()==ore&&f.stage()==stage).findFirst().orElseThrow();}
    public static Form form(ModOres.Ore ore,Stage stage){return FORMS.stream().filter(f->f.ore().metal().equals(ore.metal())&&f.stage()==stage).findFirst().orElseThrow();}
    public static Optional<Form> find(Item item){return FORMS.stream().filter(f->f.item().isBound()&&f.item().get()==item).findFirst();}
    public static void initialize(){}
    private ModOreProcessing(){}
    public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>> LOOT=DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS,"orionstech");
    public static final DeferredHolder<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>,com.mojang.serialization.MapCodec<dev.oriontech.neoforge.loot.ExtraRawOreLoot>> EXTRA_RAW=LOOT.register("extra_raw_ore",()->dev.oriontech.neoforge.loot.ExtraRawOreLoot.CODEC);}
