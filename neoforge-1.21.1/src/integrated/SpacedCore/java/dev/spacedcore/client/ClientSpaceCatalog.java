package dev.spacedcore.client;

import dev.spacedcore.space.SolarSystemCatalog;
import dev.spacedcore.space.SpaceCatalogSnapshot;

/** Latest server-synchronized catalog used by the observatory screen. */
public final class ClientSpaceCatalog {
    private static volatile SpaceCatalogSnapshot catalog =
            new SpaceCatalogSnapshot(java.util.List.of(SolarSystemCatalog.snapshot()));
    private static volatile long updatedAtMillis = System.currentTimeMillis();

    private ClientSpaceCatalog() {
    }

    public static SpaceCatalogSnapshot get() {
        return catalog;
    }

    public static long updatedAtMillis() {
        return updatedAtMillis;
    }

    public static void set(SpaceCatalogSnapshot newCatalog) {
        catalog = newCatalog == null || newCatalog.systems().isEmpty()
                ? new SpaceCatalogSnapshot(java.util.List.of(SolarSystemCatalog.snapshot()))
                : newCatalog;
        updatedAtMillis = System.currentTimeMillis();
    }
}
