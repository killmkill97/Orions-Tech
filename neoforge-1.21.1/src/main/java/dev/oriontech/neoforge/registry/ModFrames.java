package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.block.MetalFrameBlock;
import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;
import java.util.List;

public final class ModFrames {
    public record Frame(String metal,int tint,DeferredBlock<MetalFrameBlock> block,DeferredItem<BlockItem> item){
        public String frameIngredient(){ return metal + (metal.equals("polypropylene") ? "_bar" : "_rod"); }
    }
    public static final Frame MAGMATTER=register("magmatter",0xFFFFFFFF,ModNoiseMaterials.NoiseFrameBlock::new);
    public static final List<Frame> FRAMES=List.of(
            MAGMATTER,
            register("polypropylene",MetalTints.POLYPROPYLENE),
            register("steel",MetalTints.STEEL),
            register("stainless_steel",MetalTints.STAINLESS_STEEL),
            register("duralumin",MetalTints.DURALUMIN),
            register("magnalium",MetalTints.MAGNALIUM),
            register("titanium_palladium",MetalTints.TITANIUM_PALLADIUM),
            register("aluminum_bronze",MetalTints.ALUMINUM_BRONZE),
            register("silumin",MetalTints.SILUMIN),
            register("naval_brass",MetalTints.NAVAL_BRASS),
            register("manganese_steel",MetalTints.MANGANESE_STEEL),
            register("titanium",MetalTints.TITANIUM),
            register("inconel_718",MetalTints.INCONEL_718),
            register("chromoly_steel",MetalTints.CHROMOLY_STEEL),
            register("invar",MetalTints.INVAR),
            register("aluminum",MetalTints.ALUMINUM));
    private static Frame register(String metal,int tint){
        return register(metal,tint,MetalFrameBlock::new);
    }
    private static Frame register(String metal,int tint,java.util.function.Function<BlockBehaviour.Properties,MetalFrameBlock> factory){
        var block=ModBlocks.BLOCKS.register(metal+"_frame",()->factory.apply(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()));
        var item=ModItems.ITEMS.register(metal+"_frame",()->new BlockItem(block.get(),new Item.Properties()));
        return new Frame(metal,tint,block,item);
    }
    public static void initialize(){}
    private ModFrames(){}
}
