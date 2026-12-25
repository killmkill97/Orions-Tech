package dev.oriontech.neoforge.api.rdu;

import java.util.Optional;

/** One source at a time. Transfers return the amount moved. Simulation never mutates storage. */
public interface RduStorage {
    /** Empty when no medium is installed. */
    Optional<RduStack> contents();
    long capacity();
    long insert(RduStack offered, boolean simulate);
    long extract(RduStack requested, boolean simulate);
}
