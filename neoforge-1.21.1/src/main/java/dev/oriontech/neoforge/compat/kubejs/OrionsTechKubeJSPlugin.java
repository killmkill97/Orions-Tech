package dev.oriontech.neoforge.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.generator.KubeDataGenerator;
import dev.latvian.mods.kubejs.plugin.ClassFilter;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;

/** Loaded only by KubeJS through kubejs.plugins.txt. */
public final class OrionsTechKubeJSPlugin implements KubeJSPlugin {
    static final String EVENT_GROUP = "OrionsTechEvents";
    private static final EventGroup EVENTS = EventGroup.of(EVENT_GROUP);
    private static final EventHandler RECIPES = EVENTS.server("recipes", () -> OrionsTechRecipesEvent.class);

    @Override
    public void registerEvents(EventGroupRegistry registry) {
        registry.register(EVENTS);
    }

    @Override
    public void registerClasses(ClassFilter filter) {
        filter.allow(OrionsTechRecipesEvent.class);
    }

    @Override
    public void generateData(KubeDataGenerator generator) {
        // Both the recipe manager and the multiblock listeners must see the same reload.
        if (RECIPES.hasListeners()) RECIPES.post(new OrionsTechRecipesEvent(generator));
    }
}
