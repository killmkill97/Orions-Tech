package dev.oriontech.neoforge.mixin;
import dev.gridengineering.energy.PowerEndpointAccess;
import dev.gridengineering.energy.PowerEndpoint;
import dev.oriontech.neoforge.transformer.*;
import net.minecraft.world.level.Level;
import net.minecraft.core.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=PowerEndpointAccess.class,remap=false)
public abstract class TransformerEndpointMixin {
 @Inject(method="find",at=@At("RETURN"),remap=false)
 private static void orionstech$rememberTransformer(Level level,BlockPos pos,Direction side,CallbackInfoReturnable<PowerEndpoint> result){
  if(result.getReturnValue()!=null&&level.getBlockEntity(pos) instanceof TransformerBlockEntity transformer)TransformerCurrentCompatibility.bind(result.getReturnValue(),transformer);
 }
}
