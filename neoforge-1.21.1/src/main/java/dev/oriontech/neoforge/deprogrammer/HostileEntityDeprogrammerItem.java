package dev.oriontech.neoforge.deprogrammer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** 휴대 시 소지자를 적대 AI의 대상으로 삼지 못하게 하는 장치. */
public final class HostileEntityDeprogrammerItem extends Item {
    public HostileEntityDeprogrammerItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.translatable("tooltip.orionstech.hostile_entity_deprogrammer.line1").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tooltip.orionstech.hostile_entity_deprogrammer.line2").withStyle(ChatFormatting.GRAY));
    }
}
