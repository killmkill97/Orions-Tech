package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import java.util.List;

/** 기존 금속의 광석·원석·분쇄된 원석과 월드 생성 명세. */
public final class ModOres {
    public record Ore(String metal,int tint,int rawTexture,int minY,int maxY,int veins,int size,int rarity,
            DeferredBlock<Block> stone,DeferredBlock<Block> deepslate,DeferredItem<BlockItem> stoneItem,DeferredItem<BlockItem> deepslateItem,
            DeferredItem<Item> raw,DeferredItem<Item> crushed){}
    public static final List<Ore> ORES=List.of(
        register("tin",MetalTints.TIN,1,-32,96,12,9),
        register("nickel",MetalTints.NICKEL,2,-64,32,6,6),
        register("silver",MetalTints.SILVER,1,-64,32,4,5),
        register("palladium",MetalTints.PALLADIUM,1,-64,32,4,5),
        registerUnplaced("gallium",MetalTints.GALLIUM,1),
        register("aluminum",MetalTints.ALUMINUM,2,-16,128,8,8),
        register("zinc",MetalTints.ZINC,1,-32,80,8,7),
        register("lead",MetalTints.LEAD,2,-48,48,8,7),
        register("tungsten",MetalTints.TUNGSTEN,2,-56,16,1,3,128));
    private static Ore registerUnplaced(String metal,int tint,int rawTexture){
        return register(metal,tint,rawTexture,0,0,0,0);
    }
    private static Ore register(String metal,int tint,int rawTexture,int minY,int maxY,int veins,int size){
        return register(metal,tint,rawTexture,minY,maxY,veins,size,1);
    }
    private static Ore register(String metal,int tint,int rawTexture,int minY,int maxY,int veins,int size,int rarity){
        var stone=ModBlocks.BLOCKS.register(metal+"_ore",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE)));
        var deepslate=ModBlocks.BLOCKS.register("deepslate_"+metal+"_ore",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_IRON_ORE)));
        var stoneItem=ModItems.ITEMS.register(metal+"_ore",()->new BlockItem(stone.get(),new Item.Properties()));
        var deepslateItem=ModItems.ITEMS.register("deepslate_"+metal+"_ore",()->new BlockItem(deepslate.get(),new Item.Properties()));
        var raw=ModItems.ITEMS.registerSimpleItem("raw_"+metal);
        var crushed=ModItems.ITEMS.registerSimpleItem("crushed_raw_"+metal);
        return new Ore(metal,tint,rawTexture,minY,maxY,veins,size,rarity,stone,deepslate,stoneItem,deepslateItem,raw,crushed);
    }
    public static void initialize(){}
    private ModOres(){}
}
