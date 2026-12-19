package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.substation.SubstationChunkRevision;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class SubstationChunkRevisionMixin implements SubstationChunkRevision {
    @Unique private long orionstech$revision;

    @Override public long orionstech$blockRevision() { return orionstech$revision; }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void orionstech$trackChange(BlockPos pos, BlockState state, boolean moving,
                                        CallbackInfoReturnable<BlockState> result) {
        if (result.getReturnValue() != null) orionstech$revision++;
    }
}
