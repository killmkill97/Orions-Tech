package dev.oriontech.neoforge.wire;
import dev.gridengineering.block.*;
import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
/** 전압·전류·피복별 손실은 GE 금선 정의를 그대로 사용한다. */
public final class SilverWireBlock extends WireBlock {
 public SilverWireBlock(Properties properties,WireGauge gauge,WireCoating coating){super(properties,WireMaterial.GOLD,gauge,coating);}
 @Override public int tintColor(){return MetalTints.SILVER&0xFFFFFF;}
 @Override public int tintColor(BlockGetter level,BlockPos pos){return tintColor();}
 @Override public int tintColor(ItemStack stack){return tintColor();}
 @Override public MutableComponent displayName(){return Component.translatable(getDescriptionId());}
 @Override public MutableComponent displayName(ItemStack stack){return displayName();}
 @Override public MutableComponent displayName(BlockGetter level,BlockPos pos){return displayName();}
}
