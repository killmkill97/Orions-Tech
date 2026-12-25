package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.battery.BatteryBufferBlock;
import dev.oriontech.neoforge.battery.BatteryBufferBlockEntity;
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

public final class ModBatteryBuffers {
    public static final Map<PowerTier, DeferredBlock<BatteryBufferBlock>> BLOCKS = new EnumMap<>(PowerTier.class);

    static {
        for (PowerTier tier : PowerTier.values()) {
            if (tier.ordinal() < PowerTier.EV.ordinal()) continue;
            String id = tier.name().toLowerCase(Locale.ROOT) + "_battery_buffer";
            var block = ModBlocks.BLOCKS.register(id, () -> new BatteryBufferBlock(BlockBehaviour.Properties.of()
                    .strength(3F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .pushReaction(PushReaction.BLOCK), tier));
            ModItems.ITEMS.registerSimpleBlockItem(id, block);
            BLOCKS.put(tier, block);
        }
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatteryBufferBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("battery_buffer", () -> BlockEntityType.Builder.of(BatteryBufferBlockEntity::new,
                    BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), (buffer, side) -> buffer.automation());
    }

    public static void initialize() {}
    private ModBatteryBuffers() {}
}
