package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.machine.MachineHazards;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class MachineHazardChunkMixin {
    @Inject(method = "setBlockEntity", at = @At("TAIL"))
    private void orionstech$trackMachine(BlockEntity be, CallbackInfo ci) {
        MachineHazards.track(be);
    }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void orionstech$waterContact(BlockPos pos, BlockState state, boolean moving,
                                         CallbackInfoReturnable<BlockState> result) {
        if (result.getReturnValue() != null && !state.getFluidState().isEmpty()
                && ((LevelChunk)(Object)this).getLevel() instanceof ServerLevel level) {
            MachineHazards.waterChanged(level, pos, state);
        }
    }
}
