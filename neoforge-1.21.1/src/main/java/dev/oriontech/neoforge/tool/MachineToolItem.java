package dev.oriontech.neoforge.tool;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;

/** 조합 도구는 남은 아이템으로 돌아오며 마지막 내구도에서는 소멸한다. */
public final class MachineToolItem extends Item {
    public enum Kind { WRENCH,HAMMER,WIRE_CUTTER }
    private final Kind kind;
    private final float speed;
    public MachineToolItem(Kind kind,int durability,float speed){super(new Item.Properties().durability(durability).setNoRepair());this.kind=kind;this.speed=speed;}
    public Kind kind(){return kind;}
    public float materialSpeed(){return speed;}
    @Override public boolean hasCraftingRemainingItem(ItemStack stack){return true;}
    @Override public ItemStack getCraftingRemainingItem(ItemStack stack){
        var remainder=stack.copyWithCount(1);
        if(!remainder.has(DataComponents.UNBREAKABLE)){
            if(remainder.getDamageValue()+1>=remainder.getMaxDamage())return ItemStack.EMPTY;
            remainder.setDamageValue(remainder.getDamageValue()+1);
        }
        return remainder;
    }
    @Override public boolean canAttackBlock(BlockState state,Level level,BlockPos pos,Player player){return super.canAttackBlock(state,level,pos,player);}
    private boolean targets(BlockState state){
        return switch(kind){
            case WRENCH -> ToolInteractions.wrenchTarget(state);
            case WIRE_CUTTER -> state.getBlock() instanceof dev.gridengineering.block.WireBlock
                    || state.getBlock() instanceof dev.oriontech.neoforge.optical.OpticalDataCable
                    || state.is(dev.gridengineering.registry.ModTags.WIRES);
            case HAMMER -> false;
        };
    }
    @Override public float getDestroySpeed(ItemStack stack,BlockState state){return targets(state)?speed:1F;}
    @Override public boolean isCorrectToolForDrops(ItemStack stack,BlockState state){
        return targets(state)&&(kind==Kind.WIRE_CUTTER||!state.is(BlockTags.INCORRECT_FOR_IRON_TOOL));
    }
    @Override public boolean mineBlock(ItemStack stack,Level level,BlockState state,BlockPos pos,LivingEntity miner){
        if(targets(state)&&!level.isClientSide)stack.hurtAndBreak(1,miner,EquipmentSlot.MAINHAND);
        return kind!=Kind.HAMMER;
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
        lines.add(Component.translatable("tooltip.orionstech.tool.durability",stack.getMaxDamage()-stack.getDamageValue(),stack.getMaxDamage()));
        if(kind==Kind.WRENCH)lines.add(Component.translatable("tooltip.orionstech.tool.speed",speed));
        if(kind==Kind.WIRE_CUTTER)lines.add(Component.translatable("tooltip.orionstech.tool.wire_speed",speed));
        lines.add(Component.translatable(switch(kind){
            case WRENCH -> "tooltip.orionstech.tool.wrench";
            case HAMMER -> "tooltip.orionstech.tool.hammer";
            case WIRE_CUTTER -> "tooltip.orionstech.tool.wire_cutter";
        }));
        if(kind==Kind.WRENCH)lines.add(Component.translatable("tooltip.orionstech.tool.wrench_hatch"));
        lines.add(Component.translatable("tooltip.orionstech.tool.crafting"));
    }
}
