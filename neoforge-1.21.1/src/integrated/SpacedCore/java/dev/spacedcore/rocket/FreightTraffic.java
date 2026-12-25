package dev.spacedcore.rocket;

import java.util.*;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;

/** Server-local telemetry. Rocket entities retain ownership of cargo and saved flight progress. */
public final class FreightTraffic {
    public enum Phase { ASCENDING, CRUISING, APPROACH, LANDING, WAITING, UNAVAILABLE }
    public record Estimate(long seconds, Phase phase) {}
    public record Row(UUID rocket, boolean incoming, long seconds, Phase phase) {}
    private record Flight(UUID rocket, GlobalPos home, GlobalPos target, Estimate eta, long seen) {}
    private static final Map<MinecraftServer, Index> SERVERS = new WeakHashMap<>();

    static final class Index {
        private final Map<UUID, Flight> flights = new HashMap<>();
        private final Map<GlobalPos, Map<UUID, Flight>> endpoints = new HashMap<>();
        private void detach(Flight flight) {
            detach(flight.home, flight.rocket);
            if (!flight.home.equals(flight.target)) detach(flight.target, flight.rocket);
        }
        private void detach(GlobalPos pos, UUID rocket) {
            var group = endpoints.get(pos);
            if (group != null && group.remove(rocket) != null && group.isEmpty()) endpoints.remove(pos);
        }
        void remove(UUID rocket) { var old = flights.remove(rocket); if (old != null) detach(old); }
        void update(UUID rocket, GlobalPos home, GlobalPos target, Estimate eta, long now) {
            var old = flights.get(rocket);
            if (old != null && now - old.seen < 20 && old.home.equals(home) && old.target.equals(target)
                    && old.eta.phase == eta.phase) return;
            if (old != null) detach(old);
            var flight = new Flight(rocket, home, target, eta, now);
            flights.put(rocket, flight);
            endpoints.computeIfAbsent(home, p -> new HashMap<>()).put(rocket, flight);
            endpoints.computeIfAbsent(target, p -> new HashMap<>()).put(rocket, flight);
        }
        List<Row> rows(GlobalPos pad, long now) {
            var group = endpoints.get(pad);
            if (group == null) return List.of();
            var rows = new ArrayList<Row>();
            for (var flight : List.copyOf(group.values())) {
                if (now - flight.seen > 120) { remove(flight.rocket); continue; }
                boolean stale = now - flight.seen > 40;
                rows.add(new Row(flight.rocket, flight.target.equals(pad), stale ? -1 : flight.eta.seconds,
                        stale ? Phase.UNAVAILABLE : flight.eta.phase));
            }
            rows.sort(Comparator.comparing(Row::incoming).reversed()
                    .thenComparingLong(r -> r.seconds < 0 ? Long.MAX_VALUE : r.seconds).thenComparing(Row::rocket));
            return List.copyOf(rows);
        }
    }
    static void update(RocketEntity rocket, OrbitalFlight plan) {
        if (rocket.level().isClientSide) return;
        var server = rocket.getServer();
        if (server == null) return;
        if (plan == null || !rocket.freight.active() || !rocket.flying()) { remove(server, rocket.getUUID()); return; }
        var index = SERVERS.computeIfAbsent(server, s -> new Index());
        var previous = index.flights.get(rocket.getUUID());
        if (previous != null && server.getTickCount() - previous.seen < 20
                && previous.home.equals(plan.home()) && previous.target.equals(plan.target())) return;
        index.update(rocket.getUUID(), plan.home(), plan.target(), rocket.freightArrivalEstimate(), server.getTickCount());
    }
    static void remove(MinecraftServer server, UUID rocket) { var index = SERVERS.get(server); if (index != null) index.remove(rocket); }
    public static List<Row> at(MinecraftServer server, GlobalPos pad) {
        var index = SERVERS.get(server); return index == null ? List.of() : index.rows(pad, server.getTickCount());
    }
    public static String time(long seconds) {
        return String.format(Locale.ROOT, "%d:%02d:%02d", Math.max(0, seconds) / 3600,
                Math.max(0, seconds) / 60 % 60, Math.max(0, seconds) % 60);
    }
    private FreightTraffic() {}
}
