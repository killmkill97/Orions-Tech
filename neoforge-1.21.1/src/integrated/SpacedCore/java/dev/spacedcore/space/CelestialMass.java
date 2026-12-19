package dev.spacedcore.space;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/** Overflow-safe celestial mass calculations. The canonical runtime unit is kilograms. */
public final class CelestialMass {
    public static final BigInteger EARTH_MASS_KILOGRAMS = new BigInteger("5972200000000000000000000");
    public static final BigInteger SOLAR_MASS_KILOGRAMS = new BigInteger("1988470000000000000000000000000");

    private CelestialMass() {
    }

    public static BigInteger fromSolarMass(double solarMass) {
        return scale(SOLAR_MASS_KILOGRAMS, solarMass);
    }

    /** Uses M/MEarth = surfaceGravityG * radiusEarths^2. */
    public static BigInteger fromPlanetParameters(int gravityMilliG, double radiusEarths) {
        double earthMasses = Math.max(0.0D, gravityMilliG / 1_000.0D)
                * Math.max(0.0D, radiusEarths) * Math.max(0.0D, radiusEarths);
        return scale(EARTH_MASS_KILOGRAMS, earthMasses);
    }

    /** Fallback for satellites without stored gravity; assumes roughly Earth-like bulk density. */
    public static BigInteger fromMoonRadius(double radiusEarths) {
        double radius = Math.max(0.0D, radiusEarths);
        return scale(EARTH_MASS_KILOGRAMS, radius * radius * radius);
    }

    public static BigInteger parseKilograms(String value) {
        try {
            return sanitize(new BigInteger(value));
        } catch (RuntimeException ignored) {
            return BigInteger.ZERO;
        }
    }

    public static BigInteger sanitize(BigInteger kilograms) {
        return kilograms == null || kilograms.signum() < 0 ? BigInteger.ZERO : kilograms;
    }

    public static String formatCount(BigInteger value) {
        String digits = sanitize(value).toString();
        if (digits.length() <= 12) {
            return digits;
        }
        String fraction = digits.substring(1, Math.min(4, digits.length()));
        return digits.charAt(0) + (fraction.isEmpty() ? "" : "." + fraction) + "e" + (digits.length() - 1);
    }

    private static BigInteger scale(BigInteger base, double multiplier) {
        if (!Double.isFinite(multiplier) || multiplier <= 0.0D) {
            return BigInteger.ZERO;
        }
        return new BigDecimal(base)
                .multiply(BigDecimal.valueOf(multiplier))
                .setScale(0, RoundingMode.HALF_UP)
                .toBigInteger();
    }

    public enum Unit {
        KILOGRAM("kg", BigInteger.ONE),
        TONNE("t", BigInteger.valueOf(1_000L)),
        KILOTONNE("kt", BigInteger.valueOf(1_000_000L)),
        MEGATONNE("Mt", BigInteger.valueOf(1_000_000_000L)),
        GIGATONNE("Gt", BigInteger.valueOf(1_000_000_000_000L)),
        EARTH_MASS("M⊕", EARTH_MASS_KILOGRAMS),
        SOLAR_MASS("M☉", SOLAR_MASS_KILOGRAMS);

        private final String symbol;
        private final BigInteger kilograms;

        Unit(String symbol, BigInteger kilograms) {
            this.symbol = symbol;
            this.kilograms = kilograms;
        }

        public Unit next() {
            Unit[] values = values();
            return values[(this.ordinal() + 1) % values.length];
        }

        public String format(BigInteger massKilograms) {
            BigInteger mass = sanitize(massKilograms);
            BigDecimal value = new BigDecimal(mass).divide(new BigDecimal(this.kilograms), 3, RoundingMode.HALF_UP);
            String plain = value.stripTrailingZeros().toPlainString();
            int integerDigits = plain.indexOf('.');
            integerDigits = integerDigits < 0 ? plain.length() : integerDigits;
            if (integerDigits > 12) {
                String digits = mass.divide(this.kilograms).abs().toString();
                if (digits.equals("0")) {
                    return "0 " + this.symbol;
                }
                String fraction = digits.length() > 1
                        ? "." + digits.substring(1, Math.min(4, digits.length()))
                        : "";
                return digits.charAt(0) + fraction + "e" + (digits.length() - 1) + " " + this.symbol;
            }
            return plain + " " + this.symbol;
        }
    }
}
