package dev.spacedcore.space;

/** Validation shared by every user-defined celestial display name. */
public final class SpaceDisplayName {
    public static final int MAX_LENGTH = 32;

    private SpaceDisplayName() {
    }

    public static String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        int count = 0;
        for (int index = 0; index < value.length() && count < MAX_LENGTH;) {
            int codePoint = value.codePointAt(index);
            index += Character.charCount(codePoint);
            if (codePoint == '\u00A7' || Character.isISOControl(codePoint)) {
                continue;
            }
            result.appendCodePoint(codePoint);
            count++;
        }
        return result.toString().trim();
    }
}
