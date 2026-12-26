package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;
import java.util.List;

/** 바닐라 저장 블록은 유지하고 OT 전용 금속을 등록한다. */
public final class ModMetalStorage {
    public record Metal(String name,int tint,DeferredBlock<Block> block,DeferredItem<BlockItem> item) {}
    public static final List<Metal> METALS=List.of(register("titanium",MetalTints.TITANIUM),register("tungsten_steel",MetalTints.TUNGSTEN_STEEL),register("tungsten",MetalTints.TUNGSTEN),register("kanthal",MetalTints.KANTHAL),register("graphene",MetalTints.GRAPHENE),register("stainless_steel",MetalTints.STAINLESS_STEEL),register("electrum",MetalTints.ELECTRUM),register("computronium",MetalTints.COMPUTRONIUM),register("tin",MetalTints.TIN),register("brass",MetalTints.BRASS),
            register("bronze",MetalTints.BRONZE),register("steel",MetalTints.STEEL),register("q_ball",MetalTints.Q_BALL),
            register("cupronickel",MetalTints.CUPRONICKEL),register("invar",MetalTints.INVAR),register("nickel",MetalTints.NICKEL),register("silver",MetalTints.SILVER),register("zinc",MetalTints.ZINC),register("aluminum",MetalTints.ALUMINUM),register("molybdenum",MetalTints.MOLYBDENUM),register("lithium",MetalTints.LITHIUM),
        register("osmiridium",MetalTints.OSMIRIDIUM),
        register("niobium",MetalTints.NIOBIUM),
        register("niobium_titanium",MetalTints.NIOBIUM_TITANIUM),
        register("rhodium",MetalTints.RHODIUM),
        register("platinum",MetalTints.PLATINUM),
        register("palladium",MetalTints.PALLADIUM),
        register("gallium",MetalTints.GALLIUM),
        register("rhodium_platinum",MetalTints.RHODIUM_PLATINUM),
        register("battery_alloy",MetalTints.BATTERY_ALLOY),
        register("inconel_718",MetalTints.INCONEL_718),
        register("chromoly_steel",MetalTints.CHROMOLY_STEEL),
        register("magnalium",MetalTints.MAGNALIUM),
        register("nickel_aluminide",MetalTints.NICKEL_ALUMINIDE),
        register("duralumin",MetalTints.DURALUMIN),
        register("titanium_palladium",MetalTints.TITANIUM_PALLADIUM),
        register("aluminum_bronze",MetalTints.ALUMINUM_BRONZE),
        register("silumin",MetalTints.SILUMIN),
        register("naval_brass",MetalTints.NAVAL_BRASS),
        register("manganese_steel",MetalTints.MANGANESE_STEEL),
        register("nichrome",MetalTints.NICHROME),register("magnesium",MetalTints.MAGNESIUM),
        register("ender_pearl",ModHvParts.ENDER_PEARL));
    private static Metal register(String name,int tint){
        var block=ModBlocks.BLOCKS.register(name+"_block",()->new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
        var item=ModItems.ITEMS.register(name+"_block",()->new BlockItem(block.get(),new Item.Properties()));
        return new Metal(name,tint,block,item);
    }
    public static void initialize() {}
    private ModMetalStorage() {}
}





