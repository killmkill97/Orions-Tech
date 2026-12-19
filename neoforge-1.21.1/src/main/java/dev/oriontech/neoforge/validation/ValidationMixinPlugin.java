package dev.oriontech.neoforge.validation;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Early opt-out must not initialize Minecraft classes. */
public final class ValidationMixinPlugin implements IMixinConfigPlugin {
    public boolean shouldApplyMixin(String target,String mixin) { return !Boolean.getBoolean("orionstech.validation.disabled"); }
    public void onLoad(String pkg) {}
    public String getRefMapperConfig() { return null; }
    public void acceptTargets(Set<String> targets,Set<String> other) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
    public void postApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
}
