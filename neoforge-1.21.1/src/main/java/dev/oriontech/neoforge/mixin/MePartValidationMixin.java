package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.me.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.*;

/** Extends only ME parts; original matching and voltage rules for all existing parts remain native. */
@Mixin(value=MultiblockValidator.class,priority=1100)
public abstract class MePartValidationMixin {
    @Unique private static final ThreadLocal<MeValidationContext> orionstech$context=new ThreadLocal<>();
    @Inject(method="validate(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Ldev/kmutliblock/multiblock/MachineDefinition;Ldev/kmutliblock/multiblock/StructureDefinition;)Ldev/kmutliblock/multiblock/MultiblockScanResult;",at=@At("HEAD"),remap=false)
    private static void orionstech$begin(ServerLevel level,BlockPos controller,Direction facing,MachineDefinition machine,StructureDefinition structure,CallbackInfoReturnable<MultiblockScanResult> result){orionstech$context.set(new MeValidationContext(controller,machine.id()));}
    @Inject(method="validate(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Ldev/kmutliblock/multiblock/MachineDefinition;Ldev/kmutliblock/multiblock/StructureDefinition;)Ldev/kmutliblock/multiblock/MultiblockScanResult;",at=@At("RETURN"),remap=false)
    private static void orionstech$end(ServerLevel level,BlockPos controller,Direction facing,MachineDefinition machine,StructureDefinition structure,CallbackInfoReturnable<MultiblockScanResult> result){var scan=result.getReturnValue();if(scan.formed())for(var pos:scan.partPositions())if(level.getBlockEntity(pos) instanceof MeDeviceEntity be)be.bindController(controller,machine.id().equals(dev.oriontech.neoforge.distillation.TowerRuntime.ID));if(level.getBlockEntity(controller) instanceof dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity c){MeMultiblocks.invalidate(c);if(scan.formed())dev.oriontech.neoforge.multiblock.MultiblockCamouflage.synchronizeMeParts(c,level,structure,scan.partPositions());}orionstech$context.remove();}
    @Inject(method="matches",at=@At("HEAD"),cancellable=true,remap=false)
    private static void orionstech$match(ServerLevel level,BlockPos pos,char key,KeyDefinition keyDefinition,StructureDefinition structure,List<BlockPos> positions,Map<PartRole,Integer> counts,Map<Character,Integer> blockCounts,Set<ResourceLocation> coils,CallbackInfoReturnable<Boolean> result){
        if(!(level.getBlockEntity(pos) instanceof MeDeviceEntity be))return;var context=orionstech$context.get();
        if(context==null||keyDefinition.controller()||keyDefinition.air()||!structure.replaceableKeys().contains(key)||!be.isAvailableForMultiblock()){result.setReturnValue(false);return;}
        var existing=be.controller();if(existing!=null&&!existing.getBlockPos().equals(context.controller())){result.setReturnValue(false);return;}
        var allowed=structure.keyAllowedParts().getOrDefault(key,structure.allowedParts());var roles=EnumSet.noneOf(PartRole.class);
        if(be.kind()!=MeHatches.Kind.PATTERN){if(allowed.contains(be.role()))roles.add(be.role());}
        else if(!context.machine().getPath().contains("assembly_line")){
            boolean fixed=context.machine().equals(dev.oriontech.neoforge.distillation.TowerRuntime.ID);
            if(allowed.contains(PartRole.ITEM_INPUT)&&!fixed)roles.add(PartRole.ITEM_INPUT);
            if(allowed.contains(PartRole.FLUID_INPUT)&&!context.machine().equals(dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.MACHINE_ID))roles.add(PartRole.FLUID_INPUT);
            if(!roles.isEmpty()&&!fixed&&be.data().absorb){if(allowed.contains(PartRole.ITEM_OUTPUT))roles.add(PartRole.ITEM_OUTPUT);if(allowed.contains(PartRole.FLUID_OUTPUT))roles.add(PartRole.FLUID_OUTPUT);}
        }
        if(roles.isEmpty()){result.setReturnValue(false);return;}positions.add(pos.immutable());for(var role:roles)counts.merge(role,1,Integer::sum);result.setReturnValue(true);
    }
}
