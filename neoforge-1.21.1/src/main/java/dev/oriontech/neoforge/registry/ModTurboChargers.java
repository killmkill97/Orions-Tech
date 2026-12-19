package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.battery.TurboChargerBlock;
import dev.oriontech.neoforge.battery.TurboChargerBlockEntity;
import dev.oriontech.neoforge.machine.PowerTier;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModTurboChargers {
    public static final Map<PowerTier, DeferredBlock<TurboChargerBlock>> BLOCKS = new EnumMap<>(PowerTier.class);

    static {
        for (PowerTier tier : PowerTier.values()) {
            String id = tier.name().toLowerCase(Locale.ROOT) + "_turbo_charger";
            var block = ModBlocks.BLOCKS.register(id, () -> new TurboChargerBlock(BlockBehaviour.Properties.of()
                    .strength(3F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .pushReaction(PushReaction.BLOCK), tier));
            ModItems.ITEMS.registerSimpleBlockItem(id, block);
            BLOCKS.put(tier, block);
        }
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurboChargerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("turbo_charger", () -> BlockEntityType.Builder.of(TurboChargerBlockEntity::new,
                    BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), (charger, side) -> charger.automation());
    }

    public static void initialize() {}
    private ModTurboChargers() {}
}
