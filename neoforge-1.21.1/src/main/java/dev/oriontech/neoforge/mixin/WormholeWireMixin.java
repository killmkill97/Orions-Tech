package dev.oriontech.neoforge.mixin;

import dev.gridengineering.block.WireBlock;
import dev.gridengineering.block.entity.WireBlockEntity;
import dev.oriontech.neoforge.wormhole.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(WireBlock.class)
public abstract class WormholeWireMixin {
    @Inject(method="canConnect",at=@At("HEAD"),cancellable=true,remap=false)
    private static void orionstech$wormhole(BlockGetter getter,BlockPos pos,Direction direction,BlockPos neighbor,BlockState state,CallbackInfoReturnable<Boolean> ci){
        if(getter instanceof Level level&&WormholeLinks.surface(level,neighbor,direction.getOpposite()))ci.setReturnValue(!(level.getBlockEntity(pos) instanceof WireBlockEntity wire)||!wire.isSideCut(direction));
    }
    @Inject(method="refreshConnections",at=@At("RETURN"),remap=false)
    private static void orionstech$changed(Level level,BlockPos pos,CallbackInfo ci){if(level instanceof ServerLevel server)WormholePower.touch(server,pos);}
}
