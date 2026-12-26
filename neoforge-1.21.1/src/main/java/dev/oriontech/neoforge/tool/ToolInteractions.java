package dev.oriontech.neoforge.tool;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.boiler.BoilerBlock;
import dev.oriontech.neoforge.generator.GeneratorBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import java.util.*;

public final class ToolInteractions {
    public static final TagKey<net.minecraft.world.level.block.Block> WRENCH_BLOCKS=TagKey.create(Registries.BLOCK,ResourceLocation.parse("orionstech:mineable/wrench"));
    public static boolean wrenchTarget(BlockState state){
        var block=state.getBlock();
        if(block instanceof dev.gridengineering.block.WireBlock)return false;
        return state.is(WRENCH_BLOCKS)||block instanceof dev.oriontech.neoforge.heat.CoolingFan || block instanceof SingleMachineBlock||block instanceof dev.oriontech.neoforge.pump.Pump.PumpBlock||block instanceof BoilerBlock||block instanceof GeneratorBlock
            ||block instanceof dev.oriontech.neoforge.pipe.PipeBlock||block instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock||block instanceof dev.spacedcore.block.FluidPipeBlock
            ||block instanceof dev.oriontech.neoforge.tank.FluidTankBlock||block instanceof dev.oriontech.neoforge.superstorage.SuperTankBlock||block instanceof dev.oriontech.neoforge.superstorage.SuperChestBlock||block instanceof dev.spacedcore.block.FluidTankBlock||block instanceof dev.oriontech.neoforge.me.MeHatches.MeBlock||block instanceof dev.oriontech.neoforge.voidstorage.VoidStorage.StorageBlock||block instanceof dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorage.StorageBlock
            ||block instanceof dev.spacedcore.block.CreativeFluidTankBlock
            ||block instanceof dev.kmutliblock.block.ItemBusBlock||block instanceof dev.kmutliblock.block.FluidHatchBlock
            ||block instanceof dev.kmutliblock.block.EnergyInputHatchBlock||block instanceof dev.kmutliblock.block.EnergyOutputHatchBlock
            ||block instanceof dev.oriontech.neoforge.databank.DataAccessHatch || block instanceof dev.spacedcore.snet.SNetHatch
            ||block instanceof dev.oriontech.neoforge.heat.HeatHatch || block instanceof dev.oriontech.neoforge.pressure.PressureHatch||block instanceof dev.oriontech.neoforge.pipe.NetworkPipe
            ||block instanceof dev.kmutliblock.block.ParallelHatchBlock
            ||block instanceof dev.oriontech.neoforge.me.ActiveCraftingModule
            ||block instanceof dev.spacedcore.block.ItemBusBlock||block instanceof dev.spacedcore.block.FluidHatchBlock
            ||block instanceof dev.spacedcore.block.EnergyInputHatchBlock||block instanceof dev.spacedcore.block.RoomBridgeBlock;
    }
    public static void hammer(PlayerInteractEvent.RightClickBlock event){
        var stack=event.getItemStack();var player=event.getEntity();
        if(!(stack.getItem() instanceof MachineToolItem tool)||tool.kind()!=MachineToolItem.Kind.HAMMER
            ||player.isSpectator()||!player.mayBuild()||event.getUseItem()==net.neoforged.neoforge.common.util.TriState.FALSE
            ||!player.mayUseItemAt(event.getPos(),event.getFace(),stack))return;
        var be=event.getLevel().getBlockEntity(event.getPos());if(!MachineWorkControl.supports(be))return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
        if(!event.getLevel().isClientSide){
            boolean pause=!MachineWorkControl.manual(be);MachineWorkControl.setPaused(be,pause);
            if(!player.getAbilities().instabuild)stack.hurtAndBreak(1,player,event.getHand()==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.displayClientMessage(Component.translatable(pause?"message.orionstech.tool.paused":"message.orionstech.tool.resumed"),true);
        }
    }
    /** 실제 철거가 성공한 후의 드롭 이벤트만 변경한다. 파괴 취소 시 아이템을 미리 빼지 않는다. */
    public static void drops(BlockDropsEvent event){
        if(!(event.getTool().getItem() instanceof MachineToolItem tool)||tool.kind()!=MachineToolItem.Kind.WRENCH||!wrenchTarget(event.getState()))return;
        var be=event.getBlockEntity();
        // The block carries its reserve and onRemove drops the cells separately.
        if (be instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity) return;
        // The native bus drop stores bulk counts separately. Keep it intact instead of spawning
        // oversized item entities or thousands of loose stacks, and never drop the contents twice.
        if (be instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity bus && bus.bulkCapacity() > 0) {
            for (var entry : bus.storedItems()) {
                var stack = entry.getValue();
                if (stack.getCount() > stack.getMaxStackSize()) return;
            }
        }
        // 외부 해치/버스는 원래 내용물을 블록 아이템 NBT에 싣는다. 이번 철거는 빈 기계와 별도 아이템만 반환한다.
        // 일반 유체 탱크는 유체를 tank_fluid 아이템 컴포넌트로 보존하므로 이 초기화 대상에서 제외한다.
        boolean preserveTankContents=event.getState().getBlock() instanceof dev.oriontech.neoforge.me.MeHatches.MeBlock||event.getState().getBlock() instanceof dev.oriontech.neoforge.tank.FluidTankBlock||event.getState().getBlock() instanceof dev.oriontech.neoforge.superstorage.SuperTankBlock||event.getState().getBlock() instanceof dev.oriontech.neoforge.superstorage.SuperChestBlock||event.getState().getBlock() instanceof dev.oriontech.neoforge.voidstorage.VoidStorage.StorageBlock||event.getState().getBlock() instanceof dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorage.StorageBlock;
        for(var entity:event.getDrops())if(!preserveTankContents&&entity.getItem().is(event.getState().getBlock().asItem()))
            entity.setItem(new ItemStack(entity.getItem().getItem(),entity.getItem().getCount()));
        for(var stack:remainingItems(be))event.getDrops().add(new ItemEntity(event.getLevel(),event.getPos().getX()+.5,
            event.getPos().getY()+.5,event.getPos().getZ()+.5,stack));
    }
    public static List<ItemStack> remainingItems(BlockEntity be){
        var result=new ArrayList<ItemStack>();
        if(be instanceof Container container)for(int slot=0;slot<container.getContainerSize();slot++){
            var stack=container.removeItemNoUpdate(slot);if(!stack.isEmpty())result.add(stack.copy());
        }
        if(be instanceof ApiMachineControllerBlockEntity c&&MachineWorkControl.supports(c)){
            String prefix=c.targetDefinitionId().getPath().equals("coke_oven")?"coke_inventory_":"inventory_";
            int slots=prefix.equals("coke_inventory_")?2:c.targetDefinitionId().getPath().equals("steam_furnace")?9:0;
            for(int slot=0;slot<slots;slot++){
                var value=c.getVariable(prefix+slot);
                if(value instanceof String encoded&&!encoded.isBlank())try{
                    var stack=ItemStack.parseOptional(c.getLevel().registryAccess(),net.minecraft.nbt.TagParser.parseTag(encoded));
                    if(!stack.isEmpty())result.add(stack);
                }catch(com.mojang.brigadier.exceptions.CommandSyntaxException ignored){}
                c.setVariable(prefix+slot,"");
            }
        }
        return result;
    }
    private ToolInteractions(){}
}

