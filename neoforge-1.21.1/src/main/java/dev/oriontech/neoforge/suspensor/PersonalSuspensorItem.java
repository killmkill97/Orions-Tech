package dev.oriontech.neoforge.suspensor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import java.util.List;

public final class PersonalSuspensorItem extends Item {
    public PersonalSuspensorItem(Properties properties){super(properties);}
    @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level,net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand){
        if(player instanceof net.minecraft.server.level.ServerPlayer server)SuspensorPayload.sync(server,true);
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }
    @Override public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context){
        if(context.getPlayer()==null)return net.minecraft.world.InteractionResult.PASS;
        if(context.getPlayer() instanceof net.minecraft.server.level.ServerPlayer player)SuspensorPayload.sync(player,true);
        return net.minecraft.world.InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags){
        lines.add(Component.translatable("tooltip.orionstech.personal_suspensor.fog",
                Component.translatable("tooltip.orionstech.personal_suspensor.fog_name").withStyle(ChatFormatting.GOLD)));
        lines.add(Component.translatable("tooltip.orionstech.personal_suspensor.device",
                Component.translatable("tooltip.orionstech.personal_suspensor.device_name").withStyle(ChatFormatting.GREEN)));
    }
}
