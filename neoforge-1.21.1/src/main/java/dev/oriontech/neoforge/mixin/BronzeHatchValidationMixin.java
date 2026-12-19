package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.hatch.BronzeHatchRules;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiblockValidator.class)
public abstract class BronzeHatchValidationMixin {
    @Inject(method="validate(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Ldev/kmutliblock/multiblock/MachineDefinition;Ldev/kmutliblock/multiblock/StructureDefinition;)Ldev/kmutliblock/multiblock/MultiblockScanResult;",at=@At("RETURN"),cancellable=true,remap=false)
    private static void orionstech$bronzeRestriction(ServerLevel level,BlockPos pos,Direction facing,MachineDefinition machine,StructureDefinition structure,CallbackInfoReturnable<MultiblockScanResult> callback){
        callback.setReturnValue(BronzeHatchRules.restrict(level,pos,facing,machine,structure,callback.getReturnValue()));
    }
}
