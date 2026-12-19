package dev.spacedcore.mixin;

import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps queued light work moving while Minecraft drains chunks during server shutdown.
 *
 * <p>The vanilla shutdown loop calls {@link ServerChunkCache#tick(BooleanSupplier, boolean)}
 * with an always-true time budget. An unload action whose save future is not ready resubmits
 * itself to the same queue. When generation or lighting completion also needs the main thread,
 * that queue can therefore loop forever without returning control to the server task pump.
 */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
    private static final long NEOFACTORY_MAX_UNLOAD_DRAIN_NANOS = 2_000_000L;

    @ModifyArg(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ChunkMap;tick(Ljava/util/function/BooleanSupplier;)V"
            ),
            index = 0
    )
    private BooleanSupplier spacedcore$boundUnloadDrain(BooleanSupplier originalBudget) {
        long deadline = System.nanoTime() + NEOFACTORY_MAX_UNLOAD_DRAIN_NANOS;
        return () -> originalBudget.getAsBoolean() && System.nanoTime() < deadline;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void spacedcore$schedulePendingLightWork(
            BooleanSupplier hasTimeLeft,
            boolean tickChunks,
            CallbackInfo callbackInfo
    ) {
        ServerChunkCache chunkSource = (ServerChunkCache) (Object) this;
        chunkSource.getLightEngine().tryScheduleUpdate();
    }
}
