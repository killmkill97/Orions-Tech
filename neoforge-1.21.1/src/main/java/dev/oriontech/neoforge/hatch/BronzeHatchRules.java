package dev.oriontech.neoforge.hatch;

import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.registry.ModBronzeHatches;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import java.util.*;

/** 툴팁과 별도로, 모든 Kmutliblock 구조 검사에 적용되는 실제 사용 제한. */
public final class BronzeHatchRules {
    public static boolean isBronze(net.minecraft.world.level.block.Block block){
        var id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
        return id!=null&&id.getNamespace().equals("orionstech")&&(id.getPath().equals("bronze_fluid_input_hatch")||id.getPath().equals("bronze_fluid_output_hatch"));
    }
    public static boolean allowed(ResourceLocation machine){return machine.equals(ResourceLocation.parse("orionstech:steam_furnace"))||machine.equals(ResourceLocation.parse("orionstech:coke_oven"));}
    public static MultiblockScanResult restrict(ServerLevel level,BlockPos controller,Direction facing,MachineDefinition machine,StructureDefinition structure,MultiblockScanResult scan){
        if(allowed(machine.id())||!scan.formed())return scan;
        for(var pos:scan.partPositions())if(ModBronzeHatches.isBronze(level.getBlockState(pos).getBlock()))return rejected(scan);
        // 해치 역할을 우회해 일반 블록 키/태그로 명시한 데이터 팩도 제한한다.
        var explicit=new HashSet<Character>();
        for(var entry:structure.keys().entrySet())for(var hatch:ModBronzeHatches.HATCHES){
            var key=entry.getValue();var state=hatch.block().get().defaultBlockState();
            if(key.blocks().contains(hatch.block().getId())||key.tags().stream().anyMatch(state::is))explicit.add(entry.getKey());
        }
        if(!explicit.isEmpty())for(int y=0;y<structure.height();y++)for(int z=0;z<structure.depth();z++)for(int x=0;x<structure.width();x++)if(explicit.contains(structure.keyAt(x,y,z))){
            var pos=MultiblockValidator.toWorldPos(controller,facing,structure.controllerOffset(),x,y,z);
            if(ModBronzeHatches.isBronze(level.getBlockState(pos).getBlock()))return rejected(scan);
        }
        return scan;
    }
    private static MultiblockScanResult rejected(MultiblockScanResult scan){
        var errors=new ArrayList<>(scan.errors());errors.add(Component.translatable("multiblock.orionstech.bronze_hatch_forbidden"));
        return new MultiblockScanResult(scan.machineId(),false,scan.partPositions(),scan.partCounts(),List.copyOf(errors));
    }
    private BronzeHatchRules(){}
}
