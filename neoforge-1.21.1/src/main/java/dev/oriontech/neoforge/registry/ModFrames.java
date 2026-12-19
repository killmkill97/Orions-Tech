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
            register("titanium",MetalTints.TITANIUM),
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
