package dev.oriontech.neoforge.me.module;

import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.tool.MachineToolItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class ModuleAttachment {
    private static final String RECOVERY="OTModuleRecovery";
    private ModuleAttachment(){}
    public static boolean interact(PlayerInteractEvent.RightClickBlock event,net.minecraft.world.level.block.entity.BlockEntity host){
        if(!(host instanceof dev.oriontech.neoforge.redstone.ControlHost ports))return false;
        var side=event.getFace();
        var held=event.getItemStack();
        var player=event.getEntity();
        if(side==null || player.isSpectator() || !player.mayBuild() || !player.mayUseItemAt(event.getPos(),side,held)
                || event.getUseItem()==TriState.FALSE)return false;
        var module=host instanceof SingleMachineBlockEntity m?m.module():null;
        boolean wrench=player.isShiftKeyDown() && held.getItem() instanceof MachineToolItem wrenchItem
                && wrenchItem.kind()==MachineToolItem.Kind.WRENCH;
        var control=ports.control(side);
        boolean attachControl=held.is(ModItems.REDSTONE_CONTROLLER_MODULE);
        if(attachControl || control!=null && (wrench || held.isEmpty() || held.is(ModItems.ME_INTEGRATION_MODULE))){
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            if(!(event.getLevel() instanceof ServerLevel))return true;
            if(attachControl){
                if(side!=host.getBlockState().getValue(SingleMachineBlock.FACING) && control==null && (module==null || !module.attached(side))){
                    ports.setControl(side,new dev.oriontech.neoforge.redstone.Control());
                    if(!player.isCreative())held.shrink(1);
                }
            }else if(wrench){
                ports.setControl(side,null);
                var item=new ItemStack(ModItems.REDSTONE_CONTROLLER_MODULE.get());
                if(!player.getInventory().add(item))player.drop(item,false);
            }else if(held.isEmpty()){
                dev.oriontech.neoforge.redstone.ControlMenu.open(player,host,side,control);
            }
            return true;
        }
        if (!(host instanceof SingleMachineBlockEntity machine) || machine.kind() == dev.oriontech.neoforge.machine.MachineKind.ROCK_GENERATOR) return false;
        boolean install=held.is(ModItems.ME_INTEGRATION_MODULE);
        boolean remove=wrench && module!=null && module.attached(side);
        if(!install && !remove)return false;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if(!(event.getLevel() instanceof ServerLevel level))return true;
        if(install){
            if(side==machine.getBlockState().getValue(SingleMachineBlock.FACING) || module!=null && module.attached(side))return true;
            var custom=held.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            if(custom.hasUUID(RECOVERY)){
                var ledger=ModuleLedger.get(level);
                var id=custom.getUUID(RECOVERY);
                var saved=ledger.recovery(id);
                if(module!=null || saved==null || !saved.getString("kind").equals(machine.kind().id())){
                    player.displayClientMessage(Component.translatable("gui.orionstech.module.recovery_blocked"),true);
                    return true;
                }
                module=new MachineModule(machine);
                module.load(saved.getCompound("module"),level.registryAccess());
                module.localFaces(0);
                machine.installModule(module);
                ledger.redeemed(id);
                held.shrink(1);
            }else{
                if(module==null){module=new MachineModule(machine);machine.installModule(module);}
                if(!player.isCreative())held.shrink(1);
            }
            module.toggle(side);
            module.openNetwork();
            level.invalidateCapabilities(machine.getBlockPos());
        }else{
            if(module.count()==1 && !module.removable()){
                machine.cancelModuleBatch();
                var recovery=recover(level,machine,module);
                if(!player.getInventory().add(recovery))player.drop(recovery,false);
                module.closeNetwork();
                machine.installModule(null);
                level.invalidateCapabilities(machine.getBlockPos());
                machine.setChanged();
                var packet=net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(machine);
                for(var viewer:level.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(machine.getBlockPos()),false))
                    viewer.connection.send(packet);
                return true;
            }
            module.toggle(side);
            if(module.count()==0){
                module.closeNetwork();
                machine.installModule(null);
                var cleared=net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(machine);
                for(var watching:level.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(machine.getBlockPos()),false)) watching.connection.send(cleared);
                level.invalidateCapabilities(machine.getBlockPos());
            }
            var item=new ItemStack(ModItems.ME_INTEGRATION_MODULE.get());
            if(!player.getInventory().add(item))player.drop(item,false);
        }
        return true;
    }
    public static void drop(ServerLevel level,SingleMachineBlockEntity machine){
        if(machine.controls!=null){
            Block.popResource(level,machine.getBlockPos(),new ItemStack(ModItems.REDSTONE_CONTROLLER_MODULE.get(),Integer.bitCount(machine.controls.mask())));
            machine.controls=null;
        }
        var module=machine.module();
        if(module==null)return;
        int count=module.count();
        if(!module.removable()){
            Block.popResource(level,machine.getBlockPos(),recover(level,machine,module));
            count--;
        }
        if(count>0)Block.popResource(level,machine.getBlockPos(),new ItemStack(ModItems.ME_INTEGRATION_MODULE.get(),count));
        module.closeNetwork();
        machine.installModule(null);
    }
    private static ItemStack recover(ServerLevel level,SingleMachineBlockEntity machine,MachineModule module){
            var saved=new CompoundTag();
            saved.putString("kind",machine.kind().id());
            module.dismantle();
            saved.put("module",module.save(level.registryAccess()));
            var custom=new CompoundTag();
            custom.putUUID(RECOVERY,ModuleLedger.get(level).store(saved));
            var recovery=new ItemStack(ModItems.ME_INTEGRATION_MODULE.get());
            recovery.set(DataComponents.CUSTOM_DATA,CustomData.of(custom));
            recovery.set(DataComponents.CUSTOM_NAME,Component.translatable("item.orionstech.me_integration_module.recovery"));
            return recovery;
    }
}
