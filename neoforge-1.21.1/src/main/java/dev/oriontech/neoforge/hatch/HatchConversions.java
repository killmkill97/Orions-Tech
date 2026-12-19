package dev.oriontech.neoforge.hatch;

import dev.kmutliblock.registry.ApiContent;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.InteractionResult;
import java.util.*;

/** 지원 티어 부품의 입출력 변경. 실제 Kmutliblock 부품과 저장 데이터를 보존한다. */
public final class HatchConversions {
    public record Pair(String input,String output,String inputEntity,String outputEntity){}
    public static final List<Pair> PAIRS = registeredPairs();
    private static final Map<ResourceLocation, Pair> BY_ITEM = indexPairs();

    private static List<Pair> registeredPairs() {
        List<Pair> pairs = new ArrayList<>();
        for (var tier : ApiContent.ITEM_INPUT_BUSES.keySet()) {
            pairs.add(new Pair(ApiContent.ITEM_INPUT_BUSES.get(tier).getId().getPath(),
                    ApiContent.ITEM_OUTPUT_BUSES.get(tier).getId().getPath(), "item_bus", "item_bus"));
            pairs.add(new Pair(ApiContent.FLUID_INPUT_HATCHES.get(tier).getId().getPath(),
                    ApiContent.FLUID_OUTPUT_HATCHES.get(tier).getId().getPath(), "fluid_hatch", "fluid_hatch"));
        }
        for (var tier : dev.oriontech.neoforge.superstorage.SuperStorageTier.values()) {
            pairs.add(new Pair("super_item_input_hatch_" + tier.id(), "super_item_output_hatch_" + tier.id(), "item_bus", "item_bus"));
            pairs.add(new Pair("super_fluid_input_hatch_" + tier.id(), "super_fluid_output_hatch_" + tier.id(), "fluid_hatch", "fluid_hatch"));
        }
        for (var input : ApiContent.ALL_ENERGY_INPUT_HATCHES) {
            String path = input.getId().getPath();
            if (path.startsWith("laser_collector_input_hatch_")) continue;
            pairs.add(new Pair(path, path.replace("_input_", "_output_"), "energy_input_hatch", "energy_output_hatch"));
        }
        pairs.add(new Pair("bronze_fluid_input_hatch", "bronze_fluid_output_hatch", "fluid_hatch", "fluid_hatch"));
        pairs.add(new Pair("me_item_input_hatch", "me_item_output_hatch", "me_device", "me_device"));
        pairs.add(new Pair("me_fluid_input_hatch", "me_fluid_output_hatch", "me_device", "me_device"));
        return List.copyOf(pairs);
    }

    private static Map<ResourceLocation, Pair> indexPairs() {
        Map<ResourceLocation, Pair> index = new HashMap<>();
        for (Pair pair : PAIRS) {
            index.put(id(pair.input), pair);
            index.put(id(pair.output), pair);
        }
        return Map.copyOf(index);
    }
    private static final TagKey<Item> WRENCH=TagKey.create(Registries.ITEM,ResourceLocation.parse("orionstech:tools/wrench"));
    public static ResourceLocation id(String path){return path.contains(":")?ResourceLocation.parse(path):ResourceLocation.fromNamespaceAndPath("orionstech",path);}
    public static Optional<Pair> pair(ItemStack stack){return Optional.ofNullable(BY_ITEM.get(BuiltInRegistries.ITEM.getKey(stack.getItem())));}
    public static Item item(String path){var key=id(path);if(!BuiltInRegistries.ITEM.containsKey(key))throw new IllegalStateException("Missing hatch item: "+key);return BuiltInRegistries.ITEM.get(key);}
    public static ItemStack convert(ItemStack source){
        var pair=pair(source).orElseThrow();boolean toOutput=source.is(item(pair.input));
        var result=source.transmuteCopy(item(toOutput?pair.output:pair.input),1);
        var payload=source.get(DataComponents.BLOCK_ENTITY_DATA);
        if(payload!=null){
            var tag=payload.copyTag();tag.putString("id",id(toOutput?pair.outputEntity:pair.inputEntity).toString());
            // 서로 다른 전력 BE가 읽지 않는 전압/출력 설정도 왕복 배치 후 유지한다.
            var persistent=tag.getCompound("NeoForgeData");var memory=persistent.getCompound("orionstech:hatch_conversion");
            for(String key:List.of("StoredVoltage","OutputRate","Controller","FilterFluid")){
                if(tag.contains(key))memory.put(key,tag.get(key).copy());
                // The output hatch omits these fields when its filter or controller has been cleared.
                else if(!toOutput && (key.equals("FilterFluid") || key.equals("Controller")))memory.remove(key);
                else if(memory.contains(key))tag.put(key,memory.get(key).copy());
            }
            persistent.put("orionstech:hatch_conversion",memory);tag.put("NeoForgeData",persistent);
            result.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(tag));
        }
        return result;
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event){
        var player=event.getEntity();var level=event.getLevel();var pos=event.getPos();
        if(event.isCanceled()||!player.isShiftKeyDown()||!player.getItemInHand(event.getHand()).is(WRENCH)||player.isSpectator()||!player.mayBuild()||!level.mayInteract(player,pos))return;
        var state=level.getBlockState(pos);var source=new ItemStack(state.getBlock());
        if(pair(source).isEmpty())return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
        if(level.isClientSide)return;
        if(swap(level,pos)){
            if(level instanceof net.minecraft.server.level.ServerLevel server)for(var viewer:server.players())if(!viewer.containerMenu.stillValid(viewer))viewer.closeContainer();
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.orionstech.hatch_converted",level.getBlockState(pos).getBlock().getName()),true);
        }else player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.orionstech.hatch_conversion_failed"),true);
    }
    public static boolean swap(net.minecraft.world.level.Level level,BlockPos pos){
        var state=level.getBlockState(pos);var source=new ItemStack(state.getBlock());
        if(pair(source).isEmpty())return false;
        var old=level.getBlockEntity(pos);if(old==null)return false;
        var saved=old.saveWithFullMetadata(level.registryAccess());
        source.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(saved));
        var converted=convert(source);var target=((BlockItem)converted.getItem()).getBlock();
        var nextState=target.withPropertiesOf(state);
        // 이웃에게 알리기 전에 교체/데이터 복원을 끝내 반쯤 전환된 저장소를 노출하지 않는다.
        level.removeBlockEntity(pos);
        boolean installed=level.setBlock(pos,nextState,Block.UPDATE_CLIENTS);
        var replacement=installed?level.getBlockEntity(pos):null;
        if(replacement!=null){
            replacement.loadWithComponents(converted.get(DataComponents.BLOCK_ENTITY_DATA).copyTag(),level.registryAccess());
            var after=replacement.saveWithoutMetadata(level.registryAccess());
            boolean intact=true;
            for(String key:List.of("Items","Fluid","Amount","StoredEnergy","MeId"))if(saved.contains(key)&&!Objects.equals(saved.get(key),after.get(key)))intact=false;
            if(!intact)replacement=null;
        }
        if(replacement!=null){
            replacement.setChanged();
            level.invalidateCapabilities(pos);
            level.sendBlockUpdated(pos,state,nextState,Block.UPDATE_CLIENTS);
            level.updateNeighborsAt(pos,target);
            return true;
        }else{
            level.setBlock(pos,state,Block.UPDATE_CLIENTS);
            var restored=level.getBlockEntity(pos);
            if(restored==null){old.clearRemoved();level.setBlockEntity(old);restored=old;}
            restored.loadWithComponents(saved,level.registryAccess());restored.setChanged();level.invalidateCapabilities(pos);
            level.sendBlockUpdated(pos,nextState,state,Block.UPDATE_ALL);
            return false;
        }
    }
    private HatchConversions(){}
}
