package dev.kmutliblock.multiblock;

public record VariableDefinition(String id, VariableType type, Object defaultValue) {
    public VariableDefinition {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Variable id must not be blank");
        defaultValue = type.normalize(defaultValue);
    }
}
