package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.turbine.LargeRotorItem;
import dev.oriontech.neoforge.turbine.LargeRotorItem.Material;
import dev.oriontech.neoforge.turbine.RotorHolderBlock;
import java.util.EnumMap;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.*;

public final class ModRotors {
    public static final EnumMap<PowerTier, DeferredBlock<RotorHolderBlock>> HOLDERS = new EnumMap<>(PowerTier.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RotorHolderBlock.Entity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("rotor_holder", () -> BlockEntityType.Builder.of(RotorHolderBlock.Entity::new,
                    HOLDERS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    public static final EnumMap<Material, DeferredItem<LargeRotorItem>> ROTORS = new EnumMap<>(Material.class);

    static {
        for (var tier : ModUpperTiers.TIERS) {
            String id = tier.name().toLowerCase(java.util.Locale.ROOT) + "_rotor_holder";
            var block = ModBlocks.BLOCKS.register(id, () -> new RotorHolderBlock(tier));
            HOLDERS.put(tier, block);
            ModItems.ITEMS.registerSimpleBlockItem(id, block);
        }
        var previous = ResourceLocation.parse("orionstech:rotor_holder");
        ModBlocks.BLOCKS.addAlias(previous, HOLDERS.get(PowerTier.EV).getId());
        ModItems.ITEMS.addAlias(previous, HOLDERS.get(PowerTier.EV).getId());
        for (var material : Material.values()) {
            if (material != Material.EMPTY) {
                ROTORS.put(material, ModItems.ITEMS.register(material.getSerializedName() + "_large_rotor", () -> new LargeRotorItem(material)));
            }
        }
    }

    public static void initialize() {}
    private ModRotors() {}
}
