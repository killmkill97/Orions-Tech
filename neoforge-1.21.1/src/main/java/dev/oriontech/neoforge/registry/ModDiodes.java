package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.diode.DiodeBlock;
import dev.oriontech.neoforge.diode.DiodeBlockEntity;
import dev.oriontech.neoforge.machine.PowerTier;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModDiodes {
    public static final Map<PowerTier, DeferredBlock<DiodeBlock>> BLOCKS = new EnumMap<>(PowerTier.class);

    static {
        for (PowerTier tier : PowerTier.values()) {
            String id = tier.name().toLowerCase(Locale.ROOT) + "_diode";
            var block = ModBlocks.BLOCKS.register(id, () -> new DiodeBlock(BlockBehaviour.Properties.of()
                    .strength(3F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .pushReaction(PushReaction.BLOCK), tier));
            ModItems.ITEMS.registerSimpleBlockItem(id, block);
            BLOCKS.put(tier, block);
        }
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DiodeBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("diode", () -> BlockEntityType.Builder.of(DiodeBlockEntity::new,
                    BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    public static void initialize() {}
    private ModDiodes() {}
}
