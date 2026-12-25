package dev.oriontech.neoforge.pipe;

import dev.oriontech.neoforge.registry.ModPipes;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import dev.oriontech.neoforge.itempipe.RobotArmSettings;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

/** 배출 중이거나 펌프·잔량이 있는 파이프에서만 사용한다. */
public final class PipeBlockEntity extends BlockEntity {
    public static final int CAPACITY = 1000;
    private FluidStack fluid = FluidStack.EMPTY;
    // Recomputed on load and topology/mode changes, never persisted.
    boolean extracting;
    public PipeBlockEntity(BlockPos pos, BlockState state) { super(ModPipes.PIPE_ENTITY.get(), pos, state); }
    private final RobotArmSettings[] pumps = new RobotArmSettings[6];
    public final long[] nextTransfer = new long[6];
    public final int[] cursors = new int[6];
    // 잔량은 원래 배출 면의 분배 방식을 유지하며 다른 면과 섞이지 않는다.
    Direction sourceFace;
    int nextFace;
    public RobotArmSettings pump(Direction face) { return face==null ? null : pumps[face.ordinal()]; }
    public boolean hasPumps() {
        for(var pump:pumps) if(pump!=null) return true;
        return false;
    }
    public void attach(Direction face,ItemStack stack,int tier) {
        var pump=new RobotArmSettings(stack,tier);
        pump.distribution=RobotArmSettings.Distribution.P2C;
        pumps[face.ordinal()]=pump;
        changed();
    }
    public void detach(Direction face,Player player) {
        var stack=pump(face).arm();
        pumps[face.ordinal()]=null;
        nextTransfer[face.ordinal()]=0;
        if(!player.addItem(stack))player.drop(stack,false);
        changed();
        if (level instanceof ServerLevel server) PipeConnections.apply(server,worldPosition);
    }
    public void dropPumps() {
        if (!(level instanceof ServerLevel server)) return;
        for (int i=0;i<6;i++) if(pumps[i]!=null) {
            net.minecraft.world.Containers.dropItemStack(server,worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5,pumps[i].arm());
            pumps[i]=null;
        }
    }
    public void changed() {
        setChanged();
        if (level instanceof ServerLevel server) {
            PipeNetworks.changed(server,worldPosition);
            server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    public FluidStack fluid() { return fluid; }
    public void store(FluidStack stack) {
        if (fluid.isEmpty()) fluid = stack.copy(); else fluid.grow(stack.getAmount());
        setChanged();
    }
    public void consume(int amount) {
        fluid.shrink(amount); if (fluid.isEmpty()) fluid = FluidStack.EMPTY; setChanged();
    }
    public void discard() { fluid = FluidStack.EMPTY; setChanged(); }
    @Override public void onLoad() {
        super.onLoad(); if (level instanceof ServerLevel server) PipeNetworks.activate(server, this);
    }
    @Override public void setRemoved() {
        if (level instanceof ServerLevel server) PipeNetworks.deactivate(server, this);
        super.setRemoved();
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        java.util.Arrays.fill(pumps,null);
        for(var value : tag.getList("Pumps",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)value;
            int i=row.getInt("Face");
            if(i<0||i>=6)continue;
            pumps[i]=RobotArmSettings.load(row,registries);
            nextTransfer[i]=row.getLong("Next");
            cursors[i]=row.getInt("Cursor");
        }
        sourceFace=tag.contains("SourceFace")?Direction.from3DDataValue(tag.getInt("SourceFace")):null;
        fluid = FluidStack.parseOptional(registries, tag.getCompound("Fluid"));
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        var list=new ListTag();
        for(int i=0;i<6;i++) if(pumps[i]!=null) {
            var row=pumps[i].save(registries);
            row.putInt("Face",i);row.putLong("Next",nextTransfer[i]);row.putInt("Cursor",cursors[i]);
            list.add(row);
        }
        tag.put("Pumps",list);
        if(!fluid.isEmpty()&&sourceFace!=null)tag.putInt("SourceFace",sourceFace.ordinal());
        if (!fluid.isEmpty()) tag.put("Fluid", fluid.save(registries));
    }
}
