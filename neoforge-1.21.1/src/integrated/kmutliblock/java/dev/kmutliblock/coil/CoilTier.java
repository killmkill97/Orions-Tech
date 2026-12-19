package dev.kmutliblock.coil;

import java.util.List;
import java.util.Locale;

/** Ordered coil ladder used by coil-based multiblock machines. */
public final class CoilTier {
    private static final List<Definition> DEFINITIONS = List.of(
            new Definition("copper", "LV"),
            new Definition("cupronickel", "MV"),
            new Definition("electrum", "HV"),
            new Definition("kanthal", "EV"),
            new Definition("nichrome", "IV"),
            new Definition("hss_g", "LuV")
    );
    private static final List<String> ORDER = DEFINITIONS.stream().map(Definition::materialId).toList();

    private CoilTier() {
    }

    public static List<Definition> definitions() {
        return DEFINITIONS;
    }

    public static String lowestId() {
        return ORDER.getFirst();
    }

    public static int indexOf(String id) {
        String normalized = normalize(id);
        int index = ORDER.indexOf(normalized);
        if (index < 0) {
            throw new IllegalArgumentException("Unknown Kmutliblock coil tier: " + id);
        }
        return index;
    }

    public static int bonusLevels(String actualId, String requiredId) {
        return indexOf(actualId) - indexOf(requiredId);
    }

    public static boolean satisfies(String actualId, String requiredId) {
        return bonusLevels(actualId, requiredId) >= 0;
    }

    public static String normalize(String id) {
        String value = id.trim().toLowerCase(Locale.ROOT);
        int namespaceSeparator = value.indexOf(':');
        if (namespaceSeparator >= 0) {
            value = value.substring(namespaceSeparator + 1);
        }
        if (value.endsWith("_coil")) {
            value = value.substring(0, value.length() - "_coil".length());
        }
        return value;
    }

    public static List<String> orderedIds() {
        return ORDER;
    }

    public record Definition(String materialId, String tierName) {
    }
}
