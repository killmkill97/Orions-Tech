package dev.spacedcore.network;

import dev.spacedcore.client.ClientSpaceCatalog;
import dev.spacedcore.client.ClientRocketPassengerSync;
import dev.spacedcore.client.RocketFacilityScreen;
import dev.spacedcore.client.SpaceSuitHud;
import dev.spacedcore.menu.ObservatoryMenu;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.rocket.RocketFacilityMenu;
import dev.spacedcore.space.SpaceCatalogSnapshot;
import dev.spacedcore.space.SpaceSavedData;
import java.util.UUID;
import dev.spacedcore.space.SpaceSuitSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Network registration and server-to-client catalog synchronization. */
public final class SpaceNetwork {
    private SpaceNetwork() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        AsteroidPayload.register(registrar);
        AsteroidTablePayload.register(registrar);
        RocketTrafficPayload.register(registrar);
        OrbitalStationPayload.register(registrar);
        dev.spacedcore.rocket.OrbitScenes.register(registrar);
        registrar.playToServer(RocketSpeedPayload.TYPE, RocketSpeedPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player && !player.isSpectator()
                            && player.containerMenu instanceof dev.spacedcore.rocket.RocketMenu menu
                            && menu.containerId == payload.containerId() && menu.stillValid(player)) {
                        menu.setCruiseSpeed(payload.speed());
                    }
                }));
        dev.spacedcore.snet.MissionMenu.register(registrar);
        registrar.playToClient(
                SpaceCatalogPayload.TYPE,
                SpaceCatalogPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientSpaceCatalog.set(payload.catalog()))
        );
        registrar.playToClient(
                RocketPassengerSyncPayload.TYPE,
                RocketPassengerSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientRocketPassengerSync.handle(payload))
        );
        registrar.playToClient(
                RocketPassengerWorldSyncPayload.TYPE,
                RocketPassengerWorldSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientRocketPassengerSync.handleWorldSync(payload))
        );
        registrar.playToClient(
                RocketStationNameSyncPayload.TYPE,
                RocketStationNameSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (Minecraft.getInstance().screen instanceof RocketFacilityScreen screen) {
                        screen.receiveStationName(payload.containerId(), payload.name());
                    }
                })
        );
        registrar.playToClient(
                SpaceSuitStatusPayload.TYPE,
                SpaceSuitStatusPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> SpaceSuitHud.setStatus(payload))
        );
        registrar.playToServer(
                ObservatoryScreenStatePayload.TYPE,
                ObservatoryScreenStatePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player
                            && !player.isSpectator()
                            && player.containerMenu instanceof ObservatoryMenu menu
                            && menu.containerId == payload.containerId() && menu.stillValid(player)) {
                        menu.saveScreenState(payload);
                    }
                })
        );
        registrar.playToServer(
                RenameCelestialPayload.TYPE,
                RenameCelestialPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)
                            || player.isSpectator() || !(player.containerMenu instanceof ObservatoryMenu menu)
                            || !menu.stillValid(player) || !menu.canOperatePanel()
                            || (payload.systemIndex() < 0 && payload.bodyType() != RenameCelestialPayload.SATELLITE)) {
                        return;
                    }
                    SpaceSavedData data = SpaceSavedData.get(player.serverLevel());
                    boolean changed = switch (payload.bodyType()) {
                        case RenameCelestialPayload.STAR -> data.renameSystem(payload.systemIndex(), payload.customName());
                        case RenameCelestialPayload.PLANET -> data.renamePlanet(
                                payload.systemIndex(), payload.planetIndex(), payload.customName()
                        );
                        case RenameCelestialPayload.MOON -> data.renameMoon(
                                payload.systemIndex(), payload.planetIndex(), payload.moonIndex(), payload.customName()
                        );
                        case RenameCelestialPayload.SATELLITE -> {
                            UUID uuid;
                            try {
                                uuid = UUID.fromString(payload.satelliteUuid());
                            } catch (IllegalArgumentException exception) {
                                uuid = null;
                            }
                            yield data.renameSatellite(uuid, payload.customName());
                        }
                        default -> false;
                    };
                    if (changed && player.getServer() != null) {
                        for (ServerPlayer onlinePlayer : player.getServer().getPlayerList().getPlayers()) {
                            sendCatalog(onlinePlayer, data);
                        }
                    }
                })
        );
        registrar.playToServer(
                RocketStationNamePayload.TYPE,
                RocketStationNamePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)
                            || player.isSpectator() || !(player.containerMenu instanceof RocketFacilityMenu menu)
                            || !menu.stillValid(player)
                            || menu.containerId != payload.containerId()) {
                        return;
                    }
                    menu.setStationName(payload.name());
                    sendRocketStationName(player, menu.containerId, menu.stationName());
                })
        );
        registrar.playToServer(
                RocketPassengerReadyPayload.TYPE,
                RocketPassengerReadyPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)
                            || !player.level().dimension().location().equals(payload.dimension())
                            || !(player.level().getEntity(payload.rocketEntityId()) instanceof RocketEntity rocket)) {
                        return;
                    }
                    rocket.confirmPassengerClientReady(player, payload.serverMounted());
                })
        );
        registrar.playToServer(
                RocketPassengerWorldReadyPayload.TYPE,
                RocketPassengerWorldReadyPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)
                            || !player.level().dimension().location().equals(payload.destinationDimension())) {
                        return;
                    }
                    var rocketLevel = player.getServer().getLevel(ResourceKey.create(
                            Registries.DIMENSION, payload.rocketDimension()
                    ));
                    if (rocketLevel != null
                            && rocketLevel.getEntity(payload.rocketEntityId()) instanceof RocketEntity rocket) {
                        rocket.confirmPassengerWorldReady(player, payload.destinationDimension());
                    }
                })
        );
    }

    public static void sendCatalog(ServerPlayer player, SpaceSavedData data) {
        PacketDistributor.sendToPlayer(player, new SpaceCatalogPayload(SpaceCatalogSnapshot.from(data)));
    }

    public static void sendRename(RenameCelestialPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    public static void sendRocketStationName(RocketStationNamePayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    public static void sendRocketStationName(ServerPlayer player, int containerId, String name) {
        PacketDistributor.sendToPlayer(player, new RocketStationNameSyncPayload(containerId, name));
    }

    public static void sendSpaceSuitStatus(ServerPlayer player, SpaceSuitSystem.Status status) {
        PacketDistributor.sendToPlayer(player, new SpaceSuitStatusPayload(
                status.saturation(), status.maximum(), status.oxygenMb(), status.hasSuit()
        ));
    }

    public static void sendObservatoryScreenState(ObservatoryScreenStatePayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    public static void sendRocketPassengerSync(ServerPlayer player, RocketEntity rocket, boolean serverMounted) {
        PacketDistributor.sendToPlayer(player, new RocketPassengerSyncPayload(
                rocket.getId(), rocket.level().dimension().location(), serverMounted
        ));
    }

    public static void sendRocketPassengerWorldSync(ServerPlayer player, RocketEntity rocket, Level destination) {
        PacketDistributor.sendToPlayer(player, new RocketPassengerWorldSyncPayload(
                rocket.getId(), rocket.level().dimension().location(), destination.dimension().location()
        ));
    }

    public static void sendRocketPassengerReady(RocketPassengerReadyPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    public static void sendRocketPassengerWorldReady(RocketPassengerWorldReadyPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

}
