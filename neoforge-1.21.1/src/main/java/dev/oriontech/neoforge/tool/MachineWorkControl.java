package dev.oriontech.neoforge.tool;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.boiler.BoilerBlockEntity;
import dev.oriontech.neoforge.generator.GeneratorBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.Set;

/** BlockEntity의 NeoForge persistent data로 사용자가 선택한 정지를 저장한다. */
public final class MachineWorkControl {
    private static final String KEY="orionstech:work_paused";
    private static final Set<String> CONTROLLERS=Set.of("large_gas_turbine","large_combustion_generator","air_compressor","fluid_drill","distillation_tower","steam_furnace","coke_oven","electric_blast_furnace","thermobaric_metallurgical_complex","large_metal_forming_complex","large_electrolyzer","large_furnace","mineral_drill","large_mineral_drill","large_chemical_reactor");
    public static boolean supports(BlockEntity be){
        if(be instanceof dev.oriontech.neoforge.battery.TurboChargerBlockEntity)return true;
        if(be instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity)return true;
        if(be instanceof SingleMachineBlockEntity||be instanceof BoilerBlockEntity||be instanceof GeneratorBlockEntity)return true;
        return be instanceof ApiMachineControllerBlockEntity c&&c.targetDefinitionId()!=null
            &&c.targetDefinitionId().getNamespace().equals("orionstech")&&CONTROLLERS.contains(c.targetDefinitionId().getPath());
    }
    public static boolean manual(BlockEntity be){return be!=null&&be.getPersistentData().getBoolean(KEY);}
    public static boolean paused(BlockEntity be){
        return manual(be) || be instanceof SingleMachineBlockEntity machine && machine.controls!=null && machine.controls.paused
                || be instanceof GeneratorBlockEntity generator && generator.redstonePaused()
                || be instanceof ApiMachineControllerBlockEntity c && c.redstonePaused();
    }
    public static void setPaused(BlockEntity be,boolean paused){
        if(!supports(be))return;
        be.getPersistentData().putBoolean(KEY,paused);be.setChanged();
        if(paused)deactivate(be);
    }
    public static void deactivate(BlockEntity be){
        var level=be.getLevel();var state=be.getBlockState();
        if(level!=null&&!level.isClientSide&&level.getBlockEntity(be.getBlockPos())==be
            &&state.hasProperty(BlockStateProperties.LIT)&&state.getValue(BlockStateProperties.LIT))
            level.setBlock(be.getBlockPos(),state.setValue(BlockStateProperties.LIT,false),3);
    }
    /** 구조 검사/파괴 처리는 외부 API에 남기고 레시피 단계만 보류한다. */
    public static boolean holdController(ApiMachineControllerBlockEntity c){
        if(!supports(c)||!paused(c)||!c.isFormed())return false;
        c.setFunctionRecipeSpeed(0);deactivate(c);return true;
    }
    private MachineWorkControl(){}
}


