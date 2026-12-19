package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.MultiblockValidator;
import dev.kmutliblock.multiblock.StructureDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** 기본은 구조 최다 일반 블록이며, 기계가 지정한 고정 카모를 우선한다. */
public final class MultiblockCamouflage {
    private record Tracked(StructureDefinition structure,ResourceLocation fixedCasing){}
    private static final Map<ApiMachineControllerBlockEntity, Tracked> TRACKED = new WeakHashMap<>();

    private MultiblockCamouflage() {}

    public static void track(ApiMachineControllerBlockEntity controller, StructureDefinition structure) {
        track(controller,structure,null);
    }

    public static void track(ApiMachineControllerBlockEntity controller,StructureDefinition structure,ResourceLocation fixedCasing){
        TRACKED.put(controller,new Tracked(structure,fixedCasing));
    }

    /** 구조 검사 직후 커스텀 ME 파트에도 같은 케이싱을 적용한다. */
    public static void synchronizeMeParts(ApiMachineControllerBlockEntity controller,
            net.minecraft.server.level.ServerLevel level,StructureDefinition structure,
            java.util.List<BlockPos> positions){
        var tracked=TRACKED.get(controller);
        var casing=select(controller,tracked==null?new Tracked(structure,null):tracked);
        for(var pos:positions)if(level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof dev.oriontech.neoforge.me.MeDeviceEntity device)device.setMultiblockCasing(casing);
    }

    /** 구조 검사와 주기 갱신이 동일한 카모를 사용하도록 원본 해치 갱신을 대체한다.
     * 빈 새 부품 목록은 해체/검증 실패이므로 원본 해제 처리를 그대로 실행한다. */
    public static boolean synchronize(ApiMachineControllerBlockEntity controller,
            net.minecraft.server.level.ServerLevel level,java.util.List<BlockPos> previous,
            java.util.List<BlockPos> current,ResourceLocation nativeCasing) {
        var tracked=TRACKED.get(controller);
        if(tracked==null){
            for(var pos:previous)if(!current.contains(pos)&&level.hasChunkAt(pos))refreshCasing(level,pos,null);
            for(var pos:current)if(level.hasChunkAt(pos))refreshCasing(level,pos,nativeCasing);
            return false;
        }
        if(current.isEmpty()){
            for(var pos:previous)if(level.hasChunkAt(pos))refreshCasing(level,pos,null);
            return false;
        }
        var casing=select(controller,tracked);
        for(var pos:previous)if(!current.contains(pos)&&level.hasChunkAt(pos))refreshCasing(level,pos,null);
        for(var pos:current)if(level.hasChunkAt(pos))refreshCasing(level,pos,casing);
        return true;
    }

    /** Reformation may choose the same casing as before, so always invalidate the client model. */
    private static void refreshCasing(net.minecraft.server.level.ServerLevel level,BlockPos pos,
            ResourceLocation casing){
        var entity=level.getBlockEntity(pos);
        if(entity instanceof CasingCamouflagedHatchBlockEntity hatch){
            hatch.setMultiblockCasing(casing);
            hatch.requestModelDataUpdate();
            var state=level.getBlockState(pos);
            level.sendBlockUpdated(pos,state,state,net.minecraft.world.level.block.Block.UPDATE_ALL);
        }else if(entity instanceof dev.oriontech.neoforge.me.MeDeviceEntity device){
            device.refreshMultiblockCasing(casing);
        }
    }

    private static void setCasing(net.minecraft.server.level.ServerLevel level,BlockPos pos,
            ResourceLocation casing){
        var entity=level.getBlockEntity(pos);
        if(entity instanceof CasingCamouflagedHatchBlockEntity hatch)hatch.setMultiblockCasing(casing);
        else if(entity instanceof dev.oriontech.neoforge.me.MeDeviceEntity device)device.setMultiblockCasing(casing);
    }

    private static ResourceLocation select(ApiMachineControllerBlockEntity controller,Tracked tracked){
        if(tracked.fixedCasing()!=null)return tracked.fixedCasing();
        var level=controller.getLevel();var structure=tracked.structure();
        var facing=controller.getBlockState().getValue(MachineControllerBlock.FACING);
        Map<ResourceLocation,Integer> counts=new HashMap<>();
        for(int y=0;y<structure.height();y++)for(int z=0;z<structure.depth();z++)for(int x=0;x<structure.width();x++){
            var pos=MultiblockValidator.toWorldPos(controller.getBlockPos(),facing,structure.controllerOffset(),x,y,z);
            if(!level.hasChunkAt(pos))continue;
            var state=level.getBlockState(pos);var entity=level.getBlockEntity(pos);
            if(!state.isAir()&&!(entity instanceof MultiblockPart)&&!(entity instanceof dev.oriontech.neoforge.redstone.ControlHatch.Entity)&&!(state.getBlock() instanceof MachineControllerBlock)
                &&!state.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,ResourceLocation.parse("orionstech:camouflage_excluded"))))
                counts.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()),1,Integer::sum);
        }
        return counts.entrySet().stream().sorted(Map.Entry.<ResourceLocation,Integer>comparingByValue().reversed()
            .thenComparing(e->e.getKey().toString())).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    public static void tick(ServerTickEvent.Post event) {
        TRACKED.entrySet().removeIf(entry -> entry.getKey().isRemoved());
        for (var entry : TRACKED.entrySet()) {
            var controller = entry.getKey();
            var level = controller.getLevel();
            if (level == null || !controller.isFormed() || level.getGameTime() % 20 != 0) continue;
            var structure = entry.getValue().structure();
            var facing = controller.getBlockState().getValue(MachineControllerBlock.FACING);
            var casing = select(controller,entry.getValue());
            for (int y = 0; y < structure.height(); y++) {
                for (int z = 0; z < structure.depth(); z++) {
                    for (int x = 0; x < structure.width(); x++) {
                        BlockPos pos = MultiblockValidator.toWorldPos(controller.getBlockPos(), facing,
                                structure.controllerOffset(), x, y, z);
                        if (!level.hasChunkAt(pos)) continue;
                        var entity = level.getBlockEntity(pos);
                        if (entity instanceof CasingCamouflagedHatchBlockEntity hatch) hatch.setMultiblockCasing(casing);
                        else if(entity instanceof dev.oriontech.neoforge.me.MeDeviceEntity device)device.setMultiblockCasing(casing);
                    }
                }
            }
            // 같은 수이면 ID 순으로 결정해 결과가 흔들리지 않도록 한다.
        }
    }
}

