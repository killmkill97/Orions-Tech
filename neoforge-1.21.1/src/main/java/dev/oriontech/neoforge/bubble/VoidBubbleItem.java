package dev.oriontech.neoforge.bubble;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import java.util.List;

public final class VoidBubbleItem extends BlockItem {
    public VoidBubbleItem(Block block,Properties properties){super(block,properties);}
    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        lines.add(Component.translatable("tooltip.orionstech.bubble.lore1"));
        lines.add(Component.translatable("tooltip.orionstech.bubble.lore2"));
        lines.add(Component.translatable("tooltip.orionstech.bubble.enter"));
        var id=VoidBubbleBlock.itemId(stack);
        lines.add(Component.translatable(id==null?"tooltip.orionstech.bubble.new":"tooltip.orionstech.bubble.id",id==null?"":id.toString()));
    }
}
