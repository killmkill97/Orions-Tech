package dev.oriontech.neoforge.bubble;

import dev.oriontech.neoforge.registry.ModBubbles;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.UUID;

public final class VoidBubbleBlockEntity extends BlockEntity {
    private static final java.util.Set<VoidBubbleBlockEntity> CLIENT=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private UUID id;
    public VoidBubbleBlockEntity(BlockPos pos,BlockState state) {super(ModBubbles.BUBBLE_ENTITY.get(),pos,state);}
    public UUID id() {return id;}
    public void bind(UUID id) {this.id=id;setChanged();}
    public static java.util.Set<VoidBubbleBlockEntity> clientInstances(){return java.util.Collections.unmodifiableSet(CLIENT);}
    @Override public void onLoad(){super.onLoad();if(level!=null&&level.isClientSide)CLIENT.add(this);}
    @Override public void setRemoved(){CLIENT.remove(this);super.setRemoved();}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);id=tag.hasUUID("BubbleId")?tag.getUUID("BubbleId"):null;
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);if(id!=null)tag.putUUID("BubbleId",id);
    }
}
