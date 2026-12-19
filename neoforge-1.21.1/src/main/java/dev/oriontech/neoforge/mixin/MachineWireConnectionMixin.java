package dev.oriontech.neoforge.mixin;

import dev.gridengineering.block.WireBlock;
import dev.oriontech.neoforge.compat.MachineWireConnections;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GE의 canConnect가 수행하는 렌치 단절/수동 연장 검사는 그대로 거친다. */
@Mixin(value=WireBlock.class,remap=false)
public abstract class MachineWireConnectionMixin {
    @Inject(method="hasEnergyEndpoint",at=@At("RETURN"),cancellable=true,remap=false)
    private static void orionstech$stableMachineInput(BlockGetter getter,BlockPos pos,Direction side,CallbackInfoReturnable<Boolean> result){
        if(!result.getReturnValueZ()&&MachineWireConnections.supportsInput(getter,pos,side))result.setReturnValue(true);
    }
}
