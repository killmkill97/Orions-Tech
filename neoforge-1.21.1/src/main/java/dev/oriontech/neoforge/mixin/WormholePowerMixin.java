package dev.oriontech.neoforge.mixin;

import dev.gridengineering.energy.WireEnergyTransfer;
import dev.oriontech.neoforge.wormhole.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** 웜홀, OT 전력망 제어기 또는 과전류 퓨즈에 닿는 전선망만 확장 경로를 사용한다. */
@Mixin(WireEnergyTransfer.class)
public abstract class WormholePowerMixin {
    @Inject(method="tickFromWire",at=@At("HEAD"),cancellable=true,remap=false)
    private static void orionstech$tick(ServerLevel level,BlockPos pos,BlockState state,CallbackInfo ci){if(WormholePower.handles(level,pos)){WormholePower.tickFromWire(level,new PowerNode(level,pos),state);ci.cancel();}}
    @Inject(method="simulateWireNetworkAccepted",at=@At("HEAD"),cancellable=true,remap=false)
    private static void orionstech$simulate(ServerLevel level,BlockPos wire,BlockPos source,long amount,long voltage,CallbackInfoReturnable<Long> ci){if(WormholePower.handles(level,wire))ci.setReturnValue(WormholePower.simulateWireNetworkAccepted(level,new PowerNode(level,wire),new PowerNode(level,source),amount,voltage));}
    @Inject(method="isPowerFlowing",at=@At("HEAD"),cancellable=true,remap=false)
    private static void orionstech$flowing(ServerLevel level,BlockPos pos,CallbackInfoReturnable<Boolean> ci){if(WormholePower.handles(level,pos))ci.setReturnValue(WormholePower.isPowerFlowing(level,new PowerNode(level,pos)));}
    @Inject(method="inspectNetwork",at=@At("HEAD"),cancellable=true,remap=false)
    private static void orionstech$inspect(ServerLevel level,BlockPos pos,CallbackInfoReturnable<WireEnergyTransfer.NetworkSnapshot> ci){if(WormholePower.handles(level,pos))ci.setReturnValue(WormholePower.inspectNative(level,pos));}
}
