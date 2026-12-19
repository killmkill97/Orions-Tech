package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import java.util.*;

public final class WormholeItem extends Item {
    public WormholeItem(Properties properties){super(properties);}
    public static UUID pair(ItemStack stack){var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();return tag.hasUUID("WormholePair")?tag.getUUID("WormholePair"):null;}
    public static void pair(ItemStack stack,UUID id){var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();tag.putUUID("WormholePair",id);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        if(!player.isShiftKeyDown())return InteractionResultHolder.pass(stack);
        if(stack.getCount()!=2){if(!level.isClientSide)player.displayClientMessage(Component.translatable("message.orionstech.wormhole.two"),true);return InteractionResultHolder.fail(stack);}
        if(!level.isClientSide){pair(stack,UUID.randomUUID());player.displayClientMessage(Component.translatable("message.orionstech.wormhole.paired"),true);}
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
    @Override public InteractionResult useOn(UseOnContext context){
        if(context.getPlayer()==null)return InteractionResult.PASS;
        if(context.getLevel().isClientSide)return InteractionResult.SUCCESS;
        return WormholeRuntime.place(context)?InteractionResult.CONSUME:InteractionResult.FAIL;
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags){
        lines.add(Component.translatable("tooltip.orionstech.wormhole.lore1"));
        lines.add(Component.translatable("tooltip.orionstech.wormhole.lore2"));
        lines.add(Component.translatable("tooltip.orionstech.wormhole.lore3"));
        lines.add(Component.translatable("tooltip.orionstech.wormhole.pair"));
        var id=pair(stack);if(id!=null)lines.add(Component.translatable("tooltip.orionstech.wormhole.id",id.toString()));
    }
}
