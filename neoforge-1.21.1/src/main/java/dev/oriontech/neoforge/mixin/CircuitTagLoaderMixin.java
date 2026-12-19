package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.compat.CircuitTagCompatibility;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagLoader;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.*;
import java.util.function.Function;

/** 서버/클라이언트에서 실제 아이템 태그를 빌드하기 전에 제한된 호환 처리를 적용한다. */
@Mixin(TagLoader.class)
public abstract class CircuitTagLoaderMixin<T> {
    @Shadow @Final private String directory;
    @Shadow @Final private Function<ResourceLocation,Optional<? extends T>> idToValue;
    @Inject(method="build(Ljava/util/Map;)Ljava/util/Map;",at=@At("HEAD"))
    private void orionstech$circuitReferences(Map<ResourceLocation,List<TagLoader.EntryWithSource>> entries,CallbackInfoReturnable<Map<ResourceLocation,Collection<T>>> callback){
        if(directory.equals("tags/item"))CircuitTagCompatibility.beforeBuild(entries,idToValue);
    }
}
