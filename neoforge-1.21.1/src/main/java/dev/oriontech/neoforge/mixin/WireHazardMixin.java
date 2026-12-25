package dev.oriontech.neoforge.mixin;

import static dev.oriontech.neoforge.machine.MachineHazardConfig.*;

import dev.gridengineering.energy.PowerEndpoint;
import dev.gridengineering.energy.WireEnergyTransfer;
import dev.oriontech.neoforge.machine.WireHazards;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(value = WireEnergyTransfer.class, remap = false)
public abstract class WireHazardMixin {
    @ModifyArg(method = "transferFromSource", index = 2, at = @At(value = "INVOKE",
            target = "Ldev/gridengineering/energy/LineLossCalculator;calculateLoss(JJJ)J"))
    private static long orionstech$lineLoss(long ppm) {
        return WireHazards.lossCoefficient(ppm);
    }

    // Capture the original scan before ignition invalidates the route. Simulation never reaches either call.
    @Inject(method = "transferFromSource", locals = LocalCapture.CAPTURE_FAILHARD, at = {
            @At(value = "INVOKE", target = "Ldev/gridengineering/energy/WireEnergyTransfer;igniteWire(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Ldev/gridengineering/energy/WireEnergyTransfer$NetworkTickState;)V"),
            @At(value = "INVOKE", target = "Ldev/gridengineering/energy/WireEnergyTransfer;igniteOverloadedWire(Lnet/minecraft/server/level/ServerLevel;Ldev/gridengineering/energy/WireEnergyTransfer$NetworkScan;Ldev/gridengineering/energy/WireEnergyTransfer$NetworkTickState;)V")
    }, require = 3)
    private static void orionstech$shortCircuit(ServerLevel level, BlockPos wire, BlockPos source, PowerEndpoint endpoint,
            @Coerce Object profile, CallbackInfo ci, @Coerce Object network, long potential, @Coerce Object tick,
            long remaining, long[] capacities, long[] loads, long[] allocations) {
        if (!enabled(VIOLENT_SHORT_CIRCUITS) || ((WireTickAccess) tick).orionstech$burned()) return;
        WireHazards.shortCircuit(level, level.getBlockEntity(source), ((WireScanAccess) network).orionstech$sinks(),
                allocations, sink -> level.getBlockEntity(sink.orionstech$pos()));
    }
}
