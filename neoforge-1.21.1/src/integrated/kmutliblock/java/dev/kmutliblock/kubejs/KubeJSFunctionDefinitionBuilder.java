package dev.kmutliblock.kubejs;

import dev.latvian.mods.rhino.Function;
import java.util.ArrayList;
import java.util.List;

/** Collects ordered KubeJS action callbacks for one named recipe function. */
public final class KubeJSFunctionDefinitionBuilder {
    private final String id;
    private final List<Function> actions = new ArrayList<>();

    public KubeJSFunctionDefinitionBuilder(String id) {
        this.id = id;
    }

    public KubeJSFunctionDefinitionBuilder action(Function callback) {
        if (callback == null) throw new IllegalArgumentException("Function action callback cannot be null");
        this.actions.add(callback);
        return this;
    }

    public String id() { return this.id; }
    public List<Function> actions() { return List.copyOf(this.actions); }
}
