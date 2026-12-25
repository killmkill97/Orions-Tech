package dev.oriontech.neoforge.pressure;

import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;

/** Closed integer interval. Single-ended recipe expressions exclude the written endpoint. */
public record PressureRequirement(int minimum, int maximum, int perSecond) {
    public PressureRequirement {
        if (minimum < 0 || maximum < minimum || perSecond < 0)
            throw new IllegalArgumentException("Invalid pressure interval or consumption");
    }

    public static PressureRequirement parse(String expression, int perSecond) {
        String range = expression.trim();
        int separator = range.indexOf("..");
        if (separator < 0) {
            int exact = number(range);
            return new PressureRequirement(exact, exact, perSecond);
        }
        String lower = range.substring(0, separator).trim();
        String upper = range.substring(separator + 2).trim();
        if (lower.isEmpty()) return new PressureRequirement(0, number(upper) - 1, perSecond);
        if (upper.isEmpty()) return new PressureRequirement(Math.addExact(number(lower), 1), Integer.MAX_VALUE, perSecond);
        return new PressureRequirement(number(lower), number(upper), perSecond);
    }

    private static int number(String text) {
        if (!text.matches("[0-9]+")) throw new IllegalArgumentException("Expected unsigned integer pressure: " + text);
        return Integer.parseInt(text);
    }

    public static PressureRequirement read(JsonObject json) {
        if (!json.has("pressure")) return null;
        var pressure = GsonHelper.getAsJsonObject(json, "pressure");
        int amount = pressure.has("amount_per_second") ? number(pressure.get("amount_per_second").getAsString()) : 0;
        boolean consume = GsonHelper.getAsBoolean(pressure, "consume", amount > 0);
        if (consume && amount == 0) throw new IllegalArgumentException("Pressure consumption needs a positive amount_per_second");
        return parse(pressure.get("range").getAsString(), consume ? amount : 0);
    }

    public void write(JsonObject json) {
        var pressure = new JsonObject();
        String range = minimum == maximum ? Integer.toString(minimum)
                : maximum == Integer.MAX_VALUE && minimum > 0 ? (minimum - 1) + ".." : minimum + ".." + maximum;
        pressure.addProperty("range", range);
        pressure.addProperty("consume", perSecond > 0);
        pressure.addProperty("amount_per_second", perSecond);
        json.add("pressure", pressure);
    }

    public boolean matches(int amount) {
        return amount >= minimum && amount <= maximum;
    }

    public String label() { return label(minimum, maximum); }

    public static String label(int minimum, int maximum) {
        if (minimum == maximum) return Integer.toString(minimum);
        if (maximum == Integer.MAX_VALUE) return "≥ " + minimum;
        if (minimum == 0) return "≤ " + maximum;
        return minimum + "–" + maximum;
    }
}
