package dev.spacedcore.space;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;

/** Client-safe snapshot of all prototype orbital industry. */
public record SpaceIndustrySnapshot(
        Map<String, MiningSiteSnapshot> miningSites,
        Map<String, LogisticsCenterSnapshot> logisticsCenters,
        boolean solarLogisticsInstalled,
        Map<String, BigInteger> solarStorage,
        int cargoShips,
        CargoTransportSnapshot transport
) {
    public static final SpaceIndustrySnapshot EMPTY = new SpaceIndustrySnapshot(
            Map.of(), Map.of(), false, Map.of(), 0, CargoTransportSnapshot.EMPTY
    );

    public SpaceIndustrySnapshot {
        miningSites = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(miningSites));
        logisticsCenters = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(logisticsCenters));
        solarStorage = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(solarStorage));
        transport = transport == null ? CargoTransportSnapshot.EMPTY : transport;
    }

    public record MiningSiteSnapshot(
            boolean active,
            BigInteger initialPlanetMassKilograms,
            BigInteger remainingPlanetMassKilograms,
            Map<String, BigInteger> storage
    ) {
        public MiningSiteSnapshot {
            initialPlanetMassKilograms = CelestialMass.sanitize(initialPlanetMassKilograms);
            remainingPlanetMassKilograms = CelestialMass.sanitize(remainingPlanetMassKilograms);
            storage = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(storage));
        }
    }

    public record LogisticsCenterSnapshot(Map<String, BigInteger> storage) {
        public LogisticsCenterSnapshot {
            storage = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(storage));
        }
    }

    public record CargoTransportSnapshot(
            boolean active,
            String targetSystem,
            String targetPlanet,
            String resource,
            BigInteger kilograms,
            boolean loaded,
            long progressTicks,
            long durationTicks,
            boolean cancelled,
            long cancelStartTick,
            long cancelReturnTicks
    ) {
        public static final CargoTransportSnapshot EMPTY = new CargoTransportSnapshot(
                false, "", "", "", BigInteger.ZERO, false, 0L, SpaceIndustryData.PROTOTYPE_TRANSPORT_TICKS,
                false, 0L, 0L
        );

        public CargoTransportSnapshot {
            targetSystem = targetSystem == null ? "" : targetSystem;
            targetPlanet = targetPlanet == null ? "" : targetPlanet;
            resource = resource == null ? "" : resource;
            kilograms = CelestialMass.sanitize(kilograms);
            progressTicks = Math.max(0, progressTicks);
            durationTicks = Math.max(1, durationTicks);
            cancelStartTick = Math.max(0L, cancelStartTick);
            cancelReturnTicks = Math.max(0L, cancelReturnTicks);
        }

        public boolean outbound() {
            return this.active && this.progressTicks < SpaceIndustryData.outboundTicks(this.durationTicks);
        }

        public boolean docked() {
            return this.active
                    && this.progressTicks >= SpaceIndustryData.outboundTicks(this.durationTicks)
                    && this.progressTicks < SpaceIndustryData.returnStartTick(this.durationTicks);
        }

        public boolean returning() {
            return this.active && (this.cancelled
                    || this.progressTicks >= SpaceIndustryData.returnStartTick(this.durationTicks));
        }

        public long completionTick() {
            if (!this.cancelled) {
                return this.durationTicks;
            }
            return this.cancelStartTick > Long.MAX_VALUE - this.cancelReturnTicks
                    ? Long.MAX_VALUE
                    : this.cancelStartTick + this.cancelReturnTicks;
        }
    }
}
