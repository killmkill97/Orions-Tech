package dev.oriontech.neoforge.mixin;

import dev.gridengineering.wire.WireCutterEvents;
import dev.oriontech.neoforge.tool.MachineToolItem;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** OT 커터는 GE의 1024 속도 하한만 건너뛰고 채굴 보정과 전선 조작은 유지한다. */
@Mixin(WireCutterEvents.class)
public abstract class WireCutterSpeedMixin {
    @Inject(method="onBreakSpeed",at=@At("HEAD"),cancellable=true,remap=false)
    private static void orionstech$useMaterialSpeed(PlayerEvent.BreakSpeed event,CallbackInfo callback){
        if(event.getEntity().getMainHandItem().getItem() instanceof MachineToolItem tool
                &&tool.kind()==MachineToolItem.Kind.WIRE_CUTTER)callback.cancel();
    }
}
