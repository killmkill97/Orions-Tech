package dev.oriontech.neoforge.mixin;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.HolderLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(BlockEntity.class)
public abstract class SlotFilterLoadMixin {
    @Inject(method="loadAdditional",at=@At("HEAD"))
    private void orionstech$reload(CompoundTag tag,HolderLookup.Provider registries,CallbackInfo callback){dev.oriontech.neoforge.filter.SlotFilters.invalidate((BlockEntity)(Object)this);dev.oriontech.neoforge.filter.FluidFilters.invalidate((BlockEntity)(Object)this);}
}
