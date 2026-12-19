package dev.spacedcore.worldgen;

import dev.spacedcore.material.NFMaterial;

/** Rock type carrying a SpacedCore ore deposit. */
public enum OreHost {
    STONE("", "stone"),
    NETHER("nether_", "nether"),
    END("end_", "end"),
    REGOLITH("regolith_", "regolith");

    private final String registryPrefix;
    private final String id;

    OreHost(String registryPrefix, String id) {
        this.registryPrefix = registryPrefix;
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public String blockId(NFMaterial material) {
        return this.registryPrefix + material.id() + "_ore";
    }

    public static OreHost byId(String id) {
        for (OreHost host : values()) {
            if (host.id.equals(id)) {
                return host;
            }
        }
        return STONE;
    }
}
