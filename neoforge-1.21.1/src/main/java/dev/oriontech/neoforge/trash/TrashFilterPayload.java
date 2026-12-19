package dev.oriontech.neoforge.trash;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record TrashFilterPayload(int menu,int slot,ItemStack item,FluidStack fluid) implements CustomPacketPayload {
    public static final Type<TrashFilterPayload> TYPE=new Type<>(ResourceLocation.parse("orionstech:trash_filter"));
    public static final StreamCodec<RegistryFriendlyByteBuf,TrashFilterPayload> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeVarInt(p.slot);ItemStack.OPTIONAL_STREAM_CODEC.encode(b,p.item.isEmpty()?ItemStack.EMPTY:p.item.copyWithCount(1));FluidStack.OPTIONAL_STREAM_CODEC.encode(b,p.fluid.isEmpty()?FluidStack.EMPTY:p.fluid.copyWithAmount(1));},b->new TrashFilterPayload(b.readVarInt(),b.readVarInt(),ItemStack.OPTIONAL_STREAM_CODEC.decode(b),FluidStack.OPTIONAL_STREAM_CODEC.decode(b)));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event){event.registrar("1").playToServer(TYPE,CODEC,(p,c)->c.enqueueWork(()->{if(c.player().containerMenu instanceof TrashMenu menu&&menu.containerId==p.menu)menu.filter(c.player(),p.slot,p.item,p.fluid);}));}
}
