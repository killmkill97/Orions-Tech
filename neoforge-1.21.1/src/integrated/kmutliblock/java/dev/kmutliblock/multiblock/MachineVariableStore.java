package dev.kmutliblock.multiblock;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;

/** Per-controller persistent state. Definitions only own schemas; controllers own values. */
public final class MachineVariableStore {
    private static final String VALUES_TAG = "Values";
    private static final String TYPE_TAG = "Type";
    private static final String VALUE_TAG = "Value";
    private final Map<String, Entry> values = new LinkedHashMap<>();

    public synchronized boolean migrate(Map<String, VariableDefinition> schema) {
        Map<String, Entry> migrated = new LinkedHashMap<>();
        schema.forEach((id, definition) -> {
            Entry previous = this.values.get(id);
            Object value = previous != null && previous.type() == definition.type()
                    ? previous.value() : definition.defaultValue();
            migrated.put(id, new Entry(definition.type(), definition.type().normalize(value)));
        });
        boolean changed = !migrated.equals(this.values);
        if (changed) {
            this.values.clear();
            this.values.putAll(migrated);
        }
        return changed;
    }

    public synchronized Object get(String id) {
        Entry entry = this.values.get(id);
        return entry == null ? null : entry.value();
    }

    public synchronized boolean set(String id, Object value) {
        Entry entry = this.values.get(id);
        if (entry == null) return false;
        try {
            this.values.put(id, new Entry(entry.type(), entry.type().normalize(value)));
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public synchronized CompoundTag save() {
        CompoundTag root = new CompoundTag();
        CompoundTag entries = new CompoundTag();
        this.values.forEach((id, entry) -> {
            CompoundTag tag = new CompoundTag();
            tag.putString(TYPE_TAG, entry.type().name().toLowerCase(java.util.Locale.ROOT));
            switch (entry.type()) {
                case BOOLEAN -> tag.putBoolean(VALUE_TAG, (Boolean) entry.value());
                case INT -> tag.putInt(VALUE_TAG, (Integer) entry.value());
                case LONG -> tag.putLong(VALUE_TAG, (Long) entry.value());
                case DOUBLE -> tag.putDouble(VALUE_TAG, (Double) entry.value());
                case STRING -> tag.putString(VALUE_TAG, (String) entry.value());
            }
            entries.put(id, tag);
        });
        root.put(VALUES_TAG, entries);
        return root;
    }

    public synchronized void load(CompoundTag root) {
        this.values.clear();
        CompoundTag entries = root.getCompound(VALUES_TAG);
        for (String id : entries.getAllKeys()) {
            CompoundTag tag = entries.getCompound(id);
            try {
                VariableType type = VariableType.parse(tag.getString(TYPE_TAG));
                Object value = switch (type) {
                    case BOOLEAN -> tag.getBoolean(VALUE_TAG);
                    case INT -> tag.getInt(VALUE_TAG);
                    case LONG -> tag.getLong(VALUE_TAG);
                    case DOUBLE -> tag.getDouble(VALUE_TAG);
                    case STRING -> tag.getString(VALUE_TAG);
                };
                this.values.put(id, new Entry(type, value));
            } catch (RuntimeException ignored) {
                // Malformed or obsolete entries are dropped; schema migration supplies their defaults.
            }
        }
    }

    private record Entry(VariableType type, Object value) { }
}
