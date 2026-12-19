package dev.oriontech.neoforge.rash;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModFluids;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.*;

public final class SurrealRash {
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS=DeferredRegister.create(Registries.CHUNK_GENERATOR,"orionstech");
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>,MapCodec<RashChunkGenerator>> GENERATOR=GENERATORS.register("surreal_rash",()->RashChunkGenerator.CODEC);
    public static final DeferredHolder<FluidType,FluidType> MOLTEN_TYPE=ModFluids.FLUID_TYPES.register("rash_molten_metal",()->new FluidType(FluidType.Properties.create().density(6000).viscosity(6000).temperature(1573).lightLevel(12).canConvertToSource(false)){});
    public static final DeferredHolder<Fluid,BaseFlowingFluid.Source> MOLTEN=ModFluids.FLUIDS.register("rash_molten_metal",()->new BaseFlowingFluid.Source(fluidProperties()));
    public static final DeferredHolder<Fluid,BaseFlowingFluid.Flowing> FLOWING=ModFluids.FLUIDS.register("flowing_rash_molten_metal",()->new BaseFlowingFluid.Flowing(fluidProperties()));
    public static final DeferredBlock<LiquidBlock> MOLTEN_BLOCK=ModBlocks.BLOCKS.register("rash_molten_metal",()->new LiquidBlock(MOLTEN.get(),BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).lightLevel(s->12)));
    public static final DeferredItem<BucketItem> BUCKET=ModItems.ITEMS.register("rash_molten_metal_bucket",()->new BucketItem(MOLTEN.get(),new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    private static BaseFlowingFluid.Properties fluidProperties(){return new BaseFlowingFluid.Properties(MOLTEN_TYPE,MOLTEN,FLOWING).block(MOLTEN_BLOCK).bucket(BUCKET).tickRate(20).slopeFindDistance(3).levelDecreasePerBlock(2);}
    public static void initialize(IEventBus bus){
        GENERATORS.register(bus);
        bus.addListener(SurrealRash::capabilities);
    }
    private static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event){
        event.registerItem(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM,
            (stack,context)->new net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper(stack),BUCKET.get());
    }
    private SurrealRash(){}
}
