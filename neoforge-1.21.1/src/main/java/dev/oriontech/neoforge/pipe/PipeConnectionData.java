package dev.oriontech.neoforge.pipe;

import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** 수정한 면만 저장한다. 일반 파이프 BE와 거대한 블록 상태 조합을 만들지 않는다. */
public final class PipeConnectionData extends SavedData {
    private static final Factory<PipeConnectionData> FACTORY=new Factory<>(PipeConnectionData::new,PipeConnectionData::load);
    private final Map<Long,Settings> settings=new HashMap<>();
    public record Settings(int known,int cut,int extended,int modes){
        public static final Settings EMPTY=new Settings(0,0,0,0);
        public boolean known(Direction d){return (known&(1<<d.ordinal()))!=0;}
        public boolean cut(Direction d){return (cut&(1<<d.ordinal()))!=0;}
        public boolean extended(Direction d){return (extended&(1<<d.ordinal()))!=0;}
        public PipePort mode(Direction d,PipePort fallback){
            var result=known(d)?PipePort.decode(modes,d):fallback;
            return result==PipePort.NONE?PipePort.AUTO:result;
        }
        public Settings withMode(Direction d,PipePort value){
            int shift=d.ordinal()*2;
            return new Settings(known|(1<<d.ordinal()),cut,extended,(modes&~(3<<shift))|((value==PipePort.NONE?PipePort.AUTO:value).ordinal()<<shift));
        }
        public Settings cut(Direction d,boolean value){int bit=1<<d.ordinal();return new Settings(known,value?cut|bit:cut&~bit,extended,modes);}
        public Settings extended(Direction d,boolean value){int bit=1<<d.ordinal();return new Settings(known,cut,value?extended|bit:extended&~bit,modes);}
        Settings compact(){
            // 명시적으로 설정한 AUTO를 지우면 블록 상태에 남은 이전 INPUT/OUTPUT이 대체값으로 돌아온다.
            return new Settings(known&63,cut&63,extended&63,modes&4095);
        }
    }
    public static PipeConnectionData get(ServerLevel level){return level.getDataStorage().computeIfAbsent(FACTORY,"orionstech_pipe_connections");}
    public static PipeConnectionData forSignalCables(ServerLevel level){return level.getDataStorage().computeIfAbsent(FACTORY,"orionstech_redstone_connections");}
    public static PipeConnectionData forOptical(ServerLevel level){return level.getDataStorage().computeIfAbsent(FACTORY,"orionstech_optical_connections");}
    public static PipeConnectionData forHeat(ServerLevel level){return level.getDataStorage().computeIfAbsent(FACTORY,"orionstech_heat_connections");}
    public static PipeConnectionData forPressure(ServerLevel level){return level.getDataStorage().computeIfAbsent(FACTORY,"orionstech_pressure_connections");}
    public Settings at(BlockPos pos){return settings.getOrDefault(pos.asLong(),Settings.EMPTY);}
    private final dev.oriontech.neoforge.pipe.PipePortIndex markers = new dev.oriontech.neoforge.pipe.PipePortIndex();
    public Map<Long,Integer> markers(long chunk) {
        return markers.get(chunk, settings, Settings::modes);
    }
    public void put(BlockPos pos,Settings value){
        value=value.compact();if(value.known()==0&&value.cut()==0&&value.extended()==0){remove(pos);return;}
        if(!value.equals(settings.put(pos.asLong(),value))){markers.update(pos,value.modes());setDirty();}
    }
    public void remove(BlockPos pos){if(settings.remove(pos.asLong())!=null){markers.update(pos,0);setDirty();}}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){
        var list=new ListTag();settings.forEach((pos,s)->{var entry=new CompoundTag();entry.putLong("Pos",pos);entry.putInt("Known",s.known());entry.putInt("Cut",s.cut());entry.putInt("Extended",s.extended());entry.putInt("Modes",s.modes());list.add(entry);});tag.put("Pipes",list);return tag;
    }
    public static PipeConnectionData load(CompoundTag tag,HolderLookup.Provider registries){
        var data=new PipeConnectionData();for(var value:tag.getList("Pipes",Tag.TAG_COMPOUND)){
            var entry=(CompoundTag)value;data.settings.put(entry.getLong("Pos"),new Settings(entry.getInt("Known")&63,entry.getInt("Cut")&63,entry.getInt("Extended")&63,entry.getInt("Modes")&4095));
        }return data;
    }
}

