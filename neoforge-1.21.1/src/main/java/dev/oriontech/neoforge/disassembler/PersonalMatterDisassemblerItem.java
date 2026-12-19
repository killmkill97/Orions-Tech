package dev.oriontech.neoforge.disassembler;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.*;
import java.util.*;

public final class PersonalMatterDisassemblerItem extends Item {
    private static final Set<ItemAbility> ACTIONS=Set.of(ItemAbilities.PICKAXE_DIG,ItemAbilities.AXE_DIG,ItemAbilities.SHOVEL_DIG,ItemAbilities.HOE_DIG,ItemAbilities.SWORD_DIG,ItemAbilities.SWORD_SWEEP);
    public PersonalMatterDisassemblerItem(Properties properties){super(properties);}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        if(player instanceof ServerPlayer server)DisassemblerPayload.sync(server,true);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }
    @Override public InteractionResult useOn(UseOnContext context){
        var player=context.getPlayer();
        return player==null?InteractionResult.PASS:use(context.getLevel(),player,context.getHand()).getResult();
    }
    @Override public boolean canAttackBlock(BlockState state,Level level,BlockPos pos,Player player){
        return DisassemblerSettings.read(player).mining()&&MatterDisassemblerRuntime.breakable(state,level,pos);
    }
    @Override public float getDestroySpeed(ItemStack stack,BlockState state){return Float.MAX_VALUE/1024;}
    @Override public boolean isCorrectToolForDrops(ItemStack stack,BlockState state){return true;}
    @Override public boolean canPerformAction(ItemStack stack,ItemAbility ability){return ACTIONS.contains(ability);}
    @Override public boolean isEnchantable(ItemStack stack){return stack.getCount()==1&&!stack.isEnchanted();}
    @Override public int getEnchantmentValue(){return 15;}
    @Override public float getAttackDamageBonus(Entity target,float damage,net.minecraft.world.damagesource.DamageSource source){
        if(source.getEntity() instanceof Player player&&MatterDisassemblerRuntime.damageDisabled(player))return 0;
        return MatterDisassemblerRuntime.targetAllowed(target)?32:0;
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags){
        lines.add(Component.translatable("tooltip.orionstech.personal_matter_disassembler.device",Component.translatable("tooltip.orionstech.personal_matter_disassembler.device_name").withStyle(ChatFormatting.GOLD)));
        lines.add(Component.translatable("tooltip.orionstech.personal_matter_disassembler.personal",Component.translatable("item.orionstech.personal_matter_disassembler").withStyle(ChatFormatting.GREEN)));
    }
}
