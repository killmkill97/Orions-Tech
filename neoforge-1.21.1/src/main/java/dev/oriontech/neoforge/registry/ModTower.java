package dev.oriontech.neoforge.registry;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.distillation.TowerRuntime;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.*;
public final class ModTower {
 public static final DeferredBlock<MachineControllerBlock> BLOCK=ModBlocks.BLOCKS.register("distillation_tower_controller",()->new MachineControllerBlock(BlockBehaviour.Properties.of().strength(3.5F,6F).sound(SoundType.METAL),TowerRuntime.ID,()->ModTower.ENTITY.get()));
 public static final DeferredItem<BlockItem> ITEM=ModItems.ITEMS.register("distillation_tower_controller",()->new BlockItem(BLOCK.get(),new Item.Properties()));
 public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("distillation_tower_controller",()->BlockEntityType.Builder.of((p,s)->new ApiMachineControllerBlockEntity(ModTower.ENTITY.get(),p,s),BLOCK.get()).build(null));
 public static void initialize(){}
}
