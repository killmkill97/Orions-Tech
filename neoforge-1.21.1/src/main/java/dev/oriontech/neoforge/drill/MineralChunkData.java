package dev.oriontech.neoforge.drill;

import dev.oriontech.neoforge.registry.ModPlanetOres;
import net.minecraft.world.level.Level;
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
    private final Map<ResourceLocation,Integer> abundance;
    private final long salt;
    public MineralChunkData(){this(MineralChunks.defaultOres(),0);setDirty();}
    private MineralChunkData(List<ResourceLocation> ores,long salt){
        this.ores=List.copyOf(ores);
        this.salt=salt;
        var weights=new HashMap<ResourceLocation,Integer>();
        if(salt!=0) for(var id:ores) weights.merge(id,1,Integer::sum);
        abundance=Map.copyOf(weights);
    }
    public static boolean supports(Level level){
        var id=level.dimension().location();
        return level.dimension().equals(Level.OVERWORLD)||id.equals(ModPlanetOres.MOON)||id.equals(ModPlanetOres.MARS);
    }
    private static MineralChunkData create(ServerLevel level){
        if(level.dimension().equals(Level.OVERWORLD))return new MineralChunkData();
        var planet=level.dimension().location();
        var pool=new ArrayList<ResourceLocation>();
        // Save the weighted pool with the world so later additions do not reshuffle existing deposits.
        for(var ore:ModPlanetOres.ORES)if(ore.planet().equals(planet))
            pool.addAll(Collections.nCopies(ore.weight(),ore.block().getId()));
        if(pool.isEmpty())throw new IllegalArgumentException("No mineral pool for "+planet);
        var data=new MineralChunkData(pool,planet.equals(ModPlanetOres.MOON)?0x4D4F4F4EL:0x4D415253L);
        data.setDirty();
        return data;
    }
    public static MineralChunkData get(ServerLevel level){
        var factory=level.dimension().equals(Level.OVERWORLD)?FACTORY:new Factory<MineralChunkData>(() -> create(level),MineralChunkData::load);
        return level.getDataStorage().computeIfAbsent(factory,"orionstech_mineral_chunks");
    }
    public MineralChunks.Deposit query(long seed,int x,int z){return MineralChunks.query(seed^salt,x,z,ores,abundance);}
    public static MineralChunkData load(CompoundTag tag,HolderLookup.Provider registries){
        if(tag.getInt("version")!=1)throw new IllegalArgumentException("Unsupported mineral chunk version");
        var ores=new ArrayList<ResourceLocation>();for(var entry:tag.getList("ores",Tag.TAG_STRING))ores.add(ResourceLocation.parse(entry.getAsString()));
        if(ores.isEmpty())throw new IllegalArgumentException("Empty saved mineral pool");return new MineralChunkData(ores,tag.getLong("salt"));
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){tag.putInt("version",1);if(salt!=0)tag.putLong("salt",salt);var list=new ListTag();for(var ore:ores)list.add(StringTag.valueOf(ore.toString()));tag.put("ores",list);return tag;}
}
