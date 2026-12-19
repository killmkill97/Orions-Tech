package dev.spacedcore;

import com.mojang.logging.LogUtils;
import dev.spacedcore.command.SpacedCoreCommands;
import dev.spacedcore.multiblock.MultiblockReloadListener;
import dev.spacedcore.network.SpaceNetwork;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.registry.NFWorldgen;
import dev.spacedcore.block.RocketFuelTankBlock;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.room.RoomDefinitions;
import dev.spacedcore.space.SpaceEvents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;


public final class SpacedCore {
    public static final String MOD_ID = "orionstech";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SpacedCore(IEventBus modEventBus, ModContainer modContainer) {
        NFContent.register(modEventBus);
        NFWorldgen.register(modEventBus);
        modEventBus.addListener(SpaceNetwork::registerPayloads);
        modEventBus.addListener(RocketEntity::registerTicketController);
        RoomDefinitions.bootstrap();
        NeoForge.EVENT_BUS.addListener(MultiblockReloadListener::register);
        NeoForge.EVENT_BUS.addListener(SpaceEvents::onLevelLoad);
        NeoForge.EVENT_BUS.addListener(dev.spacedcore.snet.SNet::onLoad);
        NeoForge.EVENT_BUS.addListener(dev.spacedcore.snet.SNet::onUnload);
        NeoForge.EVENT_BUS.addListener(SpaceEvents::onServerStarted);
        NeoForge.EVENT_BUS.addListener(SpaceEvents::onEntityTick);
        NeoForge.EVENT_BUS.addListener(SpaceEvents::onLivingFall);
        NeoForge.EVENT_BUS.addListener(SpaceEvents::onServerTick);
        NeoForge.EVENT_BUS.addListener(RocketFuelTankBlock::handleRightClickBlock);
        SpacedCoreCommands.register();
        LOGGER.info("Initializing Spaced Core");
    }
}
