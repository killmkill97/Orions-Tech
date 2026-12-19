package dev.oriontech.neoforge.wire;

import dev.gridengineering.block.*;
import dev.gridengineering.wire.WireDefinition;
import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.item.ItemStack;

/** OT가 직접 등록하는 고정 재질 전선. 데이터 팩/아이템 NBT 정의를 사용하지 않는다. */
public final class CupronickelWireBlock extends WireBlock {
    public static final WireDefinition DEFINITION=new WireDefinition(ResourceLocation.parse("orionstech:cupronickel"),"Cupronickel","MV",2,250,MetalTints.CUPRONICKEL&0xFFFFFF);
    public CupronickelWireBlock(Properties properties,WireGauge gauge,WireCoating coating){super(properties,WireMaterial.COPPER,gauge,coating);}
    @Override public long maxAmps(){return DEFINITION.maxAmps(gauge().millimeters());}
    @Override public long maxAmps(BlockGetter level,BlockPos pos){return maxAmps();}
    @Override public long maxAmps(ItemStack stack){return maxAmps();}
    @Override public long lossPerMeterPerAmpPpm(){return coating().applyLossMultiplier(DEFINITION.lossPerMeterPerAmpPpm());}
    @Override public long lossPerMeterPerAmpPpm(BlockGetter level,BlockPos pos){return lossPerMeterPerAmpPpm();}
    @Override public long lossPerMeterPerAmpPpm(ItemStack stack){return lossPerMeterPerAmpPpm();}
    @Override public long ratedVoltage(){return DEFINITION.ratedVoltage();}
    @Override public long ratedVoltage(BlockGetter level,BlockPos pos){return ratedVoltage();}
    @Override public String voltageTierName(){return DEFINITION.voltageTierName();}
    @Override public String voltageTierName(BlockGetter level,BlockPos pos){return voltageTierName();}
    @Override public int tintColor(){return DEFINITION.color();}
    @Override public int tintColor(BlockGetter level,BlockPos pos){return tintColor();}
    @Override public int tintColor(ItemStack stack){return tintColor();}
    @Override public MutableComponent displayName(){return Component.translatable(getDescriptionId());}
}
