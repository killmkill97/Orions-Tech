package dev.spacedcore.wire;

import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class CopperWireBlockEntity extends BlockEntity implements IEnergyStorage {
    public static final int TRANSFER_RATE=128, CAPACITY=128;
    private int energy;
    public CopperWireBlockEntity(BlockPos p,BlockState s){super(NFContent.COPPER_WIRE_BLOCK_ENTITY.get(),p,s);}
    public static void serverTick(Level l,BlockPos p,BlockState s,CopperWireBlockEntity w){w.tickServer();}
    private void tickServer(){
        if(level==null||level.isClientSide)return;
        for(Direction d:Direction.values()) if(getBlockState().getValue(CopperWireBlock.property(d))){
            var adjacent=worldPosition.relative(d);
            IEnergyStorage source=level.getCapability(Capabilities.EnergyStorage.BLOCK,adjacent,d.getOpposite());
            if(source==null&&level.getBlockEntity(adjacent) instanceof IEnergyStorage storage)source=storage;
            if(source!=null&&source.canExtract()&&energy<CAPACITY){int moved=source.extractEnergy(Math.min(TRANSFER_RATE,CAPACITY-energy),false);if(moved>0)energy+=moved;}
        }
        for(Direction d:Direction.values()) if(getBlockState().getValue(CopperWireBlock.property(d))&&energy>0){
            var adjacent=worldPosition.relative(d);
            IEnergyStorage target=level.getCapability(Capabilities.EnergyStorage.BLOCK,adjacent,d.getOpposite());
            if(target==null&&level.getBlockEntity(adjacent) instanceof IEnergyStorage storage)target=storage;
            if(target!=null&&target.canReceive()){int moved=target.receiveEnergy(Math.min(TRANSFER_RATE,energy),false);if(moved>0){energy-=moved;setChanged();}}
        }
    }
    @Override public int receiveEnergy(int max,boolean simulate){int n=Math.min(Math.max(0,max),CAPACITY-energy);if(!simulate&&n>0){energy+=n;setChanged();}return n;}@Override public int extractEnergy(int max,boolean simulate){int n=Math.min(Math.max(0,max),energy);if(!simulate&&n>0){energy-=n;setChanged();}return n;}@Override public int getEnergyStored(){return energy;}@Override public int getMaxEnergyStored(){return CAPACITY;}@Override public boolean canExtract(){return true;}@Override public boolean canReceive(){return true;}
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider l){super.loadAdditional(t,l);energy=Math.max(0,Math.min(CAPACITY,t.getInt("Energy")));}@Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider l){super.saveAdditional(t,l);t.putInt("Energy",energy);}
}
