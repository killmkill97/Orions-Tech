package dev.oriontech.neoforge.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.*;
import java.util.*;
import java.util.function.Function;

/** Spaced Core의 미등록 회로 참조가 병합된 공용 태그 전체를 무효화하지 않게 한다. */
public final class CircuitTagCompatibility {
    public static <T> void beforeBuild(Map<ResourceLocation,List<TagLoader.EntryWithSource>> tags,Function<ResourceLocation,Optional<? extends T>> lookup){
        for(var tag:tags.entrySet()){
            var id=tag.getKey();
            if(!id.getNamespace().equals("c")||!(id.getPath().equals("circuits")||id.getPath().startsWith("circuits/")))continue;
            var entries=tag.getValue();
            for(int i=0;i<entries.size();i++){
                var source=entries.get(i);var entry=source.entry();
                if(source.remove()||!entry.isRequired()||!source.source().equals("mod/spaced_core"))continue;
                if(entry.isTag()){
                    if(!tags.containsKey(entry.getId()))entries.set(i,new TagLoader.EntryWithSource(TagEntry.optionalTag(entry.getId()),source.source()));
                }else if(entry.getId().getNamespace().equals("spaced_core")&&lookup.apply(entry.getId()).isEmpty()){
                    entries.set(i,new TagLoader.EntryWithSource(TagEntry.optionalElement(entry.getId()),source.source()));
                }
            }
        }
    }
    private CircuitTagCompatibility(){}
}
