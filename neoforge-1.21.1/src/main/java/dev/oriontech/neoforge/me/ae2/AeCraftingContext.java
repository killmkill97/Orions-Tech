package dev.oriontech.neoforge.me.ae2;

import java.lang.reflect.Field;
import java.util.UUID;

/** Associates synchronous AE2 provider pushes with their owning crafting job. */
public final class AeCraftingContext {
    private static final ThreadLocal<UUID> ACTIVE = new ThreadLocal<>();

    public static UUID enter(Object cpu) {
        UUID previous = ACTIVE.get();
        UUID current = null;
        try {
            Object job = field(cpu, "job");
            if (job != null) {
                Object link = field(job, "link");
                Object value = link == null ? null : link.getClass().getMethod("getCraftingID").invoke(link);
                if (value instanceof UUID id) current = id;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // A missing ID makes the provider reject the push, so AE2 retains its inputs.
        }
        if (current == null) ACTIVE.remove();
        else ACTIVE.set(current);
        return previous;
    }

    public static UUID current() { return ACTIVE.get(); }

    public static void leave(UUID previous) {
        if (previous == null) ACTIVE.remove();
        else ACTIVE.set(previous);
    }

    static Object field(Object object, String name) throws ReflectiveOperationException {
        if (object == null) return null;
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(object);
            } catch (NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(object.getClass().getName() + "." + name);
    }

    private AeCraftingContext() { }
}
