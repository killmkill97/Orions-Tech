package dev.oriontech.neoforge.itempipe;

import dev.oriontech.neoforge.registry.ModItemPipes;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

/** 로봇팔 설정 또는 배출 스케줄만 보관한다. 정상 수송에는 내부 인벤토리가 없다. */
public final class ItemPipeBlockEntity extends BlockEntity {
    private final RobotArmSettings[] arms=new RobotArmSettings[6];
    public final long[] nextTransfer=new long[6];
    public final int[] cursors=new int[6];
    // 잘못된 외부 핸들러가 SIMULATE와 다른 결과를 돌려준 경우에만 미전달분을 보존한다.
    private final List<ItemStack> recovery=new ArrayList<>();
    // Recomputed on load and topology/mode changes, never persisted.
    boolean extracting;
    public ItemPipeBlockEntity(BlockPos pos,BlockState state){super(ModItemPipes.ENTITY.get(),pos,state);}
    public RobotArmSettings arm(Direction face){return arms[face.ordinal()];}
    public void attach(Direction face,ItemStack arm,int tier){if(arms[face.ordinal()]==null){arms[face.ordinal()]=new RobotArmSettings(arm,tier);changed();}}
    public void detach(Direction face,net.minecraft.world.entity.player.Player player){var arm=arm(face);if(arm==null)return;var stack=arm.arm();arms[face.ordinal()]=null;nextTransfer[face.ordinal()]=0;if(!player.addItem(stack))player.drop(stack,false);changed();cleanup();}
    public boolean hasRecovery(){return !recovery.isEmpty();}
    public void recover(ItemStack stack){if(!stack.isEmpty()){recovery.add(stack.copy());setChanged();}}
    public List<ItemStack> recovery(){return recovery;}
    public void changed(){setChanged();if(level instanceof ServerLevel server){ItemPipeNetworks.changed(server,worldPosition);server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);}}
    public boolean hasArms() {
        for (var arm : arms) if (arm != null) return true;
        return false;
    }
    public void cleanup(){
        if(level instanceof ServerLevel server && !hasArms() && !hasRecovery()) ItemPipeConnections.apply(server,worldPosition);
    }
    public void dropContents(){if(level==null||level.isClientSide)return;for(int i=0;i<6;i++){if(arms[i]!=null)Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,arms[i].arm());arms[i]=null;}for(var stack:recovery)Containers.dropItemStack(level,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,stack);recovery.clear();}
    @Override public void onLoad(){super.onLoad();if(level instanceof ServerLevel server)ItemPipeNetworks.activate(server,this);}
    @Override public void setRemoved(){if(level instanceof ServerLevel server)ItemPipeNetworks.deactivate(server,this);super.setRemoved();}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.saveAdditional(tag,lookup);var list=new ListTag();for(var face:Direction.values())if(arm(face)!=null){var entry=arm(face).save(lookup);entry.putInt("Face",face.ordinal());list.add(entry);}tag.put("Arms",list);tag.putLongArray("NextTransfer",nextTransfer);tag.putIntArray("Cursors",cursors);var pending=new ListTag();for(var stack:recovery)pending.add(stack.save(lookup));tag.put("Recovery",pending);}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.loadAdditional(tag,lookup);Arrays.fill(arms,null);Arrays.fill(nextTransfer,0);Arrays.fill(cursors,0);for(var value:tag.getList("Arms",Tag.TAG_COMPOUND)){var entry=(CompoundTag)value;int face=entry.getInt("Face");if(face>=0&&face<6)arms[face]=RobotArmSettings.load(entry,lookup);}var ticks=tag.getLongArray("NextTransfer");System.arraycopy(ticks,0,nextTransfer,0,Math.min(6,ticks.length));var saved=tag.getIntArray("Cursors");System.arraycopy(saved,0,cursors,0,Math.min(6,saved.length));recovery.clear();for(var value:tag.getList("Recovery",Tag.TAG_COMPOUND)){var stack=ItemStack.parseOptional(lookup,(CompoundTag)value);if(!stack.isEmpty())recovery.add(stack);}}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return saveWithoutMetadata(lookup);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
