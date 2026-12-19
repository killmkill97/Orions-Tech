package dev.oriontech.neoforge.coke;

import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeType;

/** 화로/보일러 등 공통 연료 API에서 석탄의 네 배 지속시간을 사용한다. */
public final class CokeItem extends Item {
    public CokeItem(Properties properties){super(properties);}
    @Override public int getBurnTime(ItemStack stack,RecipeType<?> type){return Math.multiplyExact(new ItemStack(Items.COAL).getBurnTime(type),4);}
}
