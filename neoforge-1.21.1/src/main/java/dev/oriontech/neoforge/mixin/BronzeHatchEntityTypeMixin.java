package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.registry.ApiContent;
import dev.oriontech.neoforge.hatch.BronzeHatchRules;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityType.class)
public abstract class BronzeHatchEntityTypeMixin {
    @Inject(method="isValid",at=@At("HEAD"),cancellable=true)
    private void orionstech$bronzeType(BlockState state,CallbackInfoReturnable<Boolean> callback){
        if(state.getBlock() instanceof dev.kmutliblock.block.FluidHatchBlock&&BronzeHatchRules.isBronze(state.getBlock())&&(Object)this==ApiContent.FLUID_HATCH_BLOCK_ENTITY.get())callback.setReturnValue(true);
    }
}
