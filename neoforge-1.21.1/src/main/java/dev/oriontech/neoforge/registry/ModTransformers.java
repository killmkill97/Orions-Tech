package dev.oriontech.neoforge.registry;
import dev.oriontech.neoforge.transformer.*;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.*;
import java.util.*;
public final class ModTransformers {
 public record Entry(String id,PowerTier tier,int amps,DeferredBlock<TransformerBlock> block,DeferredItem<BlockItem> item){}
 public static final List<Entry> TRANSFORMERS=create();
 private static List<Entry> create(){
  var list=new ArrayList<Entry>();
  for(int t=0;t<PowerTier.values().length-1;t++)for(int amps:new int[]{1,2,4,16}){
   var tier=PowerTier.values()[t];String id=tier.label().toLowerCase(Locale.ROOT)+"_"+amps+"a_transformer";
   var block=ModBlocks.BLOCKS.register(id,()->new TransformerBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK),tier,amps));
   var item=ModItems.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()));list.add(new Entry(id,tier,amps,block,item));
  }return List.copyOf(list);
 }
 public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<TransformerBlockEntity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("transformer",()->BlockEntityType.Builder.of((p,s)->new TransformerBlockEntity(ModTransformers.ENTITY.get(),p,s),TRANSFORMERS.stream().map(e->e.block().get()).toArray(TransformerBlock[]::new)).build(null));
 public static void initialize(){}
 private ModTransformers(){}
}
