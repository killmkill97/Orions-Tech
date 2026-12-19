package dev.oriontech.neoforge.me.ae2;

import dev.oriontech.neoforge.me.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import java.lang.reflect.Field;

/** AE2's terminal copies a pattern before setItemDirect; reject blocked actions before that copy occurs. */
public final class AePatternTerminalGuard {
    private static Field container;
    public static boolean guard(Object tracker,ServerPlayer player,String action,int slot){
        if(tracker==null)return false;
        try{
            if(container==null){container=tracker.getClass().getDeclaredField("container");container.setAccessible(true);}
            var host=container.get(tracker);
            if(host instanceof AeMachineModule single){
                var inventory=single.getTerminalPatternInventory();
                if(slot<0 || slot>=inventory.size())return true;
                if(action.equals("MOVE_REGION")){
                    for(int i=0;i<inventory.size();i++){
                        var stack=inventory.getStackInSlot(i);
                        if(stack.isEmpty() || !dev.oriontech.neoforge.voidstorage.StorageWireSafety.canCarry(player,stack))continue;
                        if(player.getInventory().add(stack) && stack.isEmpty())inventory.setItemDirect(i,ItemStack.EMPTY);
                    }
                    return true;
                }
                return !dev.oriontech.neoforge.voidstorage.StorageWireSafety.canCarry(player,inventory.getStackInSlot(slot));
            }
            if(!(host instanceof AeMeBridge bridge))return false;var be=bridge.device();var data=be.data();
            if(data==null||slot<0||slot>=18)return true;
            if(action.equals("CREATIVE_DUPLICATE"))return false;
            if(!dev.oriontech.neoforge.voidstorage.StorageWireSafety.canCarry(player,data.patterns[slot])){player.displayClientMessage(Component.translatable("gui.orionstech.me.unsafe"),false);return true;}
            if(action.equals("MOVE_REGION")){
                for(int i=0;i<18;i++){var pattern=data.patterns[i];if(pattern.isEmpty()||!dev.oriontech.neoforge.voidstorage.StorageWireSafety.canCarry(player,pattern))continue;if(!be.returnInputs(i))continue;var copy=pattern.copy();if(player.getInventory().add(copy)&&copy.isEmpty())be.replacePattern(i,ItemStack.EMPTY,true);}
                return true;
            }
            if(!player.containerMenu.getCarried().isEmpty()&&!bridge.pattern(player.containerMenu.getCarried()))return true;
            if(!be.returnInputs(slot)){player.displayClientMessage(Component.translatable("gui.orionstech.me.return_waiting"),true);return true;}
            return false;
        }catch(ReflectiveOperationException exception){throw new IllegalStateException("Unsupported AE2 pattern terminal layout",exception);}
    }
    private AePatternTerminalGuard(){}
}
