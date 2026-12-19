package dev.kmutliblock.multiblock;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Runtime extensions are keyed by definition ID, not shared machine state. */
public final class MultiblockRuntimeBehaviors {
    private static final Map<ResourceLocation, MultiblockRuntimeBehavior> BEHAVIORS = new HashMap<>();

    private MultiblockRuntimeBehaviors() { }

    public static synchronized void register(ResourceLocation definitionId, MultiblockRuntimeBehavior behavior) {
        if (BEHAVIORS.putIfAbsent(definitionId, behavior) != null) {
            throw new IllegalArgumentException("Runtime behavior already registered: " + definitionId);
        }
    }

    public static synchronized @Nullable MultiblockRuntimeBehavior get(ResourceLocation definitionId) {
        return BEHAVIORS.get(definitionId);
    }
}
