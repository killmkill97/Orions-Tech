package dev.spacedcore.rocket;

import java.util.regex.Pattern;

public final class RocketSpeed {
    public static final int MAX_LENGTH = 24;
    public static final String MAX = "max";
    public static final double LIGHT_SPEED = 299_792_458.0;
    private static final Pattern SPEED = Pattern.compile("(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)[cC]?");

    private RocketSpeed() {}

    /** Whole server ticks for a flight leg. Even an unlimited engine needs one tick to arrive. */
    public static long travelTicks(double distanceMetres, double metresPerTick) {
        if (!Double.isFinite(distanceMetres) || distanceMetres < 0 || !(metresPerTick > 0)) {
            throw new IllegalArgumentException("Invalid travel distance or speed");
        }
        return Math.max(1L, (long) Math.ceil(distanceMetres / metresPerTick));
    }

    /** Positive metres per second, or zero for an invalid edit. */
    public static double parse(String text) {
        if (MAX.equalsIgnoreCase(text)) return Double.POSITIVE_INFINITY;
        if (text.length() > MAX_LENGTH || !SPEED.matcher(text).matches()) return 0;
        boolean light = text.endsWith("c") || text.endsWith("C");
        return light ? Double.parseDouble(text.substring(0, text.length() - 1)) * LIGHT_SPEED
                : Double.parseDouble(text);
    }
}
