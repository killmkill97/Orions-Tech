package dev.spacedcore.space;

/** Vanilla ambience families reused by dynamically created planet dimensions. */
public enum PlanetEnvironment {
    OVERWORLD("overworld"),
    NETHER("nether"),
    END("end");

    private final String id;

    PlanetEnvironment(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public static PlanetEnvironment byOrdinal(int ordinal) {
        PlanetEnvironment[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : OVERWORLD;
    }

    public static PlanetEnvironment byId(String id) {
        if (id != null) {
            for (PlanetEnvironment environment : values()) {
                if (environment.id.equalsIgnoreCase(id)) {
                    return environment;
                }
            }
        }
        return OVERWORLD;
    }
}
