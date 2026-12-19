package dev.oriontech.neoforge.validationmixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.oriontech.neoforge.validation.SectionWatch;
import dev.oriontech.neoforge.validation.WatchedSection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelChunkSection.class)
public abstract class ValidationSectionMixin implements WatchedSection {
    @Unique private SectionWatch orionstech$sectionWatch;
    @Override public SectionWatch orionstech$watch() { return orionstech$sectionWatch; }
    @Override public void orionstech$watch(SectionWatch watch) { orionstech$sectionWatch=watch; }

    @ModifyExpressionValue(method="setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
            at={@At(value="INVOKE", target="Lnet/minecraft/world/level/chunk/PalettedContainer;getAndSet(IIILjava/lang/Object;)Ljava/lang/Object;"),
                    @At(value="INVOKE", target="Lnet/minecraft/world/level/chunk/PalettedContainer;getAndSetUnchecked(IIILjava/lang/Object;)Ljava/lang/Object;")},
            require=2, allow=2)
    private Object orionstech$recordExchange(Object previous,int x,int y,int z,BlockState state) {
        SectionWatch watch=orionstech$sectionWatch;
        if (watch!=null && previous!=state) watch.changed(x,y,z,false);
        return previous;
    }
}
