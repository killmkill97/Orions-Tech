package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.itempipe.*;
import dev.oriontech.neoforge.pipe.PipeSize;
import dev.oriontech.neoforge.pipe.PipePlacementItem;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.*;
import java.util.*;

public final class ModItemPipes {
    public record Entry(ItemPipeMaterial material,PipeSize size,DeferredBlock<ItemPipeBlock> block,DeferredItem<BlockItem> item){}
    public static final List<ItemPipeMaterial> MATERIALS=List.of(ItemPipeMaterial.TIN,ItemPipeMaterial.CUPRONICKEL,ItemPipeMaterial.SILICON,ItemPipeMaterial.INVAR);
    public static final List<Entry> PIPES=create();
    private static List<Entry> create(){
        var entries=new ArrayList<Entry>();
        for(var material:MATERIALS)for(var size:PipeSize.values()){
            String id=material.id()+"_"+size.id+"_item_pipe";
            var block=ModBlocks.BLOCKS.register(id,()->new ItemPipeBlock(Block.Properties.of().strength(1.5F,4F).sound(SoundType.METAL).noOcclusion(),material,size));
            DeferredItem<BlockItem> item=ModItems.ITEMS.register(id,()->new PipePlacementItem(block.get()));entries.add(new Entry(material,size,block,item));
        }return List.copyOf(entries);
    }
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ItemPipeBlockEntity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("item_pipe_control",()->BlockEntityType.Builder.of(ItemPipeBlockEntity::new,PIPES.stream().map(e->e.block().get()).toArray(Block[]::new)).build(null));
    private static final Map<Item,Integer> ARMS=new IdentityHashMap<>();
    public static void registerArm(Item item,int tier){if(tier<0)throw new IllegalArgumentException("tier");ARMS.put(item,tier);}
    public static int armTier(ItemStack stack){return ARMS.getOrDefault(stack.getItem(),-1);}
    public static void setupArms(){registerArm(ModItems.LV_ROBOT_ARM.get(),0);registerArm(ModMvMachines.PARTS.stream().filter(p->p.kind()==ModMvMachines.PartKind.ROBOT_ARM).findFirst().orElseThrow().item().get(),1);registerArm(ModHvParts.PARTS.stream().filter(p->p.id().equals("robot_arm")).findFirst().orElseThrow().item().get(),2);setupUpperArms();}
    public static void setupUpperArms(){for(var part:ModUpperTiers.PARTS)if(part.kind().equals("robot_arm"))registerArm(part.item().get(),part.tier().ordinal());}
    public static void initialize(){}
    private ModItemPipes(){}
}

