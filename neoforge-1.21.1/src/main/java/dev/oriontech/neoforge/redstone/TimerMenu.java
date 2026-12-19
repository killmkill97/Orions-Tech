package dev.oriontech.neoforge.redstone;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.redstone.TimerBlock.Settings;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class TimerMenu extends AbstractContainerMenu {
    private final TimerBlock.Entity timer;
    public final Settings initial;

    static void open(Player player,TimerBlock.Entity timer) {
        if(!(player instanceof ServerPlayer server) || !player.mayBuild() || player.isSpectator())return;
        server.openMenu(new SimpleMenuProvider((id,inv,p)->new TimerMenu(id,timer,timer.settings()),
                timer.getBlockState().getBlock().getName()),buf->write(buf,timer.settings()));
    }
    private TimerMenu(int id,TimerBlock.Entity timer,Settings settings) {
        super(ModMenus.TIMER.get(),id);
        this.timer=timer;
        initial=settings;
    }
    public TimerMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buf) {
        this(id,null,read(buf));
    }
    @Override public boolean stillValid(Player player) {
        return timer!=null && !timer.isRemoved() && timer.getLevel()==player.level()
                && player.mayBuild() && !player.isSpectator() && player.canInteractWithBlock(timer.getBlockPos(),4)
                && player.level().getBlockEntity(timer.getBlockPos())==timer;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}

    private static void write(RegistryFriendlyByteBuf buf,Settings settings) {
        buf.writeVarInt(settings.period());
        buf.writeVarInt(settings.pulse());
    }
    private static Settings read(RegistryFriendlyByteBuf buf) {
        return new Settings(buf.readVarInt(),buf.readVarInt());
    }
    public record Edit(int id,Settings settings) implements CustomPacketPayload {
        static final Type<Edit> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID,"timer_settings"));
        static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of(
                (buf,p)->{buf.writeVarInt(p.id);write(buf,p.settings);},buf->new Edit(buf.readVarInt(),read(buf)));
        @Override public Type<Edit> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Edit.TYPE,Edit.CODEC,(p,ctx)->ctx.enqueueWork(()->{
            var player=ctx.player();
            if(player.containerMenu instanceof TimerMenu menu && menu.containerId==p.id && menu.stillValid(player))
                menu.timer.configure(p.settings);
        }));
    }
}
