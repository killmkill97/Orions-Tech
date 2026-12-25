package dev.oriontech.neoforge.drone;

import net.minecraft.nbt.CompoundTag;

/** A shipment is a reservation within stored FE, never a second copy of it. */
final class DroneEnergy {
    static final int FLIGHT_COST = 768;
    long capacity, stored, shipment;
    boolean onboard, refund;

    void resize(long capacity) {
        this.capacity = capacity;
        stored = Math.min(stored, capacity);
        shipment = Math.min(shipment, stored);
    }

    boolean charge(DroneCargo.Ports ports, boolean reserveFlightTick) {
        if (stored >= capacity) return false;
        long before = stored;
        long keep = reserveFlightTick ? FLIGHT_COST : 0;
        for (var hatch : ports.power) {
            long held = Math.min(keep, hatch.storedEnergy());
            keep -= held;
            long request = Math.min(capacity - stored, hatch.storedEnergy() - held);
            if (request > 0) stored += hatch.drawForTransformer(request, false);
            if (stored == capacity) break;
        }
        return stored != before;
    }

    long deliverable(int travel, boolean internal) {
        long reserve = internal ? (400L + 2L * travel) * FLIGHT_COST : 0;
        return stored - reserve;
    }

    void transfer(DroneCargo.Ports ports, boolean home) {
        if (home) {
            for (var input : ports.power) {
                if (shipment == 0) break;
                debit(input.restoreDroneEnergy(shipment));
            }
        } else {
            for (var outlet : ports.outlets) {
                if (shipment == 0) break;
                debit(outlet.acceptDelivery(shipment));
            }
        }
    }

    private void debit(long sent) {
        stored -= sent;
        shipment -= sent;
    }

    void save(CompoundTag tag) {
        tag.putLong("Battery", stored);
        tag.putLong("BatteryCapacity", capacity);
        tag.putLong("Delivery", shipment);
        tag.putBoolean("Onboard", onboard);
        tag.putBoolean("RefundEnergy", refund);
    }

    void read(CompoundTag tag) {
        capacity = Math.max(0, tag.getLong("BatteryCapacity"));
        stored = Math.clamp(tag.getLong("Battery"), 0L, capacity);
        shipment = Math.clamp(tag.getLong("Delivery"), 0L, stored);
        onboard = tag.getBoolean("Onboard");
        refund = tag.getBoolean("RefundEnergy");
    }
}
