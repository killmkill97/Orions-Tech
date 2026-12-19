package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.registry.ModLargeChemicalReactor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntity.class)
public abstract class LegacyChemicalReactorMixin {
    @Inject(method = "loadStatic", at = @At("HEAD"), cancellable = true)
    private static void orionstech$upgradeReactor(BlockPos pos, BlockState state, CompoundTag saved,
            HolderLookup.Provider registries, CallbackInfoReturnable<BlockEntity> result) {
        if (!"orionstech:single_machine".equals(saved.getString("id")) || !state.is(ModLargeChemicalReactor.BLOCK.get())) return;
        // The former single-machine factory cannot construct a multiblock controller.
        result.setReturnValue(ModLargeChemicalReactor.ENTITY.get().create(pos, state));
    }
}
