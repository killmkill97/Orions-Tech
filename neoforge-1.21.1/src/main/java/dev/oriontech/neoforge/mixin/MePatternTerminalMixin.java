package dev.oriontech.neoforge.mixin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.level.ServerPlayer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
/** Optional target: no AE2 classes appear in the common callback signature. */
@Pseudo
@Mixin(targets="appeng.menu.implementations.PatternAccessTermMenu",remap=false)
public abstract class MePatternTerminalMixin {
    @Shadow @Final private Long2ObjectOpenHashMap<?> byId;
    @Inject(method="doAction",at=@At("HEAD"),cancellable=true)
    private void orionstech$protectPattern(ServerPlayer player,@Coerce Object action,int slot,long id,CallbackInfo ci){if(dev.oriontech.neoforge.me.ae2.AePatternTerminalGuard.guard(byId.get(id),player,((Enum<?>)action).name(),slot))ci.cancel();}
}
