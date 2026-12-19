package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.voidfluidstorage.FluidStorageWireSafety;
import dev.oriontech.neoforge.voidstorage.StorageWireSafety;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Optional AE2 MEStorage bridge. AE2 remains a runtime-optional mod. */
public final class SuperStorageAe2 {
    private SuperStorageAe2() {}

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void register(RegisterCapabilitiesEvent event) {
        if (!net.neoforged.fml.ModList.get().isLoaded("ae2")) return;
        registerChest(event);
        registerTank(event);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void registerChest(RegisterCapabilitiesEvent event) {
        try {
            BlockCapability capability = (BlockCapability)Class.forName("appeng.api.AECapabilities").getField("ME_STORAGE").get(null);
            Class<?> api = Class.forName("appeng.api.storage.MEStorage");
            Class<?> itemKey = Class.forName("appeng.api.stacks.AEItemKey");
            Class<?> aeKey = Class.forName("appeng.api.stacks.AEKey");
            Class<?> counter = Class.forName("appeng.api.stacks.KeyCounter");
            Method of = itemKey.getMethod("of", ItemStack.class);
            Method toStack = itemKey.getMethod("toStack");
            Method add = counter.getMethod("add", aeKey, long.class);
            event.registerBlockEntity(capability, dev.oriontech.neoforge.registry.ModSuperStorage.CHEST_ENTITY.get(), (be, side) -> {
                SuperChestBlockEntity chest = (SuperChestBlockEntity)be;
                return Proxy.newProxyInstance(api.getClassLoader(), new Class[]{api}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("toString")) return "OT Super Chest MEStorage";
                    if (name.equals("hashCode")) return System.identityHashCode(proxy);
                    if (name.equals("equals")) return proxy == args[0];
                    if (name.equals("getDescription")) return chest.getBlockState().getBlock().getName();
                    if (name.equals("getAvailableStacks")) {
                        Object out = args == null || args.length == 0 ? counter.getConstructor().newInstance() : args[0];
                        ItemStack key = chest.storedItem();
                        if (!key.isEmpty() && chest.storedCount() > 0
                                && StorageWireSafety.roundtrip(key, chest.getLevel().registryAccess())) {
                            add.invoke(out, of.invoke(null, key), (long)chest.storedCount());
                        }
                        return method.getReturnType() == void.class ? null : out;
                    }
                    if (name.equals("insert") || name.equals("extract")) {
                        if (!itemKey.isInstance(args[0])) return 0L;
                        ItemStack key = (ItemStack)toStack.invoke(args[0]);
                        long amount = (Long)args[1];
                        if (amount <= 0 || !StorageWireSafety.roundtrip(key, chest.getLevel().registryAccess())) return 0L;
                        boolean simulate = !((Enum<?>)args[2]).name().equals("MODULATE");
                        return name.equals("insert") ? chest.insertAmount(key, amount, simulate)
                                : chest.extractAmount(key, amount, simulate);
                    }
                    if (name.equals("isPreferredStorageFor")) return false;
                    if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args == null ? new Object[0] : args);
                    throw new UnsupportedOperationException(method.toString());
                });
            });
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unsupported installed AE2 MEStorage API", exception);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void registerTank(RegisterCapabilitiesEvent event) {
        try {
            BlockCapability capability = (BlockCapability)Class.forName("appeng.api.AECapabilities").getField("ME_STORAGE").get(null);
            Class<?> api = Class.forName("appeng.api.storage.MEStorage");
            Class<?> fluidKey = Class.forName("appeng.api.stacks.AEFluidKey");
            Class<?> aeKey = Class.forName("appeng.api.stacks.AEKey");
            Class<?> counter = Class.forName("appeng.api.stacks.KeyCounter");
            Method of = fluidKey.getMethod("of", net.neoforged.neoforge.fluids.FluidStack.class);
            Method toStack = fluidKey.getMethod("toStack", int.class);
            Method add = counter.getMethod("add", aeKey, long.class);
            event.registerBlockEntity(capability, dev.oriontech.neoforge.registry.ModSuperStorage.TANK_ENTITY.get(), (be, side) -> {
                SuperTankBlockEntity tank = (SuperTankBlockEntity)be;
                return Proxy.newProxyInstance(api.getClassLoader(), new Class[]{api}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("toString")) return "OT Super Tank MEStorage";
                    if (name.equals("hashCode")) return System.identityHashCode(proxy);
                    if (name.equals("equals")) return proxy == args[0];
                    if (name.equals("getDescription")) return tank.getBlockState().getBlock().getName();
                    if (name.equals("getAvailableStacks")) {
                        Object out = args == null || args.length == 0 ? counter.getConstructor().newInstance() : args[0];
                        var fluid = tank.storedFluid();
                        if (!fluid.isEmpty() && FluidStorageWireSafety.roundtrip(fluid, tank.getLevel().registryAccess())) {
                            add.invoke(out, of.invoke(null, fluid), (long)fluid.getAmount());
                        }
                        return method.getReturnType() == void.class ? null : out;
                    }
                    if (name.equals("insert") || name.equals("extract")) {
                        if (!fluidKey.isInstance(args[0])) return 0L;
                        var request = (net.neoforged.neoforge.fluids.FluidStack)toStack.invoke(args[0], 1);
                        long amount = (Long)args[1];
                        if (amount <= 0 || !FluidStorageWireSafety.roundtrip(request, tank.getLevel().registryAccess())
                                || amount > Integer.MAX_VALUE) return 0L;
                        boolean simulate = !((Enum<?>)args[2]).name().equals("MODULATE");
                        if (name.equals("insert")) return (long)tank.handler().fill(request.copyWithAmount((int)amount),
                                simulate ? net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE
                                        : net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                        var drained = tank.handler().drain(request.copyWithAmount((int)amount),
                                simulate ? net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE
                                        : net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                        return (long)drained.getAmount();
                    }
                    if (name.equals("isPreferredStorageFor")) return false;
                    if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args == null ? new Object[0] : args);
                    throw new UnsupportedOperationException(method.toString());
                });
            });
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unsupported installed AE2 MEStorage API", exception);
        }
    }
}
