package dev.oriontech.neoforge.mixin;

import dev.gridengineering.registry.ModContent;
import dev.oriontech.neoforge.wire.CupronickelWireBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GE의 저장/네트워크 BE를 새 OT 전선에서도 정상적으로 복원한다. */
@Mixin(BlockEntityType.class)
public abstract class OrionWireEntityTypeMixin {
    @Inject(method="isValid",at=@At("HEAD"),cancellable=true)
    private void orionstech$validWire(BlockState state,CallbackInfoReturnable<Boolean> callback){
        if((state.getBlock() instanceof CupronickelWireBlock||state.getBlock() instanceof dev.oriontech.neoforge.wire.SilverWireBlock||state.getBlock() instanceof dev.oriontech.neoforge.wire.AdvancedWireBlock)&&(Object)this==ModContent.WIRE_BLOCK_ENTITY.get())callback.setReturnValue(true);
    }
}
