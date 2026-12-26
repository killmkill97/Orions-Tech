package dev.oriontech.neoforge.heat;

import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.*;
import java.util.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.*;

public final class Heat {
    public static final DeferredBlock<HeatPipe> PIPE = ModBlocks.BLOCKS.register("heat_exchange_pipe", HeatPipe::new);
    public static final DeferredBlock<HeatHatch> HATCH = ModBlocks.BLOCKS.register("heat_hatch", HeatHatch::new);
    public static final Map<PowerTier, DeferredBlock<CoolingFan>> FANS = new EnumMap<>(PowerTier.class);
    static {
        ModItems.ITEMS.register("heat_exchange_pipe", () -> new dev.oriontech.neoforge.pipe.PipePlacementItem(PIPE.get()));
        ModItems.ITEMS.registerSimpleBlockItem("heat_hatch", HATCH);
        for (var tier : PowerTier.values()) {
            String id = tier.name().toLowerCase(Locale.ROOT) + "_cooling_fan";
            var block = ModBlocks.BLOCKS.register(id, () -> new CoolingFan(tier));
            ModItems.ITEMS.registerSimpleBlockItem(id, block);
            FANS.put(tier, block);
        }
    }
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeatHatch.Entity>> PORT =
            ModBlocks.BLOCK_ENTITIES.register("heat_hatch", () -> BlockEntityType.Builder.of(HeatHatch.Entity::new, HATCH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoolingFan.Entity>> FAN =
            ModBlocks.BLOCK_ENTITIES.register("cooling_fan", () -> BlockEntityType.Builder.of(CoolingFan.Entity::new,
                    FANS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<HeatMenu>> MENU = ModMenus.MENUS.register("heat",
            () -> new MenuType<>((id, inv) -> new HeatMenu(id, null), FeatureFlags.DEFAULT_FLAGS));
    public static void initialize() {}
    private Heat() {}
}
