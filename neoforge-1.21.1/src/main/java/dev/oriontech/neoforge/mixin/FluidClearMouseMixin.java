package dev.oriontech.neoforge.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 프레임 사이에 슬롯을 나갔다 돌아와도 마우스 이동 시점에 확인을 취소한다. */
@Mixin(MouseHandler.class)
public abstract class FluidClearMouseMixin {
    @Inject(method="onMove",at=@At("TAIL"))
    private void orionstech$cancelFluidClear(long window,double x,double y,CallbackInfo callback){
        var mc=Minecraft.getInstance();if(window!=mc.getWindow().getWindow())return;
        dev.oriontech.neoforge.client.FluidClearClient.hover(mc.screen,x*mc.getWindow().getGuiScaledWidth()/mc.getWindow().getScreenWidth(),y*mc.getWindow().getGuiScaledHeight()/mc.getWindow().getScreenHeight());
    }
}
