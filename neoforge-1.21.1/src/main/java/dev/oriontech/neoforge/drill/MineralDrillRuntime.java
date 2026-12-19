package dev.oriontech.neoforge.drill;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.registry.*;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.*;

/** Kmutliblock 구조/해치에 연결한 무한 광물 채굴. 확정 산출물은 진행 중 다시 추첨하지 않는다. */
public final class MineralDrillRuntime {
    private static final String BATCH="orionstech:drill_batch",TIER="orionstech:drill_tier";
    private record Layout(List<BlockPos> ports,BlockPos center,boolean large,MineralChunks.Deposit mineral,long seed,net.minecraft.resources.ResourceKey<Level> dimension){}
    private static final Map<ApiMachineControllerBlockEntity,Layout> LAYOUTS=new WeakHashMap<>();
    public static boolean owns(ApiMachineControllerBlockEntity c){return ModMineralDrills.DRILLS.stream().anyMatch(d->d.id().equals(c.targetDefinitionId()));}
    public static boolean large(ApiMachineControllerBlockEntity c){return ModMineralDrills.LARGE.id().equals(c.targetDefinitionId());}
    public static void register(){
        for(var drill:ModMineralDrills.DRILLS){
            dev.kmutliblock.registry.ApiContent.registerDedicatedController(drill.id(),()->new ItemStack(drill.item().get()));
            MultiblockRuntimeBehaviors.register(drill.id(),new MultiblockRuntimeBehavior(){
                @Override public Component validateFormation(ServerLevel level,ApiMachineControllerBlockEntity c,Direction facing,StructureDefinition structure){
                    var previous=LAYOUTS.remove(c);var ports=new ArrayList<BlockPos>();int casings=0;
                    for(int y=0;y<structure.height();y++)for(int z=0;z<structure.depth();z++)for(int x=0;x<structure.width();x++){
                        char key=structure.keyAt(x,y,z);if(key==' '||key=='#')continue;
                        var pos=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,structure.controllerOffset(),x,y,z);
                        if(!level.hasChunkAt(pos))return Component.translatable("message.orionstech.ebf.unloaded");
                        var state=level.getBlockState(pos);var be=level.getBlockEntity(pos);
                        if(state.is(ModSolidCasings.CASINGS.getFirst().block().get()))casings++;
                        if(be instanceof MultiblockPart){
                            if(key!='C'||y!=0||!(be instanceof EnergyInputHatchBlockEntity||be instanceof MultiblockPart part&&part.role()==PartRole.ITEM_OUTPUT))return Component.translatable("message.orionstech.drill.invalid_port");
                            ports.add(pos.immutable());
                        }
                    }
                    int minimum=drill.large()?20:5;if(casings<minimum)return Component.translatable("message.orionstech.drill.casings",minimum,casings);
                    var center=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,structure.controllerOffset(),structure.width()/2,0,structure.depth()/2);
                    MineralChunks.Deposit deposit=null;
                    if(level.dimension().equals(Level.OVERWORLD)){
                        if(previous!=null&&previous.seed()==level.getSeed()&&previous.dimension().equals(level.dimension())&&previous.center().equals(center))deposit=previous.mineral();
                        else deposit=MineralChunkData.get(level).query(level.getSeed(),center.getX()>>4,center.getZ()>>4);
                    }
                    LAYOUTS.put(c,new Layout(List.copyOf(ports),center,drill.large(),deposit,level.getSeed(),level.dimension()));
                    dev.oriontech.neoforge.multiblock.MultiblockCamouflage.track(c,structure,ResourceLocation.parse("orionstech:steel_solid_casing"));return null;
                }
            });
        }
    }
    public static BlockPos center(ApiMachineControllerBlockEntity c){var layout=LAYOUTS.get(c);return layout==null?c.getBlockPos():layout.center();}
    public static MineralChunks.Deposit deposit(ApiMachineControllerBlockEntity c){var layout=LAYOUTS.get(c);return layout==null?null:layout.mineral();}
    private static List<EnergyInputHatchBlockEntity> energy(ApiMachineControllerBlockEntity c){
        var ports=new ArrayList<EnergyInputHatchBlockEntity>();var layout=LAYOUTS.get(c);if(layout==null||c.getLevel()==null)return ports;
        for(var pos:layout.ports())if(c.getLevel().hasChunkAt(pos)&&c.getLevel().getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity h&&!h.isRemoved())ports.add(h);return ports;
    }
    private static List<net.minecraft.world.Container> outputs(ApiMachineControllerBlockEntity c){
        var ports=new ArrayList<net.minecraft.world.Container>();var layout=LAYOUTS.get(c);if(layout==null||c.getLevel()==null)return ports;
        for(var pos:layout.ports())if(c.getLevel().hasChunkAt(pos)&&c.getLevel().getBlockEntity(pos) instanceof ItemBusBlockEntity bus&&bus.role()==PartRole.ITEM_OUTPUT&&!bus.isRemoved())ports.add(bus);return dev.oriontech.neoforge.me.MePorts.items(c,PartRole.ITEM_OUTPUT,ports);
    }
    private static int maximum(List<EnergyInputHatchBlockEntity> ports){return DrillPower.maximum(ports.stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0));}
    public static int maximum(ApiMachineControllerBlockEntity c){return maximum(energy(c));}
    public static int selected(ApiMachineControllerBlockEntity c){
        int max=maximum(c);if(max<DrillPower.MIN_TIER)return -1;
        return c.getPersistentData().contains(TIER)?Math.clamp(c.getPersistentData().getInt(TIER),DrillPower.MIN_TIER,max):max;
    }
    public static boolean select(ApiMachineControllerBlockEntity c,int tier){if(tier<DrillPower.MIN_TIER||tier>maximum(c))return false;c.getPersistentData().putInt(TIER,tier);c.setChanged();return true;}
    private static void active(ApiMachineControllerBlockEntity c,boolean value){
        var level=c.getLevel();if(level==null||!level.hasChunkAt(c.getBlockPos())||level.getBlockEntity(c.getBlockPos())!=c)return;
        var state=level.getBlockState(c.getBlockPos());
        // 철거 콜백 안에서는 이미 다른 블록으로 바뀌었을 수 있다. 예전 상태를 다시 설치하지 않는다.
        if(state.getBlock()==c.getBlockState().getBlock()&&state.getValue(MachineControllerBlock.ACTIVE)!=value)level.setBlock(c.getBlockPos(),state.setValue(MachineControllerBlock.ACTIVE,value),3);
    }
    public static void cancel(ApiMachineControllerBlockEntity c){if(c.getPersistentData().contains(BATCH)){c.getPersistentData().remove(BATCH);c.setChanged();}active(c,false);}
    public static void afterStructureCheck(ApiMachineControllerBlockEntity c){if(owns(c)&&!c.isFormed()){cancel(c);LAYOUTS.remove(c);}}
    private static CompoundTag batch(ApiMachineControllerBlockEntity c){return c.getPersistentData().contains(BATCH)?c.getPersistentData().getCompound(BATCH):null;}
    private static ItemStack output(CompoundTag batch){
        if(batch==null)return ItemStack.EMPTY;var id=ResourceLocation.tryParse(batch.getString("ore"));if(id==null||batch.getInt("count")<1)return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.get(id),batch.getInt("count"));
    }
    private static int room(List<net.minecraft.world.Container> ports,ItemStack output){
        if(output.isEmpty())return 0;long free=0;
        for(var bus:ports)for(int slot=0;slot<bus.getContainerSize();slot++){
            if(!dev.oriontech.neoforge.me.MePorts.allows(bus,slot,output))continue;var held=bus.getItem(slot);int cap=dev.oriontech.neoforge.me.MePorts.limit(bus,output);
            if(held.isEmpty())free+=cap;else if(ItemStack.isSameItemSameComponents(held,output))free+=Math.max(0,cap-held.getCount());
        }return (int)Math.min(Integer.MAX_VALUE,free);
    }
    private static boolean matchesField(ApiMachineControllerBlockEntity c,CompoundTag tag){
        var layout=LAYOUTS.get(c);return layout!=null&&layout.mineral()!=null&&tag.getString("ore").equals(layout.mineral().ore().toString())&&tag.getBoolean("large")==layout.large()
            &&tag.getInt("chunk_x")== (layout.center().getX()>>4)&&tag.getInt("chunk_z")== (layout.center().getZ()>>4);
    }
    public static void tick(ApiMachineControllerBlockEntity c,ServerLevel level){
        if(!c.isFormed()){cancel(c);return;}
        if(MachineWorkControl.paused(c)){active(c,false);return;}
        var layout=LAYOUTS.get(c);var mineral=deposit(c);var hatches=energy(c);int chosen=selected(c);var batch=batch(c);
        if(batch!=null&&!matchesField(c,batch)){cancel(c);batch=null;}
        if(layout==null||mineral==null||chosen<DrillPower.MIN_TIER){active(c,false);return;}
        if(batch==null){
            var item=BuiltInRegistries.ITEM.get(mineral.ore());long power=DrillPower.power(chosen);
            if(item==Items.AIR||!EbfRuntime.consumePower(hatches,power,false)){active(c,false);return;}
            batch=new CompoundTag();batch.putString("ore",mineral.ore().toString());batch.putInt("count",mineral.density().roll(level.random,layout.large()));
            batch.putInt("tier",chosen);batch.putInt("duration",DrillPower.duration(layout.large(),chosen));batch.putInt("progress",0);batch.putBoolean("large",layout.large());
            batch.putInt("chunk_x",layout.center().getX()>>4);batch.putInt("chunk_z",layout.center().getZ()>>4);c.getPersistentData().put(BATCH,batch);c.setChanged();
        }
        int tier=batch.getInt("tier");var result=output(batch);var ports=outputs(c);
        if(tier<DrillPower.MIN_TIER||tier>maximum(hatches)||result.isEmpty()||room(ports,result)<result.getCount()){active(c,false);return;}
        if(!EbfRuntime.consumePower(hatches,DrillPower.power(tier),true)){active(c,false);return;}
        int progress=batch.getInt("progress")+1;batch.putInt("progress",progress);c.recordControlProgress(progress,batch.getInt("duration"));c.setChanged();active(c,true);
        if(progress>=batch.getInt("duration")){
            int remaining=result.getCount();for(var bus:ports)for(int slot=0;slot<bus.getContainerSize()&&remaining>0;slot++){
                if(!dev.oriontech.neoforge.me.MePorts.allows(bus,slot,result))continue;var held=bus.getItem(slot);if(!held.isEmpty()&&!ItemStack.isSameItemSameComponents(held,result))continue;
                int current=held.isEmpty()?0:held.getCount(),amount=Math.min(remaining,Math.max(0,dev.oriontech.neoforge.me.MePorts.limit(bus,result)-current));
                if(amount>0){bus.setItem(slot,result.copyWithCount(current+amount));remaining-=amount;}
            }
            if(remaining!=0)throw new IllegalStateException("Drill output capacity changed within server tick");c.getPersistentData().remove(BATCH);c.setChanged();
        }
    }
    /** 0 유휴,1 작동,2 구조,3 일반 청크,4 전압,5 전력,6 출력,7 수동 정지,8 차원,9 광종 미등록. */
    public static int progressPercent(ApiMachineControllerBlockEntity c){
        var current=batch(c);
        if(current==null)return 0;
        var data=current;
        return dev.oriontech.neoforge.redstone.Control.Sample.percent(data.getInt("progress"),data.getInt("duration"));
    }
    public static int status(ApiMachineControllerBlockEntity c){
        if(!c.isFormed())return 2;if(MachineWorkControl.paused(c))return 7;if(c.getLevel()==null||!c.getLevel().dimension().equals(Level.OVERWORLD))return 8;
        var mineral=deposit(c);if(mineral==null)return 3;if(BuiltInRegistries.ITEM.get(mineral.ore())==Items.AIR)return 9;int chosen=selected(c);if(chosen<DrillPower.MIN_TIER)return 4;
        var batch=batch(c);int tier=batch==null?chosen:batch.getInt("tier");if(tier<DrillPower.MIN_TIER||tier>maximum(c))return 4;
        if(batch!=null&&room(outputs(c),output(batch))<batch.getInt("count"))return 6;
        if(!EbfRuntime.consumePower(energy(c),DrillPower.power(tier),false))return 5;return batch==null?0:1;
    }
    public static int[] view(ApiMachineControllerBlockEntity c){
        var mineral=deposit(c);var batch=batch(c);int chosen=selected(c),tier=batch==null?chosen:batch.getInt("tier");long power=tier<DrillPower.MIN_TIER?0:DrillPower.power(tier);var pos=center(c);
        return new int[]{c.isFormed()?1:0,batch==null?0:batch.getInt("progress"),batch==null?(chosen<DrillPower.MIN_TIER?0:DrillPower.duration(large(c),chosen)):batch.getInt("duration"),chosen,maximum(c),status(c),
            mineral==null?0:BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(mineral.ore())),mineral==null?-1:mineral.density().ordinal(),batch==null?0:batch.getInt("count"),(int)power,(int)(power>>>32),pos.getX()>>4,pos.getZ()>>4,tier,large(c)?1:0};
    }
    /** Jade 등 외부 관찰 UI용 현재 채굴 배치 정보. */
    public static long storedEnergy(ApiMachineControllerBlockEntity c){
        long stored=0;for(var hatch:energy(c)){long amount=hatch.storedEnergy();stored=amount>Long.MAX_VALUE-stored?Long.MAX_VALUE:stored+amount;}return stored;
    }
    public static ItemStack displayOutput(ApiMachineControllerBlockEntity c){return output(batch(c));}
    private MineralDrillRuntime(){}
}
