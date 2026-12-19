package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import java.util.List;

public final class ModMineralDrills {
    public record Drill(String name,boolean large,ResourceLocation id,DeferredBlock<MachineControllerBlock> block,DeferredItem<BlockItem> item){}
    public static final Drill SMALL=register("mineral_drill",false),LARGE=register("large_mineral_drill",true);
    public static final List<Drill> DRILLS=List.of(SMALL,LARGE);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("mineral_drill_controller",()->BlockEntityType.Builder.of((pos,state)->new ApiMachineControllerBlockEntity(ModMineralDrills.ENTITY.get(),pos,state),SMALL.block().get(),LARGE.block().get()).build(null));
    private static Drill register(String name,boolean large){
        var id=ResourceLocation.fromNamespaceAndPath("orionstech",name);
        var block=ModBlocks.BLOCKS.register(name+"_controller",()->new MachineControllerBlock(BlockBehaviour.Properties.of().strength(3.5F,6F).sound(SoundType.METAL),id,()->ModMineralDrills.ENTITY.get()));
        var item=ModItems.ITEMS.register(name+"_controller",()->new BlockItem(block.get(),new Item.Properties()));return new Drill(name,large,id,block,item);
    }
    public static void initialize(){}
    private ModMineralDrills(){}
}
