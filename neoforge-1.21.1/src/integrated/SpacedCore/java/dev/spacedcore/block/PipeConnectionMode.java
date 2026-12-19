package dev.spacedcore.block;

/**
 * Per-side manual connection state for fluid pipes.
 *
 * <p>CONNECTED follows neighboring pipes and fluid handlers, EXTENDED draws a real pipe arm into
 * air, and DISCONNECTED blocks a side even when something connectable is present.</p>
 */
public enum PipeConnectionMode {
    CONNECTED("connected"),
    EXTENDED("extended"),
    DISCONNECTED("disconnected");

    private final String id;

    PipeConnectionMode(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public PipeConnectionMode next() {
        return switch (this) {
            case CONNECTED -> DISCONNECTED;
            case EXTENDED -> DISCONNECTED;
            case DISCONNECTED -> CONNECTED;
        };
    }

    public static PipeConnectionMode byId(String id) {
        if ("forced".equals(id) || "extended".equals(id)) {
            return EXTENDED;
        }
        if ("auto".equals(id)) {
            return CONNECTED;
        }
        if ("disabled".equals(id)) {
            return DISCONNECTED;
        }
        for (PipeConnectionMode mode : values()) {
            if (mode.id.equals(id)) {
                return mode;
            }
        }
        return CONNECTED;
    }
}
