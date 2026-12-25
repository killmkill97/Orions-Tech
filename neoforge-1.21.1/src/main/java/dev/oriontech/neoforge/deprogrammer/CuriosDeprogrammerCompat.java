package dev.oriontech.neoforge.deprogrammer;

import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Curios is optional; reflection keeps the base mod loadable without its API. */
public final class CuriosDeprogrammerCompat {
    private static final String CURIOS_MOD_ID = "curios";
    private static final Api API = Api.load();
    private static final Predicate<ItemStack> OCCUPIED = stack -> !stack.isEmpty();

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

    /** Live stacks from active equipment slots only. Curios excludes disabled and cosmetic slots. */
    public static List<ItemStack> equippedItems(Player player) {
        if (API.findCurios == null || ModList.get() == null || !ModList.get().isLoaded(CURIOS_MOD_ID))
            return List.of();
        try {
            Object handler = unwrap(API.getInventory.invoke(null, player));
            if (handler == null || !(API.findCurios.invoke(handler, OCCUPIED) instanceof List<?> slots)
                    || slots.isEmpty()) return List.of();
            var items = new ArrayList<ItemStack>(slots.size());
            for (Object slot : slots) {
                if (API.stack.invoke(slot) instanceof ItemStack stack && !stack.isEmpty()) items.add(stack);
            }
            return items;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return List.of();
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

    private record Api(Method getInventory, Method findFirstCurio, Method findCurios, Method stack) {
        private static Api load() {
            try {
                ClassLoader loader = CuriosDeprogrammerCompat.class.getClassLoader();
                Class<?> curiosApi = Class.forName("top.theillusivec4.curios.api.CuriosApi", false, loader);
                Class<?> inventoryApi = Class.forName(
                        "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler", false, loader);
                Method getInventory = curiosApi.getMethod("getCuriosInventory", LivingEntity.class);
                Method findFirst = inventoryApi.getMethod("findFirstCurio", Item.class);
                try {
                    Class<?> result = Class.forName("top.theillusivec4.curios.api.SlotResult", false, loader);
                    return new Api(getInventory, findFirst, inventoryApi.getMethod("findCurios", Predicate.class),
                            result.getMethod("stack"));
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    return new Api(getInventory, findFirst, null, null);
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return new Api(null, null, null, null);
            }
        }
    }
}
