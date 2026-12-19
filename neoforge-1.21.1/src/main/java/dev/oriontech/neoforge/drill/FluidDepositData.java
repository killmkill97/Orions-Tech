package dev.oriontech.neoforge.drill;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** 월드당 가중 유체 목록을 고정 저장한다. 방문 청크 목록이나 지형 데이터는 저장/로드하지 않는다. */
public final class FluidDepositData extends SavedData {
    private static final Factory<FluidDepositData> FACTORY=new Factory<>(FluidDepositData::new,FluidDepositData::load);
    private final List<ResourceLocation> fluids;
    public FluidDepositData(){this(FluidDeposits.defaultPool());setDirty();}
    private FluidDepositData(List<ResourceLocation> fluids){this.fluids=List.copyOf(fluids);}
    public static FluidDepositData get(ServerLevel level){return level.getDataStorage().computeIfAbsent(FACTORY,"orionstech_fluid_deposits");}
    public ResourceLocation query(long seed,int x,int z){return FluidDeposits.query(seed,x,z,fluids);}
    public static FluidDepositData load(CompoundTag tag,HolderLookup.Provider registries){
        if(tag.getInt("version")!=1)throw new IllegalArgumentException("Unsupported fluid deposit version");
        var fluids=new ArrayList<ResourceLocation>();for(var entry:tag.getList("fluids",Tag.TAG_STRING))fluids.add(ResourceLocation.parse(entry.getAsString()));
        if(fluids.isEmpty())throw new IllegalArgumentException("Empty saved fluid pool");return new FluidDepositData(fluids);
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){tag.putInt("version",1);var list=new ListTag();for(var fluid:fluids)list.add(StringTag.valueOf(fluid.toString()));tag.put("fluids",list);return tag;}
}


