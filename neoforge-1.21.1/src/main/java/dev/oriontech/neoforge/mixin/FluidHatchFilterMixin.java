package dev.oriontech.neoforge.mixin;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.oriontech.neoforge.filter.FluidFilters;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Native fill calls isFluidValid for both simulation and execution. Keep the native role/filter checks. */
@Mixin(targets="dev.kmutliblock.block.entity.FluidHatchBlockEntity$HatchTank",remap=false)
public abstract class FluidHatchFilterMixin{
    @Shadow @Final private FluidHatchBlockEntity this$0;
    @Inject(method="isFluidValid",at=@At("RETURN"),cancellable=true)
    private void orionstech$filter(int slot,FluidStack fluid,CallbackInfoReturnable<Boolean> result){if(result.getReturnValueZ()&&!FluidFilters.allows(this$0,0,fluid))result.setReturnValue(false);}
}
