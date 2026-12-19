package dev.oriontech.neoforge.validationmixin;

import dev.oriontech.neoforge.validation.LoadedChunkAccess;
import dev.oriontech.neoforge.validation.ShadowValidation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

@Mixin(LevelChunk.class)
public abstract class ValidationChunkMixin implements LoadedChunkAccess {
    @Accessor("loaded") public abstract boolean orionstech$isLoaded();

    @ModifyExpressionValue(method="setBlockEntity",at=@At(value="INVOKE",target="Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object orionstech$entityAdded(Object previous,BlockEntity entity) {
        if(previous!=entity) ShadowValidation.entityChanged((LevelChunk)(Object)this,entity.getBlockPos());
        return previous;
    }

    @ModifyExpressionValue(method="removeBlockEntity",at=@At(value="INVOKE",target="Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object orionstech$entityRemoved(Object previous,BlockPos pos) {
        if(previous!=null) ShadowValidation.entityChanged((LevelChunk)(Object)this,pos);
        return previous;
    }
}
