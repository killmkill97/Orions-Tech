package dev.oriontech.neoforge.validationmixin;

import dev.oriontech.neoforge.laser.LaserNetwork;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
public abstract class LaserChunkStatusMixin {
    @Shadow @Final private ServerLevel level;

    // A ticket can bring a pending unload back to FULL without constructing a new LevelChunk.
    @Inject(method = "onFullChunkStatusChange", at = @At("RETURN"))
    private void orionstech$laserChunkStatus(ChunkPos pos, FullChunkStatus status, CallbackInfo ci) {
        LaserNetwork.chunkChanged(level, pos.toLong());
    }
}
