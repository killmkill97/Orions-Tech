package dev.oriontech.neoforge.mixin;

import dev.gridengineering.block.WireBlock;
import dev.gridengineering.wire.WireDefinition;
import dev.oriontech.neoforge.wire.CupronickelWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GE 내부의 공통 전압/감전/손실 경로에도 OT 고정 전선 명세를 공급한다. */
@Mixin(WireBlock.class)
public abstract class OrionWireDefinitionMixin {
    @Inject(method="fixedDefinition",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$definition(CallbackInfoReturnable<WireDefinition> callback){
        if((Object)this instanceof CupronickelWireBlock)callback.setReturnValue(CupronickelWireBlock.DEFINITION);
        if((Object)this instanceof dev.oriontech.neoforge.wire.AdvancedWireBlock wire)callback.setReturnValue(wire.definition());
    }
}
