package dev.oriontech.neoforge.filter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class FilterPackets {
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
        registrar.playToServer(Edit.TYPE,Edit.CODEC,(p,c)->c.enqueueWork(()->{
            var player=c.player();var menu=player.containerMenu;if(menu.containerId!=p.menu||!menu.stillValid(player)||p.data==null)return;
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
            sync((ServerPlayer)player,menu);
        }));
        registrar.playToClient(Sync.TYPE,Sync.CODEC,(p,c)->c.enqueueWork(()->dev.oriontech.neoforge.client.SlotFilterClient.receive(p)));
    }
    public static CompoundTag snapshot(AbstractContainerMenu menu){
        var tag=new CompoundTag();for(var slot:menu.slots){var owner=SlotFilters.owner(slot.container);if(owner==null)continue;int actual=SlotFilters.actual(menu,slot);if(actual<0)continue;tag.put(Integer.toString(slot.index),SlotFilters.get(owner,actual).save(owner.getLevel().registryAccess()));}for(var t:FluidFilterTargets.targets(menu)){var rule=FluidFilters.get(t.owner(),t.slot()).save(t.owner().getLevel().registryAccess());var current=t.tank().fluid().get();if(!current.isEmpty())rule.put("current",current.copyWithAmount(1).save(t.owner().getLevel().registryAccess()));rule.putInt("x",t.x());rule.putInt("y",t.y());tag.put(Integer.toString(~t.slot()),rule);}return tag;
    }
    public static void sync(ServerPlayer player,AbstractContainerMenu menu){PacketDistributor.sendToPlayer(player,new Sync(menu.containerId,snapshot(menu)));}
    private FilterPackets(){}
}
