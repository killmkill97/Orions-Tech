package dev.oriontech.neoforge.coke;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.*;
import dev.kmutliblock.recipe.*;
import dev.oriontech.neoforge.registry.*;
import dev.oriontech.neoforge.multiblock.MultiblockCamouflage;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import java.util.*;

public final class CokeOvenRuntime {
    public static final ResourceLocation ID=ModBlocks.COKE_OVEN_ID;
    public static final int BASE_TIME=1600;
    private static final Map<ApiMachineControllerBlockEntity,List<BlockPos>> PARTS=new WeakHashMap<>();
    public static boolean committed(ApiMachineControllerBlockEntity c){return Boolean.TRUE.equals(c.getVariable("coke_committed"));}
    public static CokeRecipe batch(ApiMachineControllerBlockEntity c){try{return CokeRecipe.valueOf(String.valueOf(c.getVariable("coke_recipe")));}catch(Exception ignored){return null;}}
    public static MultiblockRecipe processingRecipe(){
        return new MultiblockRecipe(ResourceLocation.parse("orionstech:coke_oven/process"),ID,"coking",List.of(),List.of(),List.of(),List.of(),BASE_TIME,0,
                "orionstech:coke_start","orionstech:coke_tick","orionstech:coke_finish","orionstech:coke_fail","main");
    }
    public static void register(){
        MultiblockRecipeRegistry.registerBuiltin(processingRecipe());
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(ID,()->new ItemStack(ModItems.COKE_OVEN_CONTROLLER.get()));
        MultiblockRuntimeBehaviors.register(ID,new MultiblockRuntimeBehavior(){
            @Override public net.minecraft.network.chat.Component validateFormation(ServerLevel level,ApiMachineControllerBlockEntity c,Direction facing,StructureDefinition structure){
                MultiblockCamouflage.track(c,structure);var positions=new ArrayList<BlockPos>();
                for(int y=0;y<structure.height();y++)for(int z=0;z<structure.depth();z++)for(int x=0;x<structure.width();x++)if(structure.keyAt(x,y,z)=='A'){
                    var part=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,structure.controllerOffset(),x,y,z);
                    var entity=level.getBlockEntity(part);if(entity instanceof ItemBusBlockEntity||entity instanceof FluidHatchBlockEntity)positions.add(part);
                }
                PARTS.put(c,List.copyOf(positions));return null;
            }
            @Override public ProcessingResult beforeRecipeProgress(ServerLevel level,ApiMachineControllerBlockEntity c,MultiblockRecipe recipe){
                if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(c)){c.setFunctionRecipeSpeed(0);c.setFunctionRecipeEnergyPerTick(0);return ProcessingResult.CONTINUE;}
                var batch=batch(c);if(!committed(c)||batch==null)return ProcessingResult.ABORT;
                c.setFunctionRecipeSpeed(hasRoom(c,batch)?BASE_TIME/batch.ticks:0);return ProcessingResult.CONTINUE;
            }
        });
        MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:coke_start"),(c,level,pos,r)->start(c));
        MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:coke_tick"),(c,level,pos,r)->{if(c.functionRecipeSpeed()==0&&c.getBlockState().getValue(MachineControllerBlock.ACTIVE))level.setBlock(pos,c.getBlockState().setValue(MachineControllerBlock.ACTIVE,false),3);});
        MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:coke_finish"),(c,level,pos,r)->finish(c));
        MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:coke_fail"),(c,level,pos,r)->{c.setVariable("coke_committed",false);c.setVariable("coke_recipe","");});
    }
    private static List<net.minecraft.world.level.block.entity.BlockEntity> parts(ApiMachineControllerBlockEntity c){
        var result=new ArrayList<net.minecraft.world.level.block.entity.BlockEntity>();if(c.getLevel()==null||!c.isFormed())return result;
        // 재접속 직후에도 형성 검증이 목록을 등록한다. 매 틱 27개 블록을 다시 탐색하지 않는다.
        for(var pos:PARTS.getOrDefault(c,List.of()))if(c.getLevel().hasChunkAt(pos)){var be=c.getLevel().getBlockEntity(pos);if(be instanceof ItemBusBlockEntity||be instanceof FluidHatchBlockEntity)result.add(be);}
        return result;
    }
    public static List<net.neoforged.neoforge.fluids.capability.IFluidHandler> fluidOutputs(ApiMachineControllerBlockEntity c){return dev.oriontech.neoforge.me.MePorts.fluids(c,PartRole.FLUID_OUTPUT,parts(c).stream().filter(be->be instanceof FluidHatchBlockEntity hatch&&hatch.role()==PartRole.FLUID_OUTPUT).map(be->(FluidHatchBlockEntity)be).toList());}
    private static List<net.minecraft.world.Container> buses(ApiMachineControllerBlockEntity c,PartRole role){return dev.oriontech.neoforge.me.MePorts.items(c,role,parts(c).stream().filter(be->be instanceof ItemBusBlockEntity bus&&bus.role()==role).map(be->(ItemBusBlockEntity)be).toList());}
    private static int free(ItemStack stored,ItemStack output){return stored.isEmpty()?output.getMaxStackSize():ItemStack.isSameItemSameComponents(stored,output)?Math.max(0,stored.getMaxStackSize()-stored.getCount()):0;}
    public static boolean hasItemRoom(ApiMachineControllerBlockEntity c,CokeRecipe recipe){
        var output=recipe.output();int room=dev.oriontech.neoforge.filter.SlotFilters.allows(c,1,output)?free(CokeOvenInventory.read(c,1),output):0;
        for(var bus:buses(c,PartRole.ITEM_OUTPUT))for(int slot=0;slot<bus.getContainerSize();slot++){
            if(!dev.oriontech.neoforge.me.MePorts.allows(bus,slot,output))continue;
            var held=bus.getItem(slot);
            if(held.isEmpty()||ItemStack.isSameItemSameComponents(held,output))
                room+=Math.max(0,dev.oriontech.neoforge.me.MePorts.limit(bus,output)-held.getCount());
            if(room>=output.getCount())return true;
        }
        return room>=output.getCount();
    }
    public static boolean hasFluidRoom(ApiMachineControllerBlockEntity c,CokeRecipe recipe){
        return transferFluid(c,recipe,FluidAction.SIMULATE);
    }
    private static boolean transferFluid(ApiMachineControllerBlockEntity c,CokeRecipe recipe,FluidAction action){
        var remaining=recipe.fluidOutput();
        if(remaining.isEmpty())return true;
        for(var hatch:fluidOutputs(c)){
            remaining.shrink(hatch.fill(remaining,action));
            if(remaining.isEmpty())return true;
        }
        return false;
    }
    public static boolean hasRoom(ApiMachineControllerBlockEntity c,CokeRecipe recipe){if(dev.oriontech.neoforge.me.MeLegacyWork.active(c))return dev.oriontech.neoforge.me.MeLegacyWork.room(c);return hasItemRoom(c,recipe)&&hasFluidRoom(c,recipe);}
    private static void pullInput(ApiMachineControllerBlockEntity c){
        var stored=CokeOvenInventory.read(c,0);
        for(var bus:buses(c,PartRole.ITEM_INPUT))for(int slot=0;slot<bus.getContainerSize();slot++){
            var offered=bus.getItem(slot);if(!dev.oriontech.neoforge.filter.SlotFilters.allows(c,0,offered))continue;if(offered.isEmpty()||CokeRecipe.find(offered)==null||!stored.isEmpty()&&!ItemStack.isSameItemSameComponents(stored,offered))continue;
            int amount=Math.min(offered.getCount(),stored.isEmpty()?offered.getMaxStackSize():stored.getMaxStackSize()-stored.getCount());
            if(amount<=0)continue;stored=stored.isEmpty()?offered.copyWithCount(amount):stored.copyWithCount(stored.getCount()+amount);
            var remainder=offered.copy();remainder.shrink(amount);bus.setItem(slot,remainder);CokeOvenInventory.write(c,0,stored);
        }
    }
    private static void start(ApiMachineControllerBlockEntity c){
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(c))return;
        if(dev.oriontech.neoforge.me.MeLegacyWork.start(c))return;
        c.setVariable("coke_committed",false);c.setVariable("coke_recipe","");pullInput(c);
        var input=CokeOvenInventory.read(c,0);var recipe=CokeRecipe.find(input);if(recipe==null||!hasRoom(c,recipe))return;
        input.shrink(1);CokeOvenInventory.write(c,0,input);c.setVariable("coke_recipe",recipe.name());c.setVariable("coke_committed",true);
    }
    private static void finish(ApiMachineControllerBlockEntity c){
        if(dev.oriontech.neoforge.me.MeLegacyWork.finish(c))return;
        var recipe=batch(c);if(!committed(c)||recipe==null)return;
        // 동일 서버 틱의 마지막 진행 직전에 전량 공간을 검사했으므로 중간 전송으로 분할 소실하지 않는다.
        transferFluid(c,recipe,FluidAction.EXECUTE);
        var output=recipe.output();for(var bus:buses(c,PartRole.ITEM_OUTPUT)){output=dev.oriontech.neoforge.me.MePorts.insert(bus,output);if(output.isEmpty())break;}
        if(!output.isEmpty()){var stored=CokeOvenInventory.read(c,1);CokeOvenInventory.write(c,1,stored.isEmpty()?output:stored.copyWithCount(stored.getCount()+output.getCount()));}
        c.setVariable("coke_committed",false);c.setVariable("coke_recipe","");
    }
    /** 0 유휴, 1 작동, 2 구조, 3 아이템 출력, 4 유체 출력 공간 부족. */
    public static int status(ApiMachineControllerBlockEntity c){
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(c))return 5;
        if(!c.isFormed())return 2;if(dev.oriontech.neoforge.me.MeLegacyWork.active(c))return dev.oriontech.neoforge.me.MeLegacyWork.room(c)?1:3;var recipe=committed(c)?batch(c):CokeRecipe.find(CokeOvenInventory.read(c,0));if(recipe==null)return 0;
        if(!hasItemRoom(c,recipe))return 3;if(!hasFluidRoom(c,recipe))return 4;return committed(c)?1:0;
    }
}

