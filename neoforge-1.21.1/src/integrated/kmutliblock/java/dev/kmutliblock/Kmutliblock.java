package dev.kmutliblock;

import com.mojang.logging.LogUtils;
import dev.kmutliblock.multiblock.MultiblockReloadListener;
import dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener;
import dev.kmutliblock.registry.ApiContent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;


public final class Kmutliblock {
    public static final String MOD_ID = "orionstech";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Kmutliblock(IEventBus modEventBus) {
        ApiContent.registerTestDefinition();
        ApiContent.register(modEventBus);
        modEventBus.addListener(dev.kmutliblock.item.SelectionSync::register);
        modEventBus.addListener(dev.kmutliblock.item.PatternCopyPayload::register);
        NeoForge.EVENT_BUS.addListener(MultiblockReloadListener::register);
        NeoForge.EVENT_BUS.addListener(MultiblockRecipeJsonReloadListener::register);
        LOGGER.info("Initializing Kmutliblock");
    }
}
