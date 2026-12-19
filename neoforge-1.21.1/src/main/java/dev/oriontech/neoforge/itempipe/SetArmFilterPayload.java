package dev.oriontech.neoforge.itempipe;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import net.neoforged.neoforge.fluids.FluidStack;

/** 0..8 필터, 9..17 재고 규칙, -1 주기 변경. key는 규칙 안의 필터 칸(-1은 설정만, -2는 초기화). */
public record SetArmFilterPayload(int menu,int slot,ItemStack stack,FluidStack fluid,int index,int amount,int period,boolean flag,int key,boolean enabled)
        implements CustomPacketPayload {
    public static final Type<SetArmFilterPayload> TYPE=new Type<>(ResourceLocation.parse("orionstech:arm_filter"));
    public static final StreamCodec<RegistryFriendlyByteBuf,SetArmFilterPayload> CODEC=StreamCodec.of((b,p)->{
        b.writeVarInt(p.menu);b.writeVarInt(p.slot);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(b,p.stack);
        FluidStack.OPTIONAL_STREAM_CODEC.encode(b,p.fluid);
        b.writeVarInt(p.index);b.writeVarInt(p.amount);b.writeVarInt(p.period);b.writeBoolean(p.flag);b.writeVarInt(p.key);b.writeBoolean(p.enabled);
    },b->new SetArmFilterPayload(b.readVarInt(),b.readVarInt(),ItemStack.OPTIONAL_STREAM_CODEC.decode(b),
            FluidStack.OPTIONAL_STREAM_CODEC.decode(b),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readVarInt(),b.readBoolean()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE,CODEC,(p,c)->c.enqueueWork(()->{
            if(c.player().containerMenu instanceof RobotArmMenu menu && menu.containerId==p.menu)menu.configure(c.player(),p);
        }));
    }
}
