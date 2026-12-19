package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.bubble.BubbleRuntime;
import dev.oriontech.neoforge.bubble.BubbleSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 벽 블록 없이 물 흐름·자동 설치도 허용 영역 밖에서 새 블록을 만들지 못하게 한다. */
@Mixin(Level.class)
public abstract class BubbleLevelMixin {
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$regionGuard(BlockPos pos,BlockState state,int flags,int recursionLeft,
                                        CallbackInfoReturnable<Boolean> callback) {
        if((Object)this instanceof ServerLevel level&&level.dimension().equals(BubbleRuntime.DIMENSION)) {
            var own=BubbleSavedData.get(level).at(pos.getX(),pos.getZ());
            if(own==null||!own.ownedBlock(pos))callback.setReturnValue(false);
        }
    }
}
