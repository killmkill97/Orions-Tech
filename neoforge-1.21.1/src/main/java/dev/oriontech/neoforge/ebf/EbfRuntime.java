package dev.oriontech.neoforge.ebf;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.*;
import dev.kmutliblock.recipe.*;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class EbfRuntime {
    public static final ResourceLocation ID=ResourceLocation.parse("orionstech:electric_blast_furnace");
    public static final ResourceLocation TMC=ResourceLocation.parse("orionstech:thermobaric_metallurgical_complex");
    private record Layout(List<BlockPos> parts,ResourceLocation coil,BlockPos parallel){}
    public static boolean isFurnace(ResourceLocation id){return ID.equals(id)||TMC.equals(id);}
    public static boolean isTmc(ApiMachineControllerBlockEntity c){return TMC.equals(c.targetDefinitionId());}
    public static int parallelLimit(ApiMachineControllerBlockEntity c){
        var layout=LAYOUTS.get(c);
        if(layout==null||layout.parallel()==null||c.getLevel()==null||!c.getLevel().hasChunkAt(layout.parallel()))return 1;
        return c.getLevel().getBlockEntity(layout.parallel()) instanceof ParallelHatchBlockEntity hatch ? hatch.configuredCores() : 1;
    }
    private static final Map<ApiMachineControllerBlockEntity,Layout> LAYOUTS=new WeakHashMap<>();
    public static boolean owns(ApiMachineControllerBlockEntity c){return isFurnace(c.targetDefinitionId());}
    public static void register(){
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(ID,()->new ItemStack(ModItems.ELECTRIC_BLAST_FURNACE_CONTROLLER.get()));
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(TMC,()->new ItemStack(ModItems.TMC_CONTROLLER.get()));
        var behavior=new MultiblockRuntimeBehavior(){
            @Override public Component validateFormation(ServerLevel level,ApiMachineControllerBlockEntity c,Direction facing,StructureDefinition structure){
                LAYOUTS.remove(c);var parts=new ArrayList<BlockPos>();ResourceLocation coil=null;BlockPos parallel=null;
                for(int y=0;y<structure.height();y++)for(int z=0;z<structure.depth();z++)for(int x=0;x<structure.width();x++){
                    char key=structure.keyAt(x,y,z);if(key!='A'&&key!='B')continue;
                    var pos=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,structure.controllerOffset(),x,y,z);
                    if(!level.hasChunkAt(pos))return Component.translatable("message.orionstech.ebf.unloaded");
                    if(key=='A'){
                        var id=BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
                        if(EbfData.grade(id)<=0)return Component.translatable("message.orionstech.ebf.unknown_coil");
                        if(coil!=null&&!coil.equals(id))return Component.translatable("message.orionstech.ebf.mixed_coils");coil=id;
                    }else if(level.getBlockEntity(pos) instanceof MultiblockPart part){
                        if(part instanceof ParallelHatchBlockEntity)parallel=pos.immutable();
                        else if(part instanceof EnergyInputHatchBlockEntity)parts.add(pos.immutable());
                    }
                }
                if(coil==null)return Component.translatable("message.orionstech.ebf.unknown_coil");
                LAYOUTS.put(c,new Layout(List.copyOf(parts),coil,parallel));
                dev.oriontech.neoforge.multiblock.MultiblockCamouflage.track(c,structure,isTmc(c)?structure.casing():null);return null;
            }
            @Override public ProcessingResult beforeRecipeProgress(ServerLevel level,ApiMachineControllerBlockEntity c,MultiblockRecipe recipe){
                if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(c)){c.setFunctionRecipeSpeed(0);c.setFunctionRecipeEnergyPerTick(0);return ProcessingResult.CONTINUE;}
                var hatches = energyHatches(c);
                int selected = selected(c, maximum(hatches));
                int extra = coilGrade(c) - EbfData.required(recipe.id());
                int delta = 0;
                if (eligible(c, recipe, extra) && PowerTier.forRecipePower(recipe.energyPerTick()).ordinal() <= selected) {
                    var cycle = cycle(c, recipe, selected);
                    if (consumePower(hatches, cycle.power(), true)
                            && (c.thermal == null || c.thermal.work(recipe,cycle.power())))
                        delta = cycle.advance(c.processProgress());
                }
                c.setFunctionRecipeEnergyPerTick(0);
                c.setFunctionRecipeSpeed(delta);
                return ProcessingResult.CONTINUE;
            }
        };
        MultiblockRuntimeBehaviors.register(ID,behavior);
        MultiblockRuntimeBehaviors.register(TMC,behavior);
        MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:ebf/start"),(c,l,p,r)->{c.setFunctionRecipeEnergyPerTick(0);c.setFunctionRecipeSpeed(0);});
        MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:ebf/tick"),(c,l,p,r)->{
            if(c.functionRecipeSpeed()==0&&(c.thermal==null||!c.thermal.working)&&c.getBlockState().getValue(MachineControllerBlock.ACTIVE))l.setBlock(p,c.getBlockState().setValue(MachineControllerBlock.ACTIVE,false),3);
            dev.oriontech.neoforge.multiblock.FurnaceSmoke.emit(c,l,c.targetDefinitionId());
        });
    }
    public static List<EnergyInputHatchBlockEntity> energyHatches(ApiMachineControllerBlockEntity c){
        var result=new ArrayList<EnergyInputHatchBlockEntity>();var layout=LAYOUTS.get(c);if(layout==null||c.getLevel()==null)return result;
        for(var pos:layout.parts())if(c.getLevel().hasChunkAt(pos)&&c.getLevel().getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity hatch&&!hatch.isRemoved())result.add(hatch);
        return result;
    }
    public static int maximum(ApiMachineControllerBlockEntity c){
        return maximum(energyHatches(c));
    }
    private static int maximum(List<EnergyInputHatchBlockEntity> hatches){
        long voltage=hatches.stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0);
        int tier=0;for(var value:PowerTier.values())if(value.voltage()<=voltage)tier=value.ordinal();return tier;
    }
    public static int selected(ApiMachineControllerBlockEntity c){return selected(c,maximum(c));}
    static int selected(ApiMachineControllerBlockEntity c,int maximum){var value=c.getVariable("ebf_selected_tier");int requested=value instanceof Number n?n.intValue():-1;return requested<0?maximum:Math.clamp(requested,0,maximum);}
    public static int coilGrade(ApiMachineControllerBlockEntity c){var layout=LAYOUTS.get(c);return layout==null?0:EbfData.grade(layout.coil());}
    public static boolean allowed(ApiMachineControllerBlockEntity c,MultiblockRecipe recipe){
        return eligible(c,recipe,coilGrade(c)-EbfData.required(recipe.id()))
                && PowerTier.forRecipePower(recipe.energyPerTick()).ordinal()<=selected(c);
    }
    private static boolean eligible(ApiMachineControllerBlockEntity c,MultiblockRecipe recipe,int extra){
        return extra>=0 && c.isFormed() && EbfGasRecipes.accepts(c,recipe.id());
    }
    public static int steps(MultiblockRecipe recipe,int selected){return Math.max(0,selected-PowerTier.forRecipePower(recipe.energyPerTick()).ordinal());}
    public static int speed(MultiblockRecipe recipe,int selected){return 1<<steps(recipe,selected);}
    public static long power(MultiblockRecipe recipe,int selected){return overclockPower(recipe.energyPerTick(),steps(recipe,selected));}
    private static long overclockPower(long power,int steps){for(int i=0;i<steps;i++)power=Math.multiplyExact(power,4);return power;}

    /** 컨트롤러의 저장 진행도는 원본 레시피 기준이다. 코일 보정 틱과 정수로 왕복해 누적 오차를 피한다. */
    public record Cycle(int base, int adjusted, int speed, long power) {
        public int duration() { return Math.ceilDiv(adjusted, speed); }
        private int work(int progress) { return (int) ((long) Math.min(progress, base) * adjusted / base); }
        public int elapsed(int progress) { return progress >= base ? duration() : work(progress) / speed; }
        public int advance(int progress) {
            long next = Math.min(adjusted, (long) work(progress) + speed);
            return (int) Math.ceilDiv(next * base, adjusted) - progress;
        }
    }

    public static Cycle cycle(MultiblockRecipe recipe, int selected, int extraGrades) {
        int ticks = recipe.durationTicks();
        long power = recipe.energyPerTick();
        for (int i = 0; i < extraGrades; i++) {
            // 각 단계에서 90%와 85%(17/20)를 반올림한다. long 전력은 곱셈 전에 몫과 나머지로 나눈다.
            int reducedTicks = (int) ((ticks * 9L + 5) / 10);
            long reducedPower = power / 20 * 17 + (power % 20 * 17 + 10) / 20;
            if (ticks == reducedTicks && power == reducedPower) break;
            ticks = reducedTicks;
            power = reducedPower;
        }
        // 전압 요구량과 오버클록 단계는 할인 전 레시피를 기준으로 유지한다.
        int steps = steps(recipe, selected);
        return new Cycle(recipe.durationTicks(), ticks, 1 << steps, overclockPower(power, steps));
    }
    public static Cycle cycle(ApiMachineControllerBlockEntity c, MultiblockRecipe recipe, int selected) {
        var cycle = cycle(recipe, selected, coilGrade(c) - EbfData.required(recipe.id()));
        return c.batchParallel()==1 ? cycle : new Cycle(cycle.base(),cycle.adjusted(),cycle.speed(),
                Math.multiplyExact(cycle.power(),c.batchParallel()));
    }
    public static boolean consumePower(List<EnergyInputHatchBlockEntity> hatches,long required,boolean execute){
        long left=required;for(var hatch:hatches){left-=Math.min(left,hatch.storedEnergy());if(left==0)break;}if(left>0)return false;
        if(execute){left=required;for(var hatch:hatches){long used=Math.min(left,hatch.storedEnergy());if(used>0&&!hatch.consumeEnergy(used,false))throw new IllegalStateException("Energy hatch changed during server tick");left-=used;if(left==0)break;}}
        return true;
    }
    public static MultiblockRecipe current(ApiMachineControllerBlockEntity c){try{return MultiblockRecipeRegistry.get(ResourceLocation.parse(c.currentRecipeId())).orElse(null);}catch(Exception ignored){return null;}}
    /** 0 idle, 1 running, 2 incomplete structure, 3 coil, 4 selected voltage, 5 power, 6 output space, 7 stopped, 8 pressure requirement. */
    public static int status(ApiMachineControllerBlockEntity c){
        var recipe=current(c);
        int selected=selected(c);
        return status(c, recipe, selected, recipe==null?0:cycle(c,recipe,selected).power());
    }
    static int status(ApiMachineControllerBlockEntity c,MultiblockRecipe recipe,int selected,long power){
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(c))return 7;
        if(c.thermal!=null && c.thermal.tripped)return 9;
        if(!c.isFormed())return 2;
        if(!c.recipePressure.available(recipe,c.batchParallel()))return 8;
        if(recipe==null)return 0;
        if(coilGrade(c)<EbfData.required(recipe.id()))return 3;
        if(PowerTier.forRecipePower(recipe.energyPerTick()).ordinal()>selected)return 4;
        if(!consumePower(energyHatches(c),power,false))return 5;
        return c.getBlockState().getValue(MachineControllerBlock.ACTIVE)?1:6;
    }
    private EbfRuntime(){}
}



