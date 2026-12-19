package dev.oriontech.neoforge.filter;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** A ghost exemplar and independently selectable item/component comparison. */
public record SlotRule(int mode, ItemStack exemplar, boolean item, boolean components, String keys) {
    public static final SlotRule NONE=new SlotRule(0,ItemStack.EMPTY,true,false,"");
    public SlotRule { exemplar=exemplar.isEmpty()?ItemStack.EMPTY:exemplar.copyWithCount(1); keys=keys.trim(); }
    public boolean allows(ItemStack stack) {
        if(mode==0)return true;
        if(mode==1||stack.isEmpty())return false;
        if(item&&!ItemStack.isSameItem(exemplar,stack))return false;
        if(!components)return true;
        return sameComponents(exemplar,stack,keys);
    }
    public static boolean sameComponents(net.minecraft.core.component.DataComponentHolder exemplar,net.minecraft.core.component.DataComponentHolder stack,String keys){
        if(keys.isBlank())return exemplar.getComponents().equals(stack.getComponents());
        for(String key:keys.split(",")) {
            String[] selection=key.trim().split("#",2);
            var id=net.minecraft.resources.ResourceLocation.tryParse(selection[0]);
            if(id==null)return false;
            var type=net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(id);
                        if(type==null)return false;
            Object expected=exemplar.get(type),actual=stack.get(type);
            if(selection.length==2){
                if(!(expected instanceof net.minecraft.world.item.component.CustomData e)||!(actual instanceof net.minecraft.world.item.component.CustomData a))return false;
                expected=path(e.copyTag(),selection[1]);actual=path(a.copyTag(),selection[1]);
            }
            if(!java.util.Objects.equals(expected,actual))return false;
        }
        return true;
    }
    private static Tag path(CompoundTag root,String path){Tag value=root;for(String part:path.split("\\.")){if(!(value instanceof CompoundTag compound))return null;value=compound.get(part);}return value;}
    public CompoundTag save(HolderLookup.Provider registries){
        var tag=new CompoundTag();tag.putInt("mode",mode);tag.putBoolean("item",item);tag.putBoolean("components",components);tag.putString("keys",keys);
        if(!exemplar.isEmpty())tag.put("exemplar",exemplar.save(registries));return tag;
    }
    public static SlotRule load(CompoundTag tag,HolderLookup.Provider registries){
        int mode=tag.getInt("mode");if(mode<1||mode>2)return NONE;
        var stack=ItemStack.parseOptional(registries,tag.getCompound("exemplar"));
        return new SlotRule(mode,stack,tag.getBoolean("item"),tag.getBoolean("components"),tag.getString("keys"));
    }
}
