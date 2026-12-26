package dev.oriontech.neoforge.largefurnace;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.ebf.*;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.me.MeLargeFurnace;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.machine.ProcessingRecipes;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import java.util.*;

/** 구조/해치는 Kmutliblock, 배치는 실제 월드의 화로 레시피를 사용한다. */
public final class LargeFurnaceRuntime {
    public static final ResourceLocation ID=ResourceLocation.parse("orionstech:large_furnace");
    private static final String KEY="orionstech:large_furnace_batch";
    private static final String MODE="orionstech:large_furnace_alloy_mode";
    private record Layout(List<BlockPos> parts, ResourceLocation coil, RecipeManager.CachedCheck<SingleRecipeInput,SmeltingRecipe> recipes){}
    private record Batch(CompoundTag data,ItemStack output){}
    private record InputSlot(Container container,int slot,ItemStack stack,int count){}
    private record InputTake(Container container,int slot,int count,ItemStack exemplar){}
    private record InputPlan(int parallel,List<InputTake> takes,ItemStack displayInput){}
    private static final Map<ApiMachineControllerBlockEntity,Layout> LAYOUTS=new WeakHashMap<>();
    private static final Map<ApiMachineControllerBlockEntity,Batch> BATCHES=new WeakHashMap<>();
    private static final Map<ApiMachineControllerBlockEntity,Integer> WAITING=new WeakHashMap<>();
    public static boolean owns(ApiMachineControllerBlockEntity c){return ID.equals(c.targetDefinitionId());}
    public static boolean alloyMode(ApiMachineControllerBlockEntity c){return c.getPersistentData().getBoolean(MODE);}
    public static boolean canSwitchMode(ApiMachineControllerBlockEntity c){return batch(c)==null&&dev.oriontech.neoforge.me.MeMultiblocks.activeSelection(c)==null;}
    public static boolean toggleMode(ApiMachineControllerBlockEntity c){if(!canSwitchMode(c))return false;c.getPersistentData().putBoolean(MODE,!alloyMode(c));WAITING.remove(c);c.setChanged();return true;}
    public static void register(){
        dev.oriontech.neoforge.me.ActiveCrafting.register(ID, MeLargeFurnace.CRAFTING);
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(ID,()->new ItemStack(ModItems.LARGE_FURNACE_CONTROLLER.get()));
        MultiblockRuntimeBehaviors.register(ID,new MultiblockRuntimeBehavior(){
            @Override public Component validateFormation(ServerLevel level,ApiMachineControllerBlockEntity c,Direction facing,StructureDefinition structure){
                LAYOUTS.remove(c);var parts=new ArrayList<BlockPos>();ResourceLocation coil=null;
                for(int y=0;y<structure.height();y++)for(int z=0;z<structure.depth();z++)for(int x=0;x<structure.width();x++){
                    char key=structure.keyAt(x,y,z);if(key!='A'&&key!='B')continue;
                    var pos=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,structure.controllerOffset(),x,y,z);
                    if(!level.hasChunkAt(pos))return Component.translatable("message.orionstech.ebf.unloaded");
                    if(key=='A'){
                        var id=BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
                        if(EbfData.grade(id)<=0)return Component.translatable("message.orionstech.ebf.unknown_coil");
                        if(coil!=null&&!coil.equals(id))return Component.translatable("message.orionstech.ebf.mixed_coils");coil=id;
                    }else if(level.getBlockEntity(pos) instanceof MultiblockPart)parts.add(pos.immutable());
                }
                if(coil==null)return Component.translatable("message.orionstech.ebf.unknown_coil");
                LAYOUTS.put(c,new Layout(List.copyOf(parts),coil,RecipeManager.createCheck(RecipeType.SMELTING)));
                dev.oriontech.neoforge.multiblock.MultiblockCamouflage.track(c,structure);return null;
            }
        });
    }
    public static int duration(int furnaceTicks,int grade){
        long speed=4L<<Math.clamp(grade-1,0,30);return (int)Math.max(1,((long)furnaceTicks+speed-1)/speed);
    }
    private static List<net.minecraft.world.Container> buses(ApiMachineControllerBlockEntity c,PartRole role){
        var result=new ArrayList<net.minecraft.world.Container>();var layout=LAYOUTS.get(c);if(layout==null||!c.isFormed())return result;
        for(var pos:layout.parts())if(c.getLevel().hasChunkAt(pos)&&c.getLevel().getBlockEntity(pos) instanceof ItemBusBlockEntity b&&b.role()==role&&!b.isRemoved())result.add(b);
        return dev.oriontech.neoforge.me.MePorts.items(c,role,result);
    }
    public static List<EnergyInputHatchBlockEntity> energy(ApiMachineControllerBlockEntity c){
        var result=new ArrayList<EnergyInputHatchBlockEntity>();var layout=LAYOUTS.get(c);if(layout==null||!c.isFormed())return result;
        for(var pos:layout.parts())if(c.getLevel().hasChunkAt(pos)&&c.getLevel().getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity h&&!h.isRemoved())result.add(h);
        return result;
    }
    public static long maximumVoltage(ApiMachineControllerBlockEntity c){return energy(c).stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0);}
    public static int maximumParallel(long voltage){return maximumParallel(voltage,2);}
    private static int maximumParallel(long voltage,int powerEach){return powerEach<=0?0:(int)Math.clamp(voltage/powerEach,0,Integer.MAX_VALUE);}
    public static int grade(ApiMachineControllerBlockEntity c){var layout=LAYOUTS.get(c);return layout==null?0:EbfData.grade(layout.coil());}
    public static boolean canFitOutput(ApiMachineControllerBlockEntity controller, dev.oriontech.neoforge.me.MeDeviceEntity device, ItemStack output) {
        List<Container> outputs = device.absorb()
                ? List.of(new dev.oriontech.neoforge.me.MePorts.Items(device, device.data().main, true))
                : buses(controller, PartRole.ITEM_OUTPUT);
        return room(outputs, output) >= output.getCount();
    }
    private static int room(List<net.minecraft.world.Container> buses,ItemStack output){
        long free=0;for(var b:buses)for(int s=0;s<b.getContainerSize();s++){
            if(!dev.oriontech.neoforge.me.MePorts.allows(b,s,output))continue;var held=b.getItem(s);int limit=dev.oriontech.neoforge.me.MePorts.limit(b,output);
            if(held.isEmpty())free+=limit;else if(ItemStack.isSameItemSameComponents(held,output))free+=Math.max(0,limit-held.getCount());
        }return (int)Math.min(Integer.MAX_VALUE,free);
    }
    private static boolean permitted(ItemStack stack,boolean client){
        return !dev.oriontech.neoforge.recipe.MetalDustSmelting.blocked(stack,client);
    }
    public static boolean permitted(ItemStack stack){return permitted(stack,false);}
    public static boolean displayPermitted(ItemStack stack){return permitted(stack,true);}
    private static Batch batch(ApiMachineControllerBlockEntity c){
        var root=c.getPersistentData();if(!root.contains(KEY)){BATCHES.remove(c);return null;}
        var tag=root.getCompound(KEY);var cached=BATCHES.get(c);if(cached!=null&&cached.data()==tag)return cached;
        var output=ItemStack.parseOptional(c.getLevel().registryAccess(),tag.getCompound("output"));
        if(output.isEmpty()||tag.getInt("parallel")<1||tag.getInt("duration")<1||tag.getInt("total")<1){cancel(c);return null;}
        var result=new Batch(tag,output);BATCHES.put(c,result);return result;
    }
    public static void cancel(ApiMachineControllerBlockEntity c){
        dev.oriontech.neoforge.me.MeLargeFurnace.capture(c);
        if(c.getPersistentData().contains(KEY)){c.getPersistentData().remove(KEY);c.setChanged();}BATCHES.remove(c);WAITING.remove(c);active(c,false);
    }
    public static void afterStructureCheck(ApiMachineControllerBlockEntity c){if(owns(c)&&!c.isFormed()){dev.oriontech.neoforge.me.MeLargeFurnace.capture(c);c.getPersistentData().remove(dev.oriontech.neoforge.me.MeJobState.ORIGIN);cancel(c);LAYOUTS.remove(c);}}
    private static void active(ApiMachineControllerBlockEntity c,boolean active){
        var level=c.getLevel();var state=c.getBlockState();if(level!=null&&state.getValue(MachineControllerBlock.ACTIVE)!=active)level.setBlock(c.getBlockPos(),state.setValue(MachineControllerBlock.ACTIVE,active),3);
    }
    private static boolean startSmelting(ApiMachineControllerBlockEntity c,ServerLevel level,List<EnergyInputHatchBlockEntity> energy,MeLargeFurnace.Group group){
        var layout=LAYOUTS.get(c);if(layout==null)return false;
        int powerLimit=maximumParallel(energy.stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0));
        long stored=0;for(var h:energy)stored=Math.min(Integer.MAX_VALUE*2L,stored+h.storedEnergy());
        powerLimit=(int)Math.min(powerLimit,stored/2);
        var inputs=group.inputs();var outputs=group.outputs();
        for(var source:inputs)for(int slot=0;slot<source.getContainerSize();slot++){
            var input=source.getItem(slot);if(input.isEmpty()||!permitted(input))continue;
            var recipe = group.plan() == null ? layout.recipes().getRecipeFor(new SingleRecipeInput(input),level).orElse(null)
                    : group.plan().smelting();
            if (recipe == null || group.spec() != null && !group.spec().inputs().getFirst().key().matches(input)) continue;
            var output=recipe.value().assemble(new SingleRecipeInput(input),level.registryAccess());if(output.isEmpty()||!dev.oriontech.neoforge.recipe.OreCookingRecipes.permitsOutput(input,output,false)||!group.matches(input,output))continue;
            int available=0;for(var b:inputs)for(int s=0;s<b.getContainerSize();s++)if(ItemStack.isSameItemSameComponents(input,b.getItem(s)))available=(int)Math.min(Integer.MAX_VALUE,(long)available+b.getItem(s).getCount());
            int outputLimit=room(outputs,output)/output.getCount();
            if(outputLimit<1){WAITING.put(c,3);continue;}
            if(powerLimit<1){WAITING.put(c,4);continue;}
            int parallel=Math.min(powerLimit,Math.min(available,outputLimit));if(parallel<1)continue;
            var tag=new CompoundTag();tag.putString("recipe",recipe.id().toString());
            // ID 대신 아이템 레지스트리 키를 저장해 재시작 시 숫자 ID 변경을 허용한다.
            tag.putString("input_id",BuiltInRegistries.ITEM.getKey(input.getItem()).toString());
            tag.put("output",output.save(level.registryAccess()));tag.putInt("parallel",parallel);tag.putInt("total",Math.multiplyExact(parallel,output.getCount()));tag.putInt("power_each",2);
            tag.putInt("duration",duration(recipe.value().getCookingTime(),grade(c)));tag.putInt("progress",0);
            group.commit(c);
            var exemplar=input.copyWithCount(1);int remaining=parallel;
            for(var b:inputs)for(int s=0;s<b.getContainerSize()&&remaining>0;s++)if(ItemStack.isSameItemSameComponents(exemplar,b.getItem(s))){int take=Math.min(remaining,b.getItem(s).getCount());b.removeItem(s,take);remaining-=take;}
            c.getPersistentData().put(KEY,tag);BATCHES.put(c,new Batch(tag,output.copy()));WAITING.remove(c);c.setChanged();return true;
        }
        return false;
    }
    private static List<InputSlot> inputSlots(List<Container> containers){
        var slots=new ArrayList<InputSlot>();
        for(var container:containers)for(int slot=0;slot<container.getContainerSize();slot++){
            var stack=container.getItem(slot);if(!stack.isEmpty())slots.add(new InputSlot(container,slot,stack.copy(),stack.getCount()));
        }
        return slots;
    }
    private static InputPlan allocateInputs(ProcessingRecipe recipe,List<InputSlot> slots,int parallel){
        int[] remaining=new int[slots.size()];for(int i=0;i<slots.size();i++)remaining[i]=slots.get(i).count();
        var order=new ArrayList<Integer>();for(int i=0;i<recipe.itemsIn().size();i++)order.add(i);
        order.sort(Comparator.comparingInt(index->{var input=recipe.itemsIn().get(index);int matches=0;for(var slot:slots)if(input.matches(slot.stack()))matches++;return matches;}));
        var takes=new ArrayList<InputTake>();
        for(int index:order){
            var input=recipe.itemsIn().get(index);long needed=(long)input.count()*parallel;
            for(int i=0;i<slots.size()&&needed>0;i++){
                var slot=slots.get(i);if(remaining[i]<=0||!input.matches(slot.stack()))continue;
                int used=(int)Math.min(needed,remaining[i]);
                if(input.consumed()){remaining[i]-=used;takes.add(new InputTake(slot.container(),slot.slot(),used,slot.stack().copyWithCount(1)));}
                needed-=used;
            }
            if(needed>0)return null;
        }
        ItemStack display=takes.isEmpty()?ItemStack.EMPTY:takes.getFirst().exemplar();
        return new InputPlan(parallel,List.copyOf(takes),display);
    }
    private static InputPlan planInputs(ProcessingRecipe recipe,List<Container> containers,int maximum){
        if(maximum<=0||recipe.itemsIn().isEmpty())return null;
        var slots=inputSlots(containers);int low=0,high=maximum;InputPlan best=null;
        while(low<high){int candidate=(int)(low+((long)high-low+1)/2);var plan=allocateInputs(recipe,slots,candidate);if(plan==null)high=candidate-1;else{low=candidate;best=plan;}}
        return best;
    }
    private static long storedPower(List<EnergyInputHatchBlockEntity> hatches){
        long stored=0;for(var hatch:hatches)stored=Math.min(Long.MAX_VALUE-stored,hatch.storedEnergy())+stored;return stored;
    }
    public static boolean supportsAlloy(ProcessingRecipe recipe) {
        return recipe.fluidsIn().isEmpty() && recipe.fluidsOut().isEmpty() && recipe.itemsOut().size() == 1
                && recipe.chanceOutputs().isEmpty() && recipe.chanceFluids().isEmpty();
    }

    private static boolean startAlloy(ApiMachineControllerBlockEntity c,ServerLevel level,List<EnergyInputHatchBlockEntity> energy,MeLargeFurnace.Group group){
        var inputs = group.inputs();
        var outputs = group.outputs();
        long voltage=energy.stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0);long stored=storedPower(energy);
        var recipes = group.plan() == null ? ProcessingRecipes.forMachine(MachineKind.ALLOY_SMELTER,level.getRecipeManager(),false)
                : List.of(group.plan().alloy());
        for(var recipe:recipes){
            if (!supportsAlloy(recipe)) continue;
            var possible=planInputs(recipe,inputs,Integer.MAX_VALUE);if(possible==null)continue;
            var output=recipe.itemsOut().getFirst();int outputLimit=room(outputs,output)/output.getCount();
            if(outputLimit<1){WAITING.put(c,3);continue;}
            int powerEach=recipe.fePerTick();int powerLimit=maximumParallel(voltage,powerEach);
            if(powerLimit<1){WAITING.put(c,6);continue;}
            powerLimit=(int)Math.min(powerLimit,stored/powerEach);
            if(powerLimit<1){WAITING.put(c,4);continue;}
            var plan=planInputs(recipe,inputs,Math.min(possible.parallel(),Math.min(powerLimit,outputLimit)));if(plan==null)continue;
            var tag=new CompoundTag();tag.putString("recipe","alloy/"+recipe.id());
            tag.putString("input_id",BuiltInRegistries.ITEM.getKey(plan.displayInput().getItem()).toString());
            tag.put("output",output.save(level.registryAccess()));tag.putInt("parallel",plan.parallel());
            tag.putInt("total",Math.multiplyExact(plan.parallel(),output.getCount()));
            tag.putInt("duration",duration(recipe.duration(),grade(c)));tag.putInt("progress",0);tag.putInt("power_each",powerEach);
            group.commit(c);
            for(var take:plan.takes()){
                var removed=take.container().removeItem(take.slot(),take.count());
                if(removed.getCount()!=take.count())throw new IllegalStateException("Large furnace alloy input changed during commit");
            }
            c.getPersistentData().put(KEY,tag);BATCHES.put(c,new Batch(tag,output.copy()));WAITING.remove(c);c.setChanged();return true;
        }
        return false;
    }
    /** 네이티브 구조 검사 이후, 이 기계의 레시피 틱에만 연결한다. */
    public static void tick(ApiMachineControllerBlockEntity c,ServerLevel level){
        if(!c.isFormed()){cancel(c);return;}
        if(MachineWorkControl.paused(c)){active(c,false);return;}
        dev.oriontech.neoforge.me.MeLargeFurnace.restore(c);
        var hatches=energy(c);var ordinaryInputs=buses(c,PartRole.ITEM_INPUT);var ordinaryOutputs=buses(c,PartRole.ITEM_OUTPUT);
        var batch = batch(c);
        if (batch == null) {
            WAITING.remove(c);
            for (var group : MeLargeFurnace.groups(c, ordinaryInputs, ordinaryOutputs)) {
                boolean alloy = group.plan() == null ? alloyMode(c) : group.plan().alloy() != null;
                if (alloy ? startAlloy(c, level, hatches, group) : startSmelting(c, level, hatches, group)) break;
            }
            batch = batch(c);
            if (batch == null) { active(c,false); return; }
        }
        var outputs = MeLargeFurnace.outputs(c, ordinaryOutputs);
        if(dev.oriontech.neoforge.me.MeMultiblocks.missingOrigin(c)){active(c,false);return;}
        if(room(outputs,batch.output())<batch.data().getInt("total")){active(c,false);return;}
        int powerEach=batch.data().contains("power_each")?Math.max(1,batch.data().getInt("power_each")):2;
        long required=(long)powerEach*batch.data().getInt("parallel");
        if(maximumParallel(hatches.stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0),powerEach)<batch.data().getInt("parallel")){active(c,false);return;}
        if(!EbfRuntime.consumePower(hatches,required,true)){active(c,false);return;}
        var tag=batch.data();int progress=tag.getInt("progress")+1;tag.putInt("progress",progress);c.recordControlProgress(progress,tag.getInt("duration"));c.setChanged();active(c,true);
        dev.oriontech.neoforge.multiblock.FurnaceSmoke.emit(c,level,ID,true);
        dev.oriontech.neoforge.me.MeLargeFurnace.capture(c);
        if(progress>=tag.getInt("duration")){
            int remaining=tag.getInt("total");
            // 저장소를 같은 서버 틱에 직접 갱신한다. 외부 simulate/execute 핸들러를 호출하지 않는다.
            for(var b:outputs)for(int s=0;s<b.getContainerSize()&&remaining>0;s++){
                if(!dev.oriontech.neoforge.me.MePorts.allows(b,s,batch.output()))continue;var held=b.getItem(s);if(!held.isEmpty()&&!ItemStack.isSameItemSameComponents(held,batch.output()))continue;
                int current=held.isEmpty()?0:held.getCount(),limit=dev.oriontech.neoforge.me.MePorts.limit(b,batch.output());int sent=Math.min(remaining,Math.max(0,limit-current));
                if(sent>0){b.setItem(s,batch.output().copyWithCount(current+sent));remaining-=sent;}
            }
            if(remaining!=0)throw new IllegalStateException("Large furnace output capacity changed within one tick");
            dev.oriontech.neoforge.me.MeMultiblocks.finished(c);c.getPersistentData().remove(KEY);BATCHES.remove(c);c.setChanged();
        }
    }
    /** 0 유휴, 1 작동, 2 구조, 3 출력 공간, 4 전력, 5 수동 정지, 6 해치 전압. */
    public static int progressPercent(ApiMachineControllerBlockEntity c){
        var current=batch(c);
        if(current==null)return 0;
        var data=current.data();
        return dev.oriontech.neoforge.redstone.Control.Sample.percent(data.getInt("progress"),data.getInt("duration"));
    }
    public static int status(ApiMachineControllerBlockEntity c){
        if(!c.isFormed())return 2;if(MachineWorkControl.paused(c))return 5;
        var b=batch(c);if(b==null)return WAITING.getOrDefault(c,0);
        var outputBuses=MeLargeFurnace.outputs(c,buses(c,PartRole.ITEM_OUTPUT));
        if(room(outputBuses,b.output())<b.data().getInt("total"))return 3;
        int powerEach=b.data().contains("power_each")?Math.max(1,b.data().getInt("power_each")):2;
        if(maximumParallel(maximumVoltage(c),powerEach)<b.data().getInt("parallel"))return 6;
        if(!EbfRuntime.consumePower(energy(c),(long)powerEach*b.data().getInt("parallel"),false))return 4;return 1;
    }
    public static int[] view(ApiMachineControllerBlockEntity c){
        var b=batch(c);var tag=b==null?new CompoundTag():b.data();long voltage=maximumVoltage(c);
        int powerEach=b==null?(alloyMode(c)?8:2):tag.contains("power_each")?Math.max(1,tag.getInt("power_each")):2;
        long power=(long)powerEach*tag.getInt("parallel");
        var input=ResourceLocation.tryParse(tag.getString("input_id"));
        return new int[]{c.isFormed()?1:0,tag.getInt("progress"),tag.getInt("duration"),tag.getInt("parallel"),maximumParallel(voltage,powerEach),status(c),
            input==null?0:BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(input)),b==null?0:BuiltInRegistries.ITEM.getId(b.output().getItem()),grade(c),(int)power,(int)(power>>>16),(b == null ? alloyMode(c) : tag.getString("recipe").startsWith("alloy/")) ? 1 : 0,canSwitchMode(c)?1:0};
    }
    /** Jade 등 외부 관찰 UI용 현재 배치 출력 스냅샷. */
    public static ItemStack displayOutput(ApiMachineControllerBlockEntity c){
        var b=batch(c);return b==null?ItemStack.EMPTY:b.output().copyWithCount(b.data().getInt("total"));
    }
    public static long storedEnergy(ApiMachineControllerBlockEntity c){
        long stored=0;for(var hatch:energy(c))stored=Math.min(Long.MAX_VALUE-stored,hatch.storedEnergy())+stored;return stored;
    }
    private LargeFurnaceRuntime(){}
}
