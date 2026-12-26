package dev.oriontech.neoforge.me;

import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.recipe.*;
import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.neoforge.filter.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime;
import dev.oriontech.neoforge.vacuum.VacuumCoolerRuntime;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.machine.FluidInputPlan;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.multiblock.InheritedMachineRecipes;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
import java.util.function.*;

/** One selected pattern is a transaction boundary. Ordinary inputs are never added to that boundary. */
public final class MeMultiblocks {
    private static final String ORIGIN="orionstech_me_work_origin";
    public record Selection(MeDeviceEntity device,int slot){}
    private record Prepared(String recipe,Selection selection){}
    private static final Map<ApiMachineControllerBlockEntity,Prepared> PREPARED=new WeakHashMap<>();
    /** Only the controller that accepted the final scan may claim its ME parts. */
    public static List<MeDeviceEntity> bindParts(ApiMachineControllerBlockEntity c, List<BlockPos> positions) {
        if (!(c.getLevel() instanceof ServerLevel level)) return List.of();
        PREPARED.remove(c);
        if (positions.isEmpty()) return List.of();
        List<MeDeviceEntity> found = null;
        for (var pos : positions) {
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof MeDeviceEntity device)
                    || device.data() == null) continue;
            device.bindController(c.getBlockPos(), dev.oriontech.neoforge.distillation.TowerRuntime.owns(c));
            if (found == null) found = new ArrayList<>();
            found.add(device);
        }
        return found == null ? List.of() : List.copyOf(found);
    }

    public static List<MeDeviceEntity> devices(ApiMachineControllerBlockEntity c) {
        var devices = c.meDevices();
        for (int i = 0; i < devices.size(); i++) {
            if (devices.get(i).data() == null) return devices.stream().filter(d -> d.data() != null).toList();
        }
        return devices;
    }
    public static boolean hasDevices(ApiMachineControllerBlockEntity c){return !devices(c).isEmpty();}
    public static boolean configured(ApiMachineControllerBlockEntity c,MultiblockRecipe r){if(!c.isFormed()||dev.oriontech.neoforge.tool.MachineWorkControl.paused(c))return false;if(dev.oriontech.neoforge.ebf.EbfRuntime.owns(c)&&!dev.oriontech.neoforge.ebf.EbfRuntime.allowed(c,r))return false;if(dev.oriontech.neoforge.distillation.TowerRuntime.owns(c)&&!dev.oriontech.neoforge.distillation.TowerRuntime.allowed(c,r))return false;return c.getLevel() instanceof ServerLevel level&&MultiblockRecipeCallbacks.testCondition(r,c,level,c.getBlockPos());}
    public static boolean roomForRequest(MeDeviceEntity be,MultiblockRecipe r){var c=be.controller();if(be.fixedOutputs())return dev.oriontech.neoforge.distillation.TowerRuntime.blocked(c,r)==0;List<OutputPlan.Port> itemPorts;List<FluidOutputPlan.Port> fluidPorts;if(be.absorb()){itemPorts=itemPorts(be);fluidPorts=fluidPorts(be);}else{var buses=new ArrayList<ItemBusBlockEntity>();var hatches=new ArrayList<FluidHatchBlockEntity>();for(var pos:((MeControllerAccess)(Object)c).orionstech$parts())if(c.getLevel().hasChunkAt(pos)){var part=c.getLevel().getBlockEntity(pos);if(part instanceof ItemBusBlockEntity b&&b.role()==PartRole.ITEM_OUTPUT)buses.add(b);if(part instanceof FluidHatchBlockEntity h&&h.role()==PartRole.FLUID_OUTPUT)hatches.add(h);}itemPorts=new ArrayList<>(OutputPlan.buses(buses));fluidPorts=new ArrayList<>(FluidOutputPlan.hatches(hatches));for(var d:devices(c)){if(d.kind()==MeHatches.Kind.ITEM_OUTPUT)itemPorts.addAll(itemPorts(d));if(d.kind()==MeHatches.Kind.FLUID_OUTPUT)fluidPorts.addAll(fluidPorts(d));}}return OutputPlan.apply(itemPorts,r.itemOutputs().stream().map(o->new ItemStack(BuiltInRegistries.ITEM.get(o.itemId()),o.count())).toList(),false)&&FluidOutputPlan.apply(fluidPorts,r.fluidOutputs().stream().map(o->new FluidStack(BuiltInRegistries.FLUID.get(o.fluidId()),o.amountMb())).toList(),false);}
    private static Selection origin(ApiMachineControllerBlockEntity c){var t=c.getPersistentData().getCompound(ORIGIN);if(!t.hasUUID("id"))return null;for(var d:devices(c))if(d.id().equals(t.getUUID("id")))return new Selection(d,t.getInt("slot"));return null;}
    public static Selection activeSelection(ApiMachineControllerBlockEntity c){return origin(c);}
    public static boolean keepOptionalRemainder(ApiMachineControllerBlockEntity c,ItemStack stack){var s=origin(c);if(s==null||!s.device.absorb()||stack.isEmpty())return false;s.device.data().extraOutputs.add(new MeBuffer.Stack(MeKey.of(stack),stack.getCount()));s.device.changed();return true;}
    public static void begin(ApiMachineControllerBlockEntity c,Selection selected){var t=new net.minecraft.nbt.CompoundTag();t.putUUID("id",selected.device.id());t.putUUID("token",java.util.UUID.randomUUID());t.putInt("slot",selected.slot);c.getPersistentData().put(ORIGIN,t);selected.device.changed();c.setChanged();}
    public static boolean missingOrigin(ApiMachineControllerBlockEntity c){return c.getPersistentData().contains(ORIGIN)&&(origin(c)==null||!MeJobState.owns(c));}
    public static void prepare(ApiMachineControllerBlockEntity c,MultiblockRecipe r){
        if(c.getPersistentData().contains(ORIGIN))return;
        if(MeJobState.active(c)){
            PREPARED.put(c,new Prepared(r.id().toString(),null));
            return;
        }
        // Match the pattern once per recipe, then reserve all copies from that same slot.
        if(c.batchParallel()>1)r=MultiblockRecipeRegistry.get(r.id()).orElseThrow();
        for(var d:devices(c)){
            if(d.kind()!=MeHatches.Kind.PATTERN||d.data().hasExtraOutputs()||!d.data().job.isEmpty())continue;
            if (c.hasActiveCraftingModule() && d.controller() != c) continue;
            for(int i=0;i<18;i++){
                if(d.data().returning[i]||d.data().hasCancelPending(i)||d.data().inputs[i].isEmpty())continue;
                var spec=d.spec(i);
                if(spec!=null&&(MeLegacyWork.applies(c)?MeLegacyWork.plan(c,spec)!=null:matchesRequest(c,spec,r)&&catalystAvailable(c,r,spec))&&d.data().inputs[i].consume(spec.inputs(),false)){
                    PREPARED.put(c,new Prepared(r.id().toString(),new Selection(d,i)));
                    return;
                }
            }
        }
        PREPARED.put(c,new Prepared(r.id().toString(),null));
    }
    public static Selection selection(ApiMachineControllerBlockEntity c,MultiblockRecipe r){if(c.getPersistentData().contains(ORIGIN))return origin(c);var p=PREPARED.get(c);if(p==null||!p.recipe.equals(r.id().toString())){prepare(c,r);p=PREPARED.get(c);}return p==null?null:p.selection;}
    private static boolean matchesRequest(ApiMachineControllerBlockEntity c, MePatternSpec spec, MultiblockRecipe recipe) {
        if (c.hasActiveCraftingModule() && InheritedMachineRecipes.isInherited(recipe))
            return ActiveCrafting.matches(spec, InheritedMachineRecipes.source(recipe));
        return matches(spec, recipe);
    }

    public static boolean canProcess(MeDeviceEntity be, MePatternSpec spec) {
        var c = be.controller();
        if (c == null || be.data() == null || be.data().hasExtraOutputs() || !(c.getLevel() instanceof ServerLevel)) return false;
        if (!be.data().job.isEmpty() && !ownsDeviceJob(c, be)) return false;
        var adapter = ActiveCrafting.adapter(c);
        if (adapter != null) return adapter.canProcess(be, spec);
        if (MeLegacyWork.applies(c)) return MeLegacyWork.canProcess(be, spec);
        if (dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime.owns(c)) return MeLargeFurnace.canProcess(be, spec);
        for (var r : MultiblockRecipeRegistry.forMultiblock(c.targetDefinitionId()))
            if (matchesRequest(c, spec, r) && catalystAvailable(c, r, spec) && configured(c, r) && roomForRequest(be, r)) return true;
        return false;
    }
    public static boolean ownsDeviceJob(ApiMachineControllerBlockEntity c,MeDeviceEntity be){var tag=c.getPersistentData().getCompound(ORIGIN);return tag.hasUUID("id")&&tag.getUUID("id").equals(be.id())&&MeJobState.owns(c);}

    private static final Map<MePatternSpec,IdentityHashMap<MultiblockRecipe,Boolean>> MATCHES=new WeakHashMap<>();
    private static int matchEpoch=-1;
    public static boolean matches(MePatternSpec spec,MultiblockRecipe r){int epoch=RecipeFilterEpoch.generation;if(matchEpoch!=epoch){MATCHES.clear();matchEpoch=epoch;}var cache=MATCHES.computeIfAbsent(spec,k->new IdentityHashMap<>());return cache.computeIfAbsent(r,recipe->matchesUncached(spec,recipe));}
    private static Map<Item, Long> catalysts(MultiblockRecipe recipe) {
        // Inherited recipes reserve and return catalysts through their original ingredient predicates.
        if (InheritedMachineRecipes.isInherited(recipe)) return Map.of();
        Item fixed = VacuumCoolerRuntime.requiresAirIntake(recipe)
                ? ModItems.AIR_INTAKE.get() : PrecisionLaserEngraverRuntime.catalystFor(recipe);
        Map<Item, Long> required = null;
        for (var input : recipe.itemInputs()) {
            if (input.consumed()) continue;
            if (required == null) required = new HashMap<>();
            required.merge(BuiltInRegistries.ITEM.get(input.itemId()), (long) input.count(), Math::addExact);
        }
        if (required == null) return fixed == null ? Map.of() : Map.of(fixed, 1L);
        if (fixed != null) required.putIfAbsent(fixed, 1L);
        return required;
    }

    private static boolean isCatalyst(MeKey key, Map<Item, Long> required) {
        return !required.isEmpty() && key != null && !key.isFluid() && required.containsKey(key.item().getItem());
    }

    private static boolean catalystAvailable(ApiMachineControllerBlockEntity c, MultiblockRecipe r, MePatternSpec spec) {
        for (var entry : catalysts(r).entrySet()) {
            Item item = entry.getKey();
            long needed = entry.getValue();
            if (spec != null) {
                long supplied = 0;
                for (var input : spec.inputs()) if (!input.key().isFluid() && input.key().item().is(item))
                    supplied = Math.addExact(supplied, input.amount());
                if (supplied == needed) continue;
                if (supplied != 0) return false;
            }
            for (var pos : ((MeControllerAccess)(Object)c).orionstech$parts()) {
                if (!c.getLevel().hasChunkAt(pos)) continue;
                var part = c.getLevel().getBlockEntity(pos);
                if (part instanceof ItemBusBlockEntity bus && bus.role() == PartRole.ITEM_INPUT) {
                    needed -= bus.extractMatching(item, (int)Math.min(Integer.MAX_VALUE, needed), true);
                } else if (part instanceof MeDeviceEntity hatch && hatch.kind() == MeHatches.Kind.ITEM_INPUT && hatch.data() != null) {
                    for (var stack : hatch.data().main.entries())
                        if (!stack.key().isFluid() && stack.key().item().is(item)) needed -= stack.amount();
                }
                if (needed <= 0) break;
            }
            if (needed > 0) return false;
        }
        return true;
    }

    private static boolean retainedRecipeInput(MultiblockRecipe recipe, MultiblockRecipe.ItemInput input) {
        return !input.consumed() || VacuumCoolerRuntime.requiresAirIntake(recipe) && input.itemId().equals(ModItems.AIR_INTAKE.getId());
    }

    private static boolean matchesUncached(MePatternSpec spec,MultiblockRecipe r){
        if (spec.inputs().isEmpty()) return false;
        var required = catalysts(r);
        var supplied = new HashMap<Item, Long>();
        var inherited = InheritedMachineRecipes.source(r);
        long[] consumed = null;
        if (inherited != null) {
            consumed = patternConsumption(spec, inherited);
            if (consumed == null) return false;
        } else {
            var expected=new HashMap<String,Long>();for(var in:spec.inputs()){
                if (isCatalyst(in.key(), required)) {
                    supplied.merge(in.key().item().getItem(), in.amount(), Math::addExact);
                    continue;
                }
                String id=in.key().isFluid()?"f:"+BuiltInRegistries.FLUID.getKey(in.key().fluid().getFluid()):"i:"+BuiltInRegistries.ITEM.getKey(in.key().item().getItem());expected.merge(id,in.amount(),Math::addExact);}
            if (!required.entrySet().containsAll(supplied.entrySet())) return false;
            var actual=new HashMap<String,Long>();for(var in:r.itemInputs())if(!retainedRecipeInput(r, in))actual.merge("i:"+in.itemId(),(long)in.count(),Math::addExact);for(var in:r.fluidInputs())actual.merge("f:"+in.fluidId(),(long)in.amountMb(),Math::addExact);if(!expected.equals(actual))return false;
        }
        var possible=new HashMap<MeKey,Long>();for(var o:r.itemOutputs())possible.merge(MeKey.of(new ItemStack(BuiltInRegistries.ITEM.get(o.itemId()))),(long)o.count(),Math::addExact);for(var o:r.fluidOutputs())possible.merge(MeKey.of(new FluidStack(BuiltInRegistries.FLUID.get(o.fluidId()),1)),(long)o.amountMb(),Math::addExact);
        for(var chance:ChanceMultiblockOutputs.possible(r.id()))possible.merge(MeKey.of(chance.stack()),(long)chance.stack().getCount(),Math::addExact);
        if (inherited != null) {
            for (var chance : inherited.chanceOutputs()) possible.merge(MeKey.of(chance.stack()), (long)chance.stack().getCount(), Long::sum);
            for (var chance : inherited.chanceFluids()) possible.merge(MeKey.of(chance.stack()), (long)chance.stack().getAmount(), Long::sum);
        }
        var products = Set.copyOf(possible.keySet());
        if (inherited != null) {
            for (int i = 0; i < consumed.length; i++) {
                var input = spec.inputs().get(i);
                if (input.amount() > consumed[i]) possible.merge(input.key(), input.amount() - consumed[i], Long::sum);
            }
        }
        if (!supplied.isEmpty()) for (var input : spec.inputs())
            if (isCatalyst(input.key(), required)) possible.merge(input.key(), input.amount(), Math::addExact);
        var wanted=new HashMap<MeKey,Long>();for(var out:spec.outputs())wanted.merge(out.key(),out.amount(),Math::addExact);for(var out:wanted.entrySet())if(possible.getOrDefault(out.getKey(),0L)<out.getValue())return false;return wanted.keySet().stream().anyMatch(products::contains);
    }
    private record InputSlot(Supplier<MeKey> key,LongSupplier amount,LongConsumer remove){}
    private static List<InputSlot> slots(MeDeviceEntity be,MeBuffer buffer){var slots=new ArrayList<InputSlot>();for(int i=0;i<MeBuffer.SIZE;i++){int index=i;slots.add(new InputSlot(()->buffer.key(index),()->buffer.amount(index),n->{buffer.extract(index,n,false);be.changed();}));}return slots;}
    private static List<InputSlot> regularInputs(ApiMachineControllerBlockEntity c,List<ItemBusBlockEntity> buses,List<FluidHatchBlockEntity> hatches){var out=new ArrayList<InputSlot>();for(var b:buses)for(var entry:b.storedItems()){int index=entry.getKey();out.add(new InputSlot(()->MeKey.of(b.getItem(index)),()->b.getItem(index).getCount(),n->b.removeItem(index,(int)n)));}for(var h:hatches)out.add(new InputSlot(()->MeKey.of(h.storedFluid()),()->h.storedFluid().getAmount(),n->{if(!h.drainFluid(h.storedFluid().getFluid(),(int)n,true))throw new IllegalStateException("Validated native fluid input changed");}));for(var d:devices(c))if(d.kind().input())out.addAll(slots(d,d.data().main));return out;}
    private static boolean requirements(MeBuffer buffer,MultiblockRecipe recipe,boolean execute){var slots=new ArrayList<InputSlot>();for(int i=0;i<MeBuffer.SIZE;i++){int index=i;slots.add(new InputSlot(()->buffer.key(index),()->buffer.amount(index),n->buffer.extract(index,n,false)));}return consume(slots,recipe,execute,1);}
    static long[] patternConsumption(MePatternSpec pattern, ProcessingRecipe recipe) {
        long needed = recipe.itemsIn().stream().mapToLong(ProcessingRecipe.ItemInput::count).sum()
                + recipe.fluidIngredients().stream().mapToLong(ProcessingRecipe.FluidInput::amount).sum();
        if (pattern.inputs().stream().mapToLong(MeBuffer.Stack::amount).sum() != needed) return null;
        var slots = pattern.inputs().stream().map(s -> new InputSlot(s::key, s::amount, n -> {})).toList();
        return inheritedConsumption(slots, recipe, 1);
    }

    private static long[] inheritedConsumption(List<InputSlot> slots, ProcessingRecipe recipe, int copies) {
        long[] reserved = new long[slots.size()], spent = new long[slots.size()];
        for (var input : recipe.itemsIn()) {
            int left = input.consumed() ? Math.multiplyExact(input.count(), copies) : input.count();
            for (int i = 0; i < slots.size() && left > 0; i++) {
                var slot = slots.get(i);
                var key = slot.key.get();
                if (key == null || key.isFluid() || !input.matches(key.item())) continue;
                int n = (int)Math.min(left, slot.amount.getAsLong() - reserved[i]);
                reserved[i] += n;
                if (input.consumed()) spent[i] += n;
                left -= n;
            }
            if (left > 0) return null;
        }
        if (!recipe.fluidIngredients().isEmpty()) {
            var fluids = new ArrayList<FluidStack>();
            var indices = new ArrayList<Integer>();
            for (int i = 0; i < slots.size(); i++) {
                var slot = slots.get(i);
                var key = slot.key.get();
                if (key == null || !key.isFluid()) continue;
                fluids.add(key.fluid().copyWithAmount((int)Math.min(Integer.MAX_VALUE, slot.amount.getAsLong())));
                indices.add(i);
            }
            var drained = FluidInputPlan.tagged(recipe.fluidIngredients(), fluids, copies);
            if (drained == null) return null;
            for (int i = 0; i < drained.length; i++) spent[indices.get(i)] = drained[i];
        }
        return spent;
    }

    private static boolean consume(List<InputSlot> slots,MultiblockRecipe recipe,boolean execute,int copies){
        var source = InheritedMachineRecipes.source(recipe);
        if (source != null) {
            var spent = inheritedConsumption(slots, source, copies);
            if (spent == null) return false;
            if (execute) for (int i=0; i<spent.length; i++) if (spent[i]>0) slots.get(i).remove.accept(spent[i]);
            return true;
        }
        long[] used=new long[slots.size()];for(var in:recipe.itemInputs())if(!retainedRecipeInput(recipe, in) && !allocate(slots,used,k->!k.isFluid()&&BuiltInRegistries.ITEM.getKey(k.item().getItem()).equals(in.itemId()),in.count()))return false;for(var in:recipe.fluidInputs())if(!allocate(slots,used,k->k.isFluid()&&BuiltInRegistries.FLUID.getKey(k.fluid().getFluid()).equals(in.fluidId()),in.amountMb()))return false;if(execute)for(int i=0;i<used.length;i++)if(used[i]>0)slots.get(i).remove.accept(used[i]);return true;}
    private static boolean allocate(List<InputSlot> slots,long[] used,Predicate<MeKey> matches,long amount){long left=amount;for(int i=0;i<slots.size()&&left>0;i++){var s=slots.get(i);var k=s.key.get();if(k==null||!matches.test(k))continue;long n=Math.min(left,Math.max(0,s.amount.getAsLong()-used[i]));used[i]+=n;left-=n;}return left==0;}
    public static boolean inputs(ApiMachineControllerBlockEntity c, MultiblockRecipe recipe, List<ItemBusBlockEntity> buses,
                                 List<FluidHatchBlockEntity> hatches, boolean execute) {
        var selected = selection(c, recipe);
        if (missingOrigin(c)) return false;
        if (selected == null) {
            return catalystAvailable(c, recipe, null) && consume(regularInputs(c, buses, hatches), recipe, execute, c.batchParallel());
        }
        var device = selected.device();
        int slot = selected.slot();
        var data = device.data();
        if (data.hasCancelPending(slot) && !ownsDeviceJob(c, device)) return false;
        var spec = device.spec(slot);
        if (spec == null || !catalystAvailable(c, recipe, spec)) return false;
        var inherited = InheritedMachineRecipes.source(recipe);
        var spent = inherited == null ? null : patternConsumption(spec, inherited);
        int copies = c.batchParallel();
        var requested = copies == 1 ? spec.inputs() : spec.inputs().stream()
                .map(i -> new MeBuffer.Stack(i.key(), Math.multiplyExact(i.amount(), copies))).toList();
        if (inherited != null && spent == null || !data.inputs[slot].consume(requested, execute)) return false;
        if (execute) {
            // Move the supplied catalyst into the persistent AE return queue, keeping its components.
            var required = catalysts(recipe);
            if (!required.isEmpty()) for (var input : requested)
                if (isCatalyst(input.key(), required)) data.extraOutputs.add(input);
            if (spent != null) {
                for (int i = 0; i < spent.length; i++) {
                    var input = spec.inputs().get(i);
                    if (spent[i] < input.amount()) data.extraOutputs.add(new MeBuffer.Stack(input.key(), Math.multiplyExact(input.amount() - spent[i], copies)));
                }
            }
            for (var input : requested) data.consumeOwned(slot, input.key(), input.amount(), null);
            if (c.getLevel() instanceof ServerLevel level) data.indexOwned(level, device.id());
            begin(c, selected);
            if (MeLegacyWork.applies(c)) MeLegacyWork.record(c, spec);
        }
        return true;
    }
    public static List<OutputPlan.Port> itemOutputs(ApiMachineControllerBlockEntity c,MultiblockRecipe r,List<OutputPlan.Port> regular){var s=selection(c,r);if(s!=null&&s.device.absorb())return itemPorts(s.device);var out=new ArrayList<>(regular);for(var d:devices(c))if(d.kind()==MeHatches.Kind.ITEM_OUTPUT)out.addAll(itemPorts(d));return out;}
    private static List<OutputPlan.Port> itemPorts(MeDeviceEntity d){var out=new ArrayList<OutputPlan.Port>();for(int i=0;i<MeBuffer.TYPES;i++){int index=i;out.add(new OutputPlan.Port(()->{var key=d.data().main.key(index);return key==null?ItemStack.EMPTY:key.item().copyWithCount((int)Math.min(d.data().main.amount(index),Integer.MAX_VALUE));},stack->{d.data().main.set(index,MeKey.of(stack),stack.getCount());d.changed();},stack->!d.data().main.unresolved(index)&&(d.kind()==MeHatches.Kind.PATTERN||d.accepts(MeKey.of(stack))),4096,true));}return out;}
    public static List<FluidOutputPlan.Port> fluidOutputs(ApiMachineControllerBlockEntity c,MultiblockRecipe r,List<FluidOutputPlan.Port> regular){var s=selection(c,r);if(s!=null&&s.device.absorb())return fluidPorts(s.device);var out=new ArrayList<>(regular);for(var d:devices(c))if(d.kind()==MeHatches.Kind.FLUID_OUTPUT)out.addAll(fluidPorts(d));return out;}
    private static List<FluidOutputPlan.Port> fluidPorts(MeDeviceEntity d){var out=new ArrayList<FluidOutputPlan.Port>();for(int i=MeBuffer.TYPES;i<MeBuffer.SIZE;i++){int index=i;out.add(new FluidOutputPlan.Port(()->{var k=d.data().main.key(index);return k==null?FluidStack.EMPTY:k.fluid().copyWithAmount((int)Math.min(d.data().main.amount(index),Integer.MAX_VALUE));},stack->{d.data().main.set(index,MeKey.of(stack),stack.getAmount());d.changed();},stack->!d.data().main.unresolved(index)&&(d.kind()==MeHatches.Kind.PATTERN||d.accepts(MeKey.of(stack))),d.kind().fluidCapacity()));}return out;}
    public static net.neoforged.neoforge.fluids.capability.IFluidHandler fluidAt(net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos){if(!level.hasChunkAt(pos))return null;var be=level.getBlockEntity(pos);return be instanceof FluidHatchBlockEntity h?h.getFluidHandler():be instanceof MeDeviceEntity d&&d.kind()==MeHatches.Kind.FLUID_OUTPUT?d.fluids():null;}
    public static void finished(ApiMachineControllerBlockEntity c){MeJobState.finish(c);c.getPersistentData().remove(ORIGIN);PREPARED.remove(c);c.setChanged();}
    private MeMultiblocks(){}
}
