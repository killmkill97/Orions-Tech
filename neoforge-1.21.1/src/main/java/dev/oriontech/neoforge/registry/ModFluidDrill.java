package dev.oriontech.neoforge.registry;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.drill.FluidDrillRuntime;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.*;
public final class ModFluidDrill {
 public static final DeferredBlock<MachineControllerBlock> BLOCK=ModBlocks.BLOCKS.register("fluid_drill_controller",()->new MachineControllerBlock(BlockBehaviour.Properties.of().strength(3.5F,6F).sound(SoundType.METAL),FluidDrillRuntime.ID,()->ModFluidDrill.ENTITY.get()));
 public static final DeferredItem<BlockItem> ITEM=ModItems.ITEMS.register("fluid_drill_controller",()->new BlockItem(BLOCK.get(),new Item.Properties()));
 public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("fluid_drill_controller",()->BlockEntityType.Builder.of((p,s)->new ApiMachineControllerBlockEntity(ModFluidDrill.ENTITY.get(),p,s),BLOCK.get()).build(null));
 public static void initialize(){}
}

