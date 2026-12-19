package dev.spacedcore.client;

import dev.spacedcore.network.RocketPassengerReadyPayload;
import dev.spacedcore.network.RocketPassengerSyncPayload;
import dev.spacedcore.network.RocketPassengerWorldReadyPayload;
import dev.spacedcore.network.RocketPassengerWorldSyncPayload;
import dev.spacedcore.network.SpaceNetwork;
import dev.spacedcore.rocket.RocketEntity;
import net.minecraft.client.Minecraft;

public final class ClientRocketPassengerSync {
    private ClientRocketPassengerSync() {
    }

    public static void handle(RocketPassengerSyncPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null
                || !client.level.dimension().location().equals(payload.dimension())
                || !(client.level.getEntity(payload.rocketEntityId()) instanceof RocketEntity rocket)) {
            return;
        }
        if (!payload.serverMounted()) {
            SpaceNetwork.sendRocketPassengerReady(new RocketPassengerReadyPayload(
                    payload.rocketEntityId(), payload.dimension(), false
            ));
            return;
        }
        if (client.player.getVehicle() != rocket) {
            client.player.startRiding(rocket, true);
        }
        if (client.player.getVehicle() == rocket) {
            SpaceNetwork.sendRocketPassengerReady(new RocketPassengerReadyPayload(
                    payload.rocketEntityId(), payload.dimension(), payload.serverMounted()
            ));
        }
    }

    public static void handleWorldSync(RocketPassengerWorldSyncPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null
                || !client.level.dimension().location().equals(payload.destinationDimension())) {
            return;
        }
        SpaceNetwork.sendRocketPassengerWorldReady(new RocketPassengerWorldReadyPayload(
                payload.rocketEntityId(), payload.rocketDimension(), payload.destinationDimension()
        ));
    }

}
