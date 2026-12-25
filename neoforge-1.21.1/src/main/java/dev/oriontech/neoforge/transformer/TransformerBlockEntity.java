package dev.oriontech.neoforge.transformer;
import dev.gridengineering.energy.*;
import dev.oriontech.neoforge.machine.MachineDestruction;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;

public final class TransformerBlockEntity extends BlockEntity implements InternalPowerEndpoint,ConfiguredPowerSource,VoltageAwarePowerSink,VoltageLimitedPowerSink,CurrentLimitedPowerSink,MenuProvider {
 private final TransformerBuffer buffer=new TransformerBuffer();
 private boolean adjacent;
 public TransformerBlockEntity(BlockEntityType<?> type,BlockPos p,BlockState s){super(type,p,s);}
 private TransformerBlock block(){return (TransformerBlock)getBlockState().getBlock();}
 public Direction input(){return getBlockState().getValue(TransformerBlock.FACING);}
 public Direction output(){return getBlockState().getValue(TransformerBlock.OUTPUT);}
 public boolean stepUp(){return getBlockState().getValue(TransformerBlock.STEP_UP);}
 public long lowVoltage(){return block().tier().voltage();}
 public long highVoltage(){return block().highTier().voltage();}
 public long inputVoltage(){return stepUp()?lowVoltage():highVoltage();}
 public long outputVoltage(){return stepUp()?highVoltage():lowVoltage();}
 public long inputAmps(){return (long)block().amps()*(stepUp()?4:1);}
 public long outputAmps(){return (long)block().amps()*(stepUp()?1:4);}
 public long throughput(){return highVoltage()*block().amps();}
 public long capacity(){return throughput()*32;}
 public TransformerBuffer buffer(){return buffer;}
 private long tick(){return level==null?0:level.getGameTime();}
 public boolean adjacentTransformer(){return adjacent;}
 public void refreshAdjacent(){
  if(level==null||level.isClientSide)return;boolean value=TransformerBlock.adjacent(level,worldPosition);
  if(adjacent!=value){adjacent=value;level.invalidateCapabilities(worldPosition);setChanged();}
 }
 @Override public void onLoad(){super.onLoad();refreshAdjacent();if(level!=null&&!level.isClientSide)for(var d:Direction.values()){var p=worldPosition.relative(d);if(level.hasChunkAt(p)&&level.getBlockEntity(p) instanceof TransformerBlockEntity be)be.refreshAdjacent();}}
 private boolean usable(){return !isRemoved()&&!adjacent&&input()!=output();}
 public boolean setOutput(Direction face){if(face==input()||level==null||level.isClientSide)return false;if(face==output())return true;level.setBlock(worldPosition,getBlockState().setValue(TransformerBlock.OUTPUT,face),3);changedProfile();return true;}
 public void toggleMode(){if(level!=null&&!level.isClientSide){level.setBlock(worldPosition,getBlockState().cycle(TransformerBlock.STEP_UP),3);changedProfile();}}
 private void changedProfile(){setChanged();level.invalidateCapabilities(worldPosition);level.updateNeighborsAt(worldPosition,getBlockState().getBlock());}
 @Override public boolean canReceiveInternalPower(Direction side){return usable()&&side==input()&&buffer.energy()<capacity();}
 @Override public boolean canExtractInternalPower(Direction side){return usable()&&side==output();}
 @Override public long receiveInternalPower(Direction side,long amount,boolean simulate){return receiveInternalPower(side,amount,inputVoltage(),simulate);}
 @Override public long receiveInternalPower(Direction side,long amount,long voltage,boolean simulate){
  if(!usable()||side!=input()||amount<=0)return 0;
  if(voltage>inputVoltage()){if(!simulate)failFromInputOvervoltage(side,voltage);return 0;}
  // 모드가 지정한 두 정격 전압 사이에서만 변환한다.
  if(voltage!=inputVoltage())return 0;
  long accepted=buffer.receive(tick(),amount,throughput(),capacity(),simulate);
  if(!simulate&&accepted>0){
   setChanged();
   dev.oriontech.neoforge.machine.MachineHazards.received(this,accepted,voltage);
  }
  return accepted;
 }
 @Override public long extractInternalPower(Direction side,long amount,boolean simulate){if(!canExtractInternalPower(side))return 0;long n=buffer.extract(tick(),amount,throughput(),simulate);if(!simulate&&n>0)setChanged();return n;}
 @Override public long maximumInputVoltage(Direction side){return usable()&&side==input()?inputVoltage():0;}
 @Override public long maximumInputMicroAmps(Direction side,long voltage){return usable()&&side==input()&&voltage==inputVoltage()?inputAmps()*1_000_000:0;}
 @Override public void failFromInputOvervoltage(Direction side,long voltage){if(usable()&&side==input()&&voltage>inputVoltage())MachineDestruction.destroy(this);}
 @Override public void failFromInputOvercurrent(Direction side,long voltage,long amps){if(usable()&&side==input()&&voltage==inputVoltage()&&amps>inputAmps()*1_000_000)MachineDestruction.destroy(this);}
 @Override public long getOutputVoltage(){return outputVoltage();}
 @Override public long getOutputAmps(){return outputAmps();}
 @Override public long getAvailableOutputPower(){return usable()?buffer.available(tick(),throughput()):0;}
 @Override public boolean canOutputToGrid(Direction side){return canExtractInternalPower(side);}
 @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider access){super.saveAdditional(tag,access);tag.putLong("Energy",buffer.energy());}
 @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider access){super.loadAdditional(tag,access);buffer.restore(tag.getLong("Energy"),capacity());}
 @Override public Component getDisplayName(){return getBlockState().getBlock().getName();}
 @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return new TransformerMenu(id,inv,worldPosition);}
 public long[] view(){return new long[]{stepUp()?1:0,input().ordinal(),output().ordinal(),inputVoltage(),outputVoltage(),inputAmps(),outputAmps(),buffer.energy(),capacity(),buffer.inputUsed(tick()),buffer.outputUsed(tick()),adjacent?1:0};}
}
