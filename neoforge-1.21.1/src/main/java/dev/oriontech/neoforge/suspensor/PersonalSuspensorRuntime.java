package dev.oriontech.neoforge.suspensor;

import dev.oriontech.neoforge.deprogrammer.CuriosDeprogrammerCompat;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 비행 상태를 강제하지 않고 바닐라 점프 두 번 비행 권한만 부여한다. */
@EventBusSubscriber(modid="orionstech")
public final class PersonalSuspensorRuntime {
    private static final String GRANTED="orionstech:suspensor_flight";
    private PersonalSuspensorRuntime(){}
    public static boolean hasDevice(Player player){
        var inventory=player.getInventory();
        return contains(inventory.items)||contains(inventory.armor)||contains(inventory.offhand)
                ||(player.containerMenu!=null&&player.containerMenu.getCarried().is(ModItems.PERSONAL_SUSPENSOR.get()))
                ||CuriosDeprogrammerCompat.isEquipped(player,ModItems.PERSONAL_SUSPENSOR.get());
    }
    private static boolean contains(Iterable<ItemStack> stacks){
        for(var stack:stacks)if(stack.is(ModItems.PERSONAL_SUSPENSOR.get()))return true;
        return false;
    }
    /** 반환값은 비행 권한이 실제 변경되어 클라이언트 동기화가 필요한지 나타낸다. */
    public static boolean update(Abilities abilities,net.minecraft.nbt.CompoundTag data,boolean device,boolean gameModeFlight){
        if(gameModeFlight){data.remove(GRANTED);return false;}
        if(device){
            if(abilities.mayfly)return false;
            data.putBoolean(GRANTED,true);abilities.mayfly=true;return true;
        }
        if(!data.getBoolean(GRANTED))return false;
        data.remove(GRANTED);boolean changed=abilities.mayfly||abilities.flying;
        abilities.mayfly=false;abilities.flying=false;return changed;
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        boolean device=hasDevice(player);var settings=SuspensorSettings.read(player);
        boolean changed=update(player.getAbilities(),player.getPersistentData(),device&&settings.flight(),player.isCreative()||player.isSpectator());
        changed|=speed(player.getAbilities(),player.getPersistentData(),device&&settings.flight(),settings.speed());
        if(changed)player.onUpdateAbilities();
    }
    public static boolean speed(Abilities abilities,net.minecraft.nbt.CompoundTag data,boolean enabled,int percent){
        String base="orionstech:suspensor_base_speed";
        if(!enabled){if(!data.contains(base))return false;float original=data.getFloat(base);data.remove(base);if(abilities.getFlyingSpeed()==original)return false;abilities.setFlyingSpeed(original);return true;}
        if(!data.contains(base))data.putFloat(base,abilities.getFlyingSpeed());
        float desired=data.getFloat(base)*(new SuspensorSettings(true,false,false,percent).speed()/100F);
        if(abilities.getFlyingSpeed()==desired)return false;abilities.setFlyingSpeed(desired);return true;
    }
    @SubscribeEvent public static void before(PlayerTickEvent.Pre event){var player=event.getEntity();SuspensorMovement.prepare(player,player.isAlive()&&hasDevice(player));}
    @SubscribeEvent public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event){if(event.getEntity() instanceof ServerPlayer player)SuspensorPayload.sync(player,false);}
    @SubscribeEvent public static void respawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event){if(event.getEntity() instanceof ServerPlayer player){SuspensorMovement.reset(player);SuspensorPayload.sync(player,false);}}
    @SubscribeEvent public static void dimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event){if(event.getEntity() instanceof ServerPlayer player){SuspensorMovement.reset(player);SuspensorPayload.sync(player,false);}}
    @SubscribeEvent public static void clone(net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone event){var old=event.getOriginal().getPersistentData();if(old.contains(SuspensorSettings.KEY))event.getEntity().getPersistentData().put(SuspensorSettings.KEY,old.getCompound(SuspensorSettings.KEY).copy());}
}
