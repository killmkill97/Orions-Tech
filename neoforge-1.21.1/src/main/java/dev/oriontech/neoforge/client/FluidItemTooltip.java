package dev.oriontech.neoforge.client;

import dev.oriontech.common.OrionTech;
import dev.spacedcore.item.GasBucketItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.minecraft.network.chat.Component;
import dev.oriontech.neoforge.registry.ModTanks;
import dev.oriontech.neoforge.tank.FluidTankBlock;
import java.util.Locale;

/** 커서에 든 양동이 등 유체 용기의 아이템 툴팁에도 온도를 표시한다. */
@EventBusSubscriber(modid=OrionTech.MOD_ID,value=Dist.CLIENT)
public final class FluidItemTooltip {
    private FluidItemTooltip() {}

    @SubscribeEvent
    public static void addTemperature(ItemTooltipEvent event) {
        var stack=event.getItemStack();
        if (stack.getItem() instanceof GasBucketItem) return;
        int capacity=FluidTankBlock.itemCapacity(stack);
        if(capacity>0) {
            var content=stack.get(ModTanks.CONTENT.get());
            var fluid=content==null?net.neoforged.neoforge.fluids.FluidStack.EMPTY:content.copy();
            if(!fluid.isEmpty())event.getToolTip().add(Component.translatable("tooltip.orionstech.fluid_tank.fluid",fluid.getHoverName()));
            event.getToolTip().add(Component.translatable("tooltip.orionstech.fluid_tank.amount",
                    String.format(Locale.ROOT,"%,d",fluid.getAmount()),String.format(Locale.ROOT,"%,d",capacity)));
            if(!fluid.isEmpty())event.getToolTip().add(FluidTooltip.temperature(fluid));
            return;
        }
        FluidUtil.getFluidContained(stack).filter(fluid->!fluid.isEmpty()).ifPresent(fluid->event.getToolTip().add(FluidTooltip.temperature(fluid)));
    }
}
