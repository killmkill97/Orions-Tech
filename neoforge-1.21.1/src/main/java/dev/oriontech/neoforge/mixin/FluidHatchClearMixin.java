package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.menu.FluidHatchMenu;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.oriontech.neoforge.menu.FluidClearTarget;
import org.spongepowered.asm.mixin.*;

/** 기존 Kmutliblock 메뉴의 실제 저장 해치만 연결한다. 필터 슬롯은 제외한다. */
@Mixin(FluidHatchMenu.class)
public abstract class FluidHatchClearMixin implements FluidClearTarget.Menu {
    @Shadow @Final private FluidHatchBlockEntity fluidHatch;
    @Override public FluidClearTarget fluidClearTarget(int slot){return slot==0&&fluidHatch!=null&&!fluidHatch.isRemoved()?FluidClearTarget.tank(fluidHatch,fluidHatch.getFluidHandler()):null;}
}
