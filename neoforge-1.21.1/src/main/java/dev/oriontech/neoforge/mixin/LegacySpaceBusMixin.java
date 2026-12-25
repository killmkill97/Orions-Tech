package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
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
public abstract class LegacySpaceBusMixin {
    @Inject(method = "loadStatic", at = @At("HEAD"), cancellable = true)
    private static void orionstech$loadSpaceBus(BlockPos pos, BlockState state, CompoundTag tag,
            HolderLookup.Provider registries, CallbackInfoReturnable<BlockEntity> result) {
        // The old entity ID still belongs to data hatches and room bridges. Only convert the aliased bus.
        if (!"orionstech:space_item_bus".equals(tag.getString("id"))
                || !state.is(ApiContent.ITEM_INPUT_BUSES.get(NFVoltageTier.HV).get())) return;
        var bus = ApiContent.ITEM_BUS_BLOCK_ENTITY.get().create(pos, state);
        if (bus != null) {
            bus.loadWithComponents(tag, registries);
            result.setReturnValue(bus);
        }
    }
}
