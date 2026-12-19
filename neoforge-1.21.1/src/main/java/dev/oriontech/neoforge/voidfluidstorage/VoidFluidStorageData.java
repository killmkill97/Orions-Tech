package dev.oriontech.neoforge.voidfluidstorage;

import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** Separate SavedData file per UUID; blocks and their drops contain only that UUID. */
public final class VoidFluidStorageData extends SavedData {
    public final VoidFluidInventory inventory=new VoidFluidInventory(this::setDirty);
    private static final Factory<VoidFluidStorageData> FACTORY=new Factory<>(VoidFluidStorageData::new,(tag,lookup)->{var d=new VoidFluidStorageData();d.inventory.load(tag,lookup);return d;});
    public static VoidFluidStorageData get(ServerLevel level,UUID id){var data=level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"orionstech_void_fluid_storage_"+id);data.inventory.persistence(level.registryAccess());return data;}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){return inventory.save(lookup);}

    public static final class Anchors extends SavedData {
        private record Anchor(String dimension,BlockPos pos){}
        private final Map<UUID,Anchor> anchors=new HashMap<>();
        private static final Factory<Anchors> FACTORY=new Factory<>(Anchors::new,(tag,lookup)->{
            var d=new Anchors();for(var t:tag.getList("Anchors",Tag.TAG_COMPOUND)){var e=(CompoundTag)t;d.anchors.put(e.getUUID("Id"),new Anchor(e.getString("Dimension"),BlockPos.of(e.getLong("Pos"))));}return d;
        });
        public static Anchors get(ServerLevel level){return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"orionstech_void_fluid_storage_anchors");}
        public synchronized boolean available(UUID id,String dimension,BlockPos pos){var a=anchors.get(id);return a==null||a.dimension.equals(dimension)&&a.pos.equals(pos);}
        public synchronized boolean claim(UUID id,String dimension,BlockPos pos){if(!available(id,dimension,pos))return false;anchors.put(id,new Anchor(dimension,pos.immutable()));setDirty();return true;}
        public synchronized void release(UUID id,String dimension,BlockPos pos){var a=anchors.get(id);if(a!=null&&a.dimension.equals(dimension)&&a.pos.equals(pos)){anchors.remove(id);setDirty();}}
        @Override public synchronized CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){var list=new ListTag();anchors.forEach((id,a)->{var e=new CompoundTag();e.putUUID("Id",id);e.putString("Dimension",a.dimension);e.putLong("Pos",a.pos.asLong());list.add(e);});tag.put("Anchors",list);return tag;}
    }
}

