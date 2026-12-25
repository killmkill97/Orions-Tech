package dev.oriontech.neoforge.filter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.HashSet;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class FilterPackets {
    public record Clear(int menu) implements CustomPacketPayload {
        public static final Type<Clear> TYPE = new Type<>(ResourceLocation.parse("orionstech:slot_filter_clear"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Clear> CODEC = StreamCodec.of(
                (b,p) -> b.writeVarInt(p.menu), b -> new Clear(b.readVarInt()));
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Fill(int menu, String recipe, boolean maximum) implements CustomPacketPayload {
        public static final Type<Fill> TYPE = new Type<>(ResourceLocation.parse("orionstech:machine_recipe_fill"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Fill> CODEC = StreamCodec.of(
                (b,p) -> { b.writeVarInt(p.menu); b.writeUtf(p.recipe, 512); b.writeBoolean(p.maximum); },
                b -> new Fill(b.readVarInt(), b.readUtf(512), b.readBoolean()));
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Edit(int menu,int slot,CompoundTag data) implements CustomPacketPayload {
        public static final Type<Edit> TYPE=new Type<>(ResourceLocation.parse("orionstech:slot_filter_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeVarInt(p.slot);b.writeNbt(p.data);},b->new Edit(b.readVarInt(),b.readVarInt(),b.readNbt()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Sync(int menu,CompoundTag data) implements CustomPacketPayload {
        public static final Type<Sync> TYPE=new Type<>(ResourceLocation.parse("orionstech:slot_filter_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeNbt(p.data);},b->new Sync(b.readVarInt(),b.readNbt()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(Clear.TYPE, Clear.CODEC, (p,c) -> c.enqueueWork(() -> {
            if (!(c.player() instanceof ServerPlayer player) || player.isSpectator()) return;
            var menu = player.containerMenu;
            if (menu == player.inventoryMenu || menu.containerId != p.menu || !menu.stillValid(player)) return;
            clearFilters(player, menu);
        }));
        registrar.playToServer(Fill.TYPE, Fill.CODEC, (p,c) -> c.enqueueWork(() -> {
            if (!(c.player() instanceof ServerPlayer player) || player.isSpectator()) return;
            var menu = player.containerMenu;
            if (menu.containerId != p.menu || !menu.stillValid(player)) return;
            dev.oriontech.neoforge.machine.MachineRecipeFill.apply(player, menu, p.recipe, p.maximum);
        }));
        registrar.playToServer(Edit.TYPE,Edit.CODEC,(p,c)->c.enqueueWork(()->{
            if (!(c.player() instanceof ServerPlayer player) || player.isSpectator()) return;
            var menu = player.containerMenu;
            if (menu.containerId != p.menu || !menu.stillValid(player) || p.data == null) return;
            if(p.slot<0){
                var target=FluidFilterTargets.find(menu,p.slot);if(target==null)return;
                var rule=FluidSlotRule.load(p.data,player.registryAccess());
                if(rule.keys().length()>2048||rule.mode()==2&&(rule.exemplar().isEmpty()||!rule.fluid()&&!rule.components()))return;
                var contents=target.tank().fluid().get();if(!contents.isEmpty()&&!rule.allows(contents))return;
                FluidFilters.set(target.owner(),target.slot(),rule);
            }else if(p.slot<menu.slots.size()){
                var slot=menu.slots.get(p.slot);var owner=SlotFilters.owner(slot.container);int actual=SlotFilters.actual(menu,slot);
                if(owner==null||actual<0||actual>=slot.container.getContainerSize())return;
                SlotRule rule=SlotRule.load(p.data,player.registryAccess());
                if(rule.keys().length()>2048||rule.mode()==2&&rule.exemplar().isEmpty()||rule.mode()==2&&!rule.item()&&!rule.components())return;
                if(!slot.getItem().isEmpty()&&!rule.allows(slot.getItem()))return;
                SlotFilters.set(owner,actual,rule);
            }
            sync(player, menu);
        }));
        registrar.playToClient(Sync.TYPE,Sync.CODEC,(p,c)->c.enqueueWork(()->dev.oriontech.neoforge.client.SlotFilterClient.receive(p)));
    }
    private static void clearFilters(ServerPlayer player, AbstractContainerMenu menu) {
        // Resolve only the open menu's storage. Removing the sparse tables includes hidden bus pages.
        var owners = new HashSet<BlockEntity>();
        for (var slot : menu.slots) {
            var owner = SlotFilters.owner(slot.container);
            if (owner != null && SlotFilters.actual(menu, slot) >= 0) owners.add(owner);
        }
        for (var tank : FluidFilterTargets.targets(menu)) owners.add(tank.owner());
        if (owners.isEmpty()) return;
        for (var owner : owners) {
            if (owner.isRemoved() || owner.getLevel() != player.level()) return;
        }
        for (var owner : owners) {
            SlotFilters.clear(owner);
            FluidFilters.clear(owner);
            owner.setChanged();
        }
        if (menu instanceof dev.kmutliblock.menu.FluidHatchMenu hatch && hatch.isOutputHatch())
            hatch.clickMenuButton(player, dev.kmutliblock.menu.FluidHatchMenu.BUTTON_CLEAR_FILTER);
        menu.broadcastChanges();
        sync(player, menu);
    }

    public static CompoundTag snapshot(AbstractContainerMenu menu){
        var tag=new CompoundTag();for(var slot:menu.slots){var owner=SlotFilters.owner(slot.container);if(owner==null)continue;int actual=SlotFilters.actual(menu,slot);if(actual<0)continue;tag.put(Integer.toString(slot.index),SlotFilters.get(owner,actual).save(owner.getLevel().registryAccess()));}for(var t:FluidFilterTargets.targets(menu)){var rule=FluidFilters.get(t.owner(),t.slot()).save(t.owner().getLevel().registryAccess());var current=t.tank().fluid().get();if(!current.isEmpty())rule.put("current",current.copyWithAmount(1).save(t.owner().getLevel().registryAccess()));rule.putInt("x",t.x());rule.putInt("y",t.y());tag.put(Integer.toString(~t.slot()),rule);}return tag;
    }
    public static void sync(ServerPlayer player,AbstractContainerMenu menu){PacketDistributor.sendToPlayer(player,new Sync(menu.containerId,snapshot(menu)));}
    private FilterPackets(){}
}
