package dev.oriontech.neoforge.deprogrammer;

import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.Optional;

/** Curios is optional; reflection keeps the base mod loadable without its API. */
public final class CuriosDeprogrammerCompat {
    private static final String CURIOS_MOD_ID = "curios";
    private static final Api API = Api.load();

    private CuriosDeprogrammerCompat() {}

    static boolean isEquipped(Player player) {
        return isEquipped(player,ModItems.HOSTILE_ENTITY_DEPROGRAMMER.get());
    }

    public static boolean isEquipped(Player player,Item item) {
        if (ModList.get()==null || !ModList.get().isLoaded(CURIOS_MOD_ID) || API.getInventory == null || API.findFirstCurio == null) return false;
        try {
            Object handler = unwrap(API.getInventory.invoke(null, player));
            if (handler == null) return false;
            Object result = API.findFirstCurio.invoke(handler, item);
            return unwrap(result) != null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static Object unwrap(Object value) throws ReflectiveOperationException {
        if (value == null) return null;
        if (value instanceof Optional<?> optional) return optional.orElse(null);

        // Curios 1.21.x exposes Optional; accept LazyOptional too for compatible ports.
        try {
            Object resolved = value.getClass().getMethod("resolve").invoke(value);
            if (resolved instanceof Optional<?> optional) return optional.orElse(null);
            if (resolved != null) return resolved;
        } catch (NoSuchMethodException ignored) {
            // Not a LazyOptional implementation.
        }
        try {
            Method isPresent = value.getClass().getMethod("isPresent");
            if (!Boolean.TRUE.equals(isPresent.invoke(value))) return null;
            return value.getClass().getMethod("orElse", Object.class).invoke(value, new Object[]{null});
        } catch (NoSuchMethodException ignored) {
            return value;
        }
    }

    private record Api(Method getInventory, Method findFirstCurio) {
        private static Api load() {
            try {
                ClassLoader loader = CuriosDeprogrammerCompat.class.getClassLoader();
                Class<?> curiosApi = Class.forName("top.theillusivec4.curios.api.CuriosApi", false, loader);
                Class<?> inventoryApi = Class.forName(
                        "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler", false, loader);
                return new Api(
                        curiosApi.getMethod("getCuriosInventory", LivingEntity.class),
                        inventoryApi.getMethod("findFirstCurio", Item.class));
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return new Api(null, null);
            }
        }
    }
}
