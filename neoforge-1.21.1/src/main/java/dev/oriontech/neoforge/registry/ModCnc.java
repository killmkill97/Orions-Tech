package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Controller for the data-driven Cosmological Nucleosynthesis Complex multiblock. */
public final class ModCnc {
    public enum View {
        SOLAR_SYSTEM, MILKY_WAY, LOCAL_GROUP;

        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }

        public static View read(String key) {
            for (View view : values()) if (view.key().equals(key)) return view;
            return SOLAR_SYSTEM;
        }
    }

    public static final ResourceLocation ID = ResourceLocation.parse("orionstech:cosmological_nucleosynthesis_complex");

    public static final DeferredBlock<MachineControllerBlock> BLOCK = ModBlocks.BLOCKS.register(
            "cnc_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(),
                    ID, () -> ModCnc.ENTITY.get()));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(
            "cnc_controller", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("cnc_controller", () ->
                    net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                            (pos, state) -> new ApiMachineControllerBlockEntity(
                                    ModCnc.ENTITY.get(), pos, state), BLOCK.get())
                            .build(null));

    public static void initialize() {}

    private ModCnc() {}
}
