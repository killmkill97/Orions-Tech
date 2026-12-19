package dev.oriontech.neoforge.drill;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** 월드당 광종 목록만 고정 저장한다. 방문 청크 목록이나 지형 데이터는 저장/로드하지 않는다. */
public final class MineralChunkData extends SavedData {
    private static final Factory<MineralChunkData> FACTORY=new Factory<>(MineralChunkData::new,MineralChunkData::load);
    private final List<ResourceLocation> ores;
    public MineralChunkData(){this(MineralChunks.defaultOres());setDirty();}
    private MineralChunkData(List<ResourceLocation> ores){this.ores=List.copyOf(ores);}
    public static MineralChunkData get(ServerLevel level){return level.getDataStorage().computeIfAbsent(FACTORY,"orionstech_mineral_chunks");}
    public MineralChunks.Deposit query(long seed,int x,int z){return MineralChunks.query(seed,x,z,ores);}
    public static MineralChunkData load(CompoundTag tag,HolderLookup.Provider registries){
        if(tag.getInt("version")!=1)throw new IllegalArgumentException("Unsupported mineral chunk version");
        var ores=new ArrayList<ResourceLocation>();for(var entry:tag.getList("ores",Tag.TAG_STRING))ores.add(ResourceLocation.parse(entry.getAsString()));
        if(ores.isEmpty())throw new IllegalArgumentException("Empty saved mineral pool");return new MineralChunkData(ores);
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){tag.putInt("version",1);var list=new ListTag();for(var ore:ores)list.add(StringTag.valueOf(ore.toString()));tag.put("ores",list);return tag;}
}
