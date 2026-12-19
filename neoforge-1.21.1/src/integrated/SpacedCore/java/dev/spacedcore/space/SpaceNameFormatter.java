package dev.spacedcore.space;

/** Keeps stable padded save IDs while presenting compact star and planet names to players. */
public final class SpaceNameFormatter {
    private SpaceNameFormatter() {
    }

    public static String displaySystemName(String storedName) {
        if (storedName == null || storedName.length() != 10) {
            return storedName == null ? "" : storedName;
        }
        String prefix = storedName.substring(0, 2);
        String digits = storedName.substring(2);
        if (!isLowercasePrefix(prefix) || !isDigits(digits)) {
            return storedName;
        }
        try {
            return prefix + Integer.parseInt(digits);
        } catch (NumberFormatException ignored) {
            return storedName;
        }
    }

    public static String displayPlanetName(String storedName) {
        if (storedName == null || storedName.length() != 11) {
            return storedName == null ? "" : storedName;
        }
        char suffix = storedName.charAt(10);
        if (suffix < 'a' || suffix > 'z') {
            return storedName;
        }
        return displaySystemName(storedName.substring(0, 10)) + suffix;
    }

    private static boolean isLowercasePrefix(String value) {
        return value.length() == 2
                && value.charAt(0) >= 'a' && value.charAt(0) <= 'z'
                && value.charAt(1) >= 'a' && value.charAt(1) <= 'z';
    }

    private static boolean isDigits(String value) {
        for (int index = 0; index < value.length(); index++) {
            if (value.charAt(index) < '0' || value.charAt(index) > '9') {
                return false;
            }
        }
        return true;
    }
}
