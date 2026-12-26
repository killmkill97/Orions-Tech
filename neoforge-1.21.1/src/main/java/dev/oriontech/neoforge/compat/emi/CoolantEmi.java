package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.oriontech.neoforge.heat.Coolants;
import dev.oriontech.neoforge.heat.Heat;
import dev.oriontech.neoforge.heat.HeatNetworks;
import java.math.BigDecimal;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

public final class CoolantEmi {
    private static volatile Map<Fluid, List<Component>> lines = Map.of();

    public static void receive(Map<String, Coolants.Properties> catalog) {
        var next = new LinkedHashMap<Fluid, List<Component>>();
        catalog.forEach((key, properties) -> BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(key))
                .ifPresent(fluid -> next.put(fluid, describe(properties))));
        if (lines.equals(next)) return;
        lines = Collections.unmodifiableMap(next);
        EbfEmiRefresh.refresh();
    }

    private static String number(double value) {
        return Double.isFinite(value) ? BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() : "—";
    }

    private static List<Component> describe(Coolants.Properties stats) {
        var text = new ArrayList<Component>();
        text.add(Component.translatable("emi.orionstech.coolant.title").withStyle(ChatFormatting.AQUA));
        text.add(Component.translatable("emi.orionstech.coolant.conductivity", number(stats.conductivity())));
        text.add(Component.translatable("emi.orionstech.coolant.specific_heat", number(stats.specificHeat())));
        text.add(Component.translatable("emi.orionstech.coolant.capacity", HeatNetworks.VOLUME, number(stats.capacity(1))));
        if (Double.isFinite(stats.minimum()) || Double.isFinite(stats.maximum()))
            text.add(Component.translatable("monitor.orionstech.limits", number(stats.minimum()), number(stats.maximum())));
        if (Double.isFinite(stats.failure()))
            text.add(Component.translatable("emi.orionstech.coolant.failure", number(stats.failure())));
        return List.copyOf(text);
    }

    static void register(EmiRegistry registry) {
        lines.forEach((fluid, text) -> {
            var key = BuiltInRegistries.FLUID.getKey(fluid);
            var stacks = new ArrayList<EmiIngredient>();
            stacks.add(EmiStack.of(fluid, HeatNetworks.VOLUME));
            if (fluid.getBucket() != Items.AIR) stacks.add(EmiStack.of(fluid.getBucket()));
            stacks.add(EmiStack.of(Heat.PIPE.get()));
            registry.addRecipe(new EmiInfoRecipe(stacks, text, ResourceLocation.fromNamespaceAndPath(
                    "orionstech", "/coolant/" + key.getNamespace() + "/" + key.getPath())));
        });
    }

    private CoolantEmi() {}
}
