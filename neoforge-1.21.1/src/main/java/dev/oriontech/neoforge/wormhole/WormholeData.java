package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** 오버월드 저장소 하나에 쌍의 주소만 보존한다. 조회는 청크를 로드하지 않는다. */
public final class WormholeData extends SavedData {
    public record Address(ResourceLocation dimension,BlockPos center) {public Address{center=center.immutable();}}
    public record End(UUID pair,Address address,Direction front,int size) {
        public WormholeFrame frame(){return new WormholeFrame(address.center,front,size);}
    }
    private final Map<UUID,List<End>> pairs=new HashMap<>();
    private final Map<Address,End> locations=new HashMap<>();
    public static WormholeData get(ServerLevel level){return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(WormholeData::new,WormholeData::load),"orionstech_wormholes");}
    public End at(Address address){return locations.get(address);}
    public End peer(End end){return pairs.getOrDefault(end.pair,List.of()).stream().filter(e->!e.address.equals(end.address)).findFirst().orElse(null);}
    public boolean canBind(UUID pair){return pairs.getOrDefault(pair,List.of()).size()<2;}
    public End bind(UUID pair,Address address,Direction front,int size){
        if(locations.containsKey(address)||!canBind(pair))throw new IllegalStateException("Wormhole pair already occupied");
        var end=new End(pair,address,front,size);pairs.computeIfAbsent(pair,k->new ArrayList<>()).add(end);locations.put(address,end);setDirty();return end;
    }
    public End remove(Address address){var end=locations.remove(address);if(end!=null){var ends=pairs.get(end.pair);ends.remove(end);if(ends.isEmpty())pairs.remove(end.pair);setDirty();}return end;}
    public End rotate(Address address,Direction front){var old=remove(address);return old==null?null:bind(old.pair,address,front,old.size);}
    public Collection<End> ends(){return List.copyOf(locations.values());}
    public static CompoundTag encode(End end){var tag=new CompoundTag();tag.putUUID("Pair",end.pair);tag.putString("Dimension",end.address.dimension.toString());tag.putLong("Center",end.address.center.asLong());tag.putString("Front",end.front.getName());tag.putInt("Size",end.size);return tag;}
    public static End decode(CompoundTag tag){
        if(!tag.hasUUID("Pair"))return null;var dimension=ResourceLocation.tryParse(tag.getString("Dimension"));var front=Direction.byName(tag.getString("Front"));int size=tag.getInt("Size");
        if(dimension==null||front==null||front.getAxis()==Direction.Axis.Y||size<1||size>5||(size&1)==0)return null;
        return new End(tag.getUUID("Pair"),new Address(dimension,BlockPos.of(tag.getLong("Center"))),front,size);
    }
    private static WormholeData load(CompoundTag tag,HolderLookup.Provider registries){var data=new WormholeData();for(var value:tag.getList("Ends",Tag.TAG_COMPOUND)){var end=decode((CompoundTag)value);if(end!=null&&!data.locations.containsKey(end.address)&&data.canBind(end.pair)){data.pairs.computeIfAbsent(end.pair,k->new ArrayList<>()).add(end);data.locations.put(end.address,end);}}return data;}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){var list=new ListTag();locations.values().forEach(end->list.add(encode(end)));tag.put("Ends",list);return tag;}
}
