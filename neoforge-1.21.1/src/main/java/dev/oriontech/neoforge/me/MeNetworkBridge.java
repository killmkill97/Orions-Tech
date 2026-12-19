package dev.oriontech.neoforge.me;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import java.util.*;
/** The common code never loads AE2 types unless the mod is installed. */
public interface MeNetworkBridge {
    record Status(boolean powered,boolean booted,boolean meetsChannelRequirements,int usedChannels,int maxChannels){}
    default void create(){} default void destroy(){} default void load(CompoundTag tag){} default void save(CompoundTag tag){}
    default void changed(){} default boolean active(){return false;}
    default void facesChanged(){}
    default void rebound(){changed();}
    default Status status(){return null;}
    default boolean conflictingBinding(ItemStack stack){return false;}
    default boolean pattern(ItemStack stack){return false;}
    default MePatternSpec decode(ItemStack stack){return null;}
    default long insert(MeKey key,long amount,boolean simulate){return 0;}
    default boolean returnUnused(MeBuffer buffer){return buffer.isEmpty();}
    MeNetworkBridge NONE=new MeNetworkBridge(){};
}
