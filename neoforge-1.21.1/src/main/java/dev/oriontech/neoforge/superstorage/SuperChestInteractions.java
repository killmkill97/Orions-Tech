package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.voidstorage.StorageWireSafety;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.*;

/** Drawer actions never call block attack/destroy or change the public item capability. */
@EventBusSubscriber(modid="orionstech")
public final class SuperChestInteractions {
    private static final Map<Player,Long> LAST_EXTRACT=new WeakHashMap<>();
    private static final int DOUBLE_CLICK_MS = 500;
    private record FrontClick(SuperChestBlockEntity chest, ItemStack key, long time, boolean openMenu) {}
    private static final Map<ServerPlayer, FrontClick> CLICKS = new WeakHashMap<>();
    private SuperChestInteractions(){}
    public static boolean front(SuperChestBlockEntity chest,net.minecraft.core.Direction face){return face==chest.getBlockState().getValue(SuperChestBlock.FACING);}
    public static boolean canExtract(Player player,SuperChestBlockEntity chest){
        if(player.isSpectator()||chest.storedCount()<=0)return false;
        var key=chest.storedItem();if(key.isEmpty())return false;
        return ItemHandlerHelper.insertItemStacked(new PlayerMainInvWrapper(player.getInventory()),key,true).isEmpty();
    }
    /** The first use can empty the hand. Check for a second click before opening the menu. */
    public static boolean insert(PlayerInteractEvent.RightClickBlock event,SuperChestBlockEntity chest){
        var user = event.getEntity();
        var previous = user instanceof ServerPlayer player ? CLICKS.remove(player) : null;
        if (!front(chest,event.getFace()) || user.isSpectator()
                || event.getUseBlock() == net.neoforged.neoforge.common.util.TriState.FALSE) return false;
        var hand = event.getHand();
        if (hand == InteractionHand.MAIN_HAND && user.getMainHandItem().isEmpty()) hand = InteractionHand.OFF_HAND;
        var held = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) return !held.isEmpty();
        if (!player.serverLevel().mayInteract(player,event.getPos()) || !player.canInteractWithBlock(event.getPos(),1)) return true;
        if (!held.isEmpty() && !chest.matchesFilter(held)) return true;

        long now = Util.getMillis();
        var key = chest.storedItem();
        if (previous != null && previous.chest == chest && now - previous.time <= DOUBLE_CLICK_MS
                && ItemStack.isSameItemSameComponents(previous.key, key)) {
            depositInventory(player, chest, key);
            return true;
        }
        if (held.isEmpty()) {
            if (key.isEmpty() || player.getInventory().findSlotMatchingItem(key) < 0
                    || chest.insertAmount(key, 1, true) == 0) return false;
        } else {
            int accepted = (int)chest.insertAmount(held, held.getCount(), false);
            if (accepted > 0) player.setItemInHand(hand, held.copyWithCount(held.getCount() - accepted));
            key = chest.storedItem();
        }
        CLICKS.put(player, new FrontClick(chest, key, now, held.isEmpty()));
        return true;
    }

    private static void depositInventory(ServerPlayer player, SuperChestBlockEntity chest, ItemStack key) {
        var inventory = player.getInventory();
        long total = 0;
        for (var stack : inventory.items)
            if (ItemStack.isSameItemSameComponents(key, stack)) total += stack.getCount();
        // One storage update for the whole transfer, including the chest's configured overflow policy.
        long remaining = chest.insertAmount(key, total, false);
        if (remaining == 0) return;
        for (int slot = 0; slot < inventory.items.size() && remaining > 0; slot++) {
            var stack = inventory.items.get(slot);
            if (!ItemStack.isSameItemSameComponents(key, stack)) continue;
            int moved = (int)Math.min(remaining, stack.getCount());
            inventory.removeItem(slot, moved);
            remaining -= moved;
        }
        inventory.setChanged();
    }

    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        CLICKS.clear();
        LAST_EXTRACT.clear();
    }

    @SubscribeEvent public static void finishClicks(ServerTickEvent.Post event) {
        if (CLICKS.isEmpty()) return;
        long now = Util.getMillis();
        var it = CLICKS.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var click = entry.getValue();
            if (now - click.time <= DOUBLE_CLICK_MS) continue;
            var player = entry.getKey();
            it.remove();
            if (!click.openMenu || player.isRemoved() || !player.isAlive() || player.isSpectator()
                    || player.containerMenu != player.inventoryMenu) continue;
            var level = player.serverLevel();
            var pos = click.chest.getBlockPos();
            if (level == click.chest.getLevel() && level.hasChunkAt(pos) && level.getBlockEntity(pos) == click.chest
                    && level.mayInteract(player, pos) && player.canInteractWithBlock(pos, 0))
                player.openMenu(click.chest, buffer -> buffer.writeBlockPos(pos));
        }
    }
    public static void extract(ServerPlayer player,BlockPos pos){
        var level=player.serverLevel();
        if(!level.hasChunkAt(pos)||!player.canInteractWithBlock(pos,0)||!level.mayInteract(player,pos)||!level.getWorldBorder().isWithinBounds(pos))return;
        if(!(level.getBlockEntity(pos) instanceof SuperChestBlockEntity chest)||!canExtract(player,chest))return;
        if(!(player.pick(player.blockInteractionRange(),1,false) instanceof BlockHitResult hit)||!hit.getBlockPos().equals(pos)||!front(chest,hit.getDirection()))return;
        long tick=level.getGameTime();if(Objects.equals(LAST_EXTRACT.get(player),tick))return;LAST_EXTRACT.put(player,tick);
        CLICKS.remove(player);
        var key = chest.storedItem();
        int amount = player.isShiftKeyDown() ? key.getMaxStackSize() : 1;
        var offered = key.copyWithCount(Math.min(chest.storedCount(), amount));
        if(!StorageWireSafety.canCarry(player,offered)){player.displayClientMessage(Component.translatable("message.orionstech.storage.too_large"),false);return;}
        var inventory=new PlayerMainInvWrapper(player.getInventory());
        int accepted=offered.getCount()-ItemHandlerHelper.insertItemStacked(inventory,offered,true).getCount();
        if(accepted<=0)return;
        var actual=chest.handler().extractItem(0,accepted,false);
        var remainder=ItemHandlerHelper.insertItemStacked(inventory,actual,false);
        if(!remainder.isEmpty())chest.insertAmount(remainder,remainder.getCount(),false);
        if (remainder.getCount() < accepted) player.swing(InteractionHand.MAIN_HAND, true);
    }
    public record Extract(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Extract> TYPE=new Type<>(ResourceLocation.parse("orionstech:super_chest_extract"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Extract> CODEC=StreamCodec.of((b,p)->b.writeBlockPos(p.pos),b->new Extract(b.readBlockPos()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event){event.registrar("1").playToServer(Extract.TYPE,Extract.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)extract(player,p.pos);}));}
}
