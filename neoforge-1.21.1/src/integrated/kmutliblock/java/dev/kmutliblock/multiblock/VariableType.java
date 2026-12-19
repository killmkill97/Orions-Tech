package dev.kmutliblock.multiblock;

public enum VariableType {
    BOOLEAN, INT, LONG, DOUBLE, STRING;

    public static VariableType parse(String name) {
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "boolean" -> BOOLEAN;
            case "int" -> INT;
            case "long" -> LONG;
            case "double" -> DOUBLE;
            case "string" -> STRING;
            default -> throw new IllegalArgumentException("Unsupported multiblock variable type: " + name);
        };
    }

    public Object normalize(Object value) {
        return switch (this) {
            case BOOLEAN -> value instanceof Boolean bool ? bool : Boolean.parseBoolean(String.valueOf(value));
            case INT -> value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
            case LONG -> value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
            case DOUBLE -> value instanceof Number number ? number.doubleValue() : Double.parseDouble(String.valueOf(value));
            case STRING -> String.valueOf(value);
        };
    }
}
