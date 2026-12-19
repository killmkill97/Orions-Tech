package dev.oriontech.neoforge.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.oriontech.neoforge.registry.ModOreProcessing;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.*;

/** 기존 광석 loot 결과를 유지한 채 원석만 덧붙인다. */
public final class ExtraRawOreLoot extends LootModifier {
    public static final MapCodec<ExtraRawOreLoot> CODEC=RecordCodecBuilder.mapCodec(instance->codecStart(instance).apply(instance,ExtraRawOreLoot::new));
    public ExtraRawOreLoot(LootItemCondition[] conditions){super(conditions);}
    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot,LootContext context){
        var state=context.getParamOrNull(LootContextParams.BLOCK_STATE);if(state==null)return loot;
        Item raw;
        if(state.is(Blocks.COAL_ORE)||state.is(Blocks.DEEPSLATE_COAL_ORE))raw=ModOreProcessing.RAW_COAL.get();
        else if(state.is(Blocks.REDSTONE_ORE)||state.is(Blocks.DEEPSLATE_REDSTONE_ORE))raw=ModOreProcessing.RAW_REDSTONE.get();
        else if(dev.oriontech.neoforge.registry.ModSulfurOre.isSulfur(state.getBlock()))raw=ModOreProcessing.RAW_SULFUR.get();
        else return loot;
        var tool=context.getParamOrNull(LootContextParams.TOOL);var enchantments=context.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        if(tool!=null&&EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH),tool)>0)return loot;
        int fortune=tool==null?0:EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.FORTUNE),tool);
        int amount=1+Math.max(0,context.getRandom().nextInt(fortune+2)-1);
        loot.add(new ItemStack(raw,amount));return loot;
    }
    @Override public MapCodec<? extends IGlobalLootModifier> codec(){return CODEC;}
}
