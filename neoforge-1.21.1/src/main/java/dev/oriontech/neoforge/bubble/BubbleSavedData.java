package dev.oriontech.neoforge.bubble;

import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** 월드 공통 UUID/할당 영역 목록. 소유 아이템이 없어져도 좌표를 재사용하지 않는다. */
public final class BubbleSavedData extends SavedData {
    private static final Factory<BubbleSavedData> FACTORY=new Factory<>(BubbleSavedData::new,BubbleSavedData::load);
    private int nextSlot;
    private final Map<UUID,Entry> entries=new LinkedHashMap<>();
    private final Map<Integer,Entry> slots=new HashMap<>();
    public static final class Entry {
        public final UUID id;
        public final int slot, x,z;
        public int size=BubbleSpace.INITIAL_SIZE;
        public boolean initialized;
        public ResourceLocation anchorDimension;
        public BlockPos anchor;
        private Entry(UUID id,int slot) {
            this.id=id;this.slot=slot;var cell=BubbleSpace.cell(slot);
            x=cell.x()*BubbleSpace.SPACING;z=cell.z()*BubbleSpace.SPACING;
        }
        public boolean contains(BlockPos pos) {return BubbleSpace.contains(x,z,size,pos.getX(),pos.getY(),pos.getZ());}
        public boolean ownedBlock(BlockPos pos) {
            // 초기 발판은 7칸 공기 공간 바로 아래에 있으며 일반 블록처럼 편집 가능하다.
            return contains(pos)||pos.getY()==-4&&Math.abs((long)pos.getX()-x)<=3&&Math.abs((long)pos.getZ()-z)<=3;
        }
    }
    public static BubbleSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"orionstech_void_bubbles");
    }
    public Entry get(UUID id) {return entries.get(id);}
    public Entry at(double x,double z) {
        return slots.get(BubbleSpace.slot(BubbleSpace.nearestCell(x),BubbleSpace.nearestCell(z)));
    }
    public Entry allocate() {
        Entry entry=new Entry(UUID.randomUUID(),nextSlot);
        nextSlot++;entries.put(entry.id,entry);slots.put(entry.slot,entry);setDirty();return entry;
    }
    public Entry bind(UUID requested,ResourceLocation dimension,BlockPos pos) {
        Entry entry=requested==null?null:entries.get(requested);
        if(entry==null||entry.anchor!=null&&(!entry.anchor.equals(pos)||!entry.anchorDimension.equals(dimension)))entry=allocate();
        entry.anchor=pos.immutable();entry.anchorDimension=dimension;setDirty();return entry;
    }
    public void unbind(UUID id,ResourceLocation dimension,BlockPos pos) {
        Entry entry=entries.get(id);
        if(entry!=null&&pos.equals(entry.anchor)&&dimension.equals(entry.anchorDimension)) {
            entry.anchor=null;entry.anchorDimension=null;setDirty();
        }
    }
    private static BubbleSavedData load(CompoundTag tag,HolderLookup.Provider registries) {
        BubbleSavedData data=new BubbleSavedData();
        data.nextSlot=Math.max(0,tag.getInt("NextSlot"));
        for(Tag value:tag.getList("Bubbles",Tag.TAG_COMPOUND)) {
            CompoundTag t=(CompoundTag)value;
            if(!t.hasUUID("Id"))continue;
            int slot=t.getInt("Slot");
            if(slot<0||slot>=BubbleSpace.MAX_SLOTS||data.slots.containsKey(slot))continue;
            Entry entry=new Entry(t.getUUID("Id"),slot);
            if(data.entries.containsKey(entry.id))continue;
            entry.size=BubbleSpace.validSize(t.getInt("Size"))?t.getInt("Size"):7;
            entry.initialized=t.getBoolean("Initialized");
            entry.anchorDimension=ResourceLocation.tryParse(t.getString("Dimension"));
            if(entry.anchorDimension!=null&&t.contains("Anchor"))entry.anchor=BlockPos.of(t.getLong("Anchor"));
            data.entries.put(entry.id,entry);data.slots.put(slot,entry);data.nextSlot=Math.max(data.nextSlot,slot+1);
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {
        tag.putInt("NextSlot",nextSlot);ListTag list=new ListTag();
        for(Entry entry:entries.values()) {
            CompoundTag t=new CompoundTag();t.putUUID("Id",entry.id);t.putInt("Slot",entry.slot);t.putInt("Size",entry.size);
            t.putBoolean("Initialized",entry.initialized);
            if(entry.anchor!=null) {t.putString("Dimension",entry.anchorDimension.toString());t.putLong("Anchor",entry.anchor.asLong());}
            list.add(t);
        }
        tag.put("Bubbles",list);return tag;
    }
}
