package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ControlMenu extends AbstractContainerMenu {
    private final BlockEntity host;
    private final Direction side;
    private final Control target;
    public final Control.Settings initial;
    public final int items,tanks,itemInputs,fluidInputs;
    public final StockRules stock;
    public enum Host {
        SINGLE, PROCESSOR, STATION, TRANSFORMER, UNBOUND, CHEST, TANK;
        public boolean storage(){return this==CHEST || this==TANK;}
        static Host of(BlockEntity host){
            if(host instanceof SingleMachineBlockEntity)return SINGLE;
            if(host instanceof dev.oriontech.neoforge.superstorage.SuperChestBlockEntity)return CHEST;
            if(host instanceof dev.oriontech.neoforge.superstorage.SuperTankBlockEntity)return TANK;
            if(host instanceof ControlHatch.Entity hatch)host=hatch.controller();
            if(host instanceof dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity station)
                return station.isActiveTransformer()?TRANSFORMER:STATION;
            return host==null?UNBOUND:PROCESSOR;
        }
        public boolean supports(Control.Condition condition){
            if(condition==Control.Condition.STOCK)return storage() || this==SINGLE;
            if(storage())return false;
            return switch(condition){
                case OUTPUT -> this!=SINGLE && this!=PROCESSOR;
                case STORED -> this!=TRANSFORMER;
                case PROGRESS, CONSUMPTION -> this!=STATION && this!=TRANSFORMER;
                default -> true;
            };
        }
        public boolean supports(Control.Reason reason){
            return switch(this){
                case SINGLE -> reason.ordinal()<=Control.Reason.FILTER.ordinal();
                case STATION,TRANSFORMER -> reason==Control.Reason.ANY || reason==Control.Reason.MANUAL
                        || reason==Control.Reason.REDSTONE || this==STATION && reason==Control.Reason.OVER_CAPACITY;
                case PROCESSOR -> reason!=Control.Reason.MELTING && reason!=Control.Reason.CATALYST
                        && reason!=Control.Reason.FILTER && reason!=Control.Reason.OVER_CAPACITY;
                case UNBOUND -> true;
                case CHEST,TANK -> false;
            };
        }
    }
    public final Host kind;

    public static void open(Player player,BlockEntity host,Direction side,Control control){
        if(!(player instanceof ServerPlayer server) || !player.mayBuild() || player.isSpectator())return;
        var title=Component.translatable(host instanceof ControlHost
                ?"item.orionstech.redstone_controller_module":"block.orionstech.redstone_control_hatch");
        server.openMenu(new SimpleMenuProvider((id,inv,p)->new ControlMenu(id,host,side,control),title),buf->{
            buf.writeEnum(Host.of(host));
            control.settings().write(buf);
            if(host instanceof SingleMachineBlockEntity machine){
                buf.writeVarInt(machine.getContainerSize());buf.writeVarInt(machine.fluids().getTanks());
                buf.writeVarInt(machine.kind().itemInputs());buf.writeVarInt(machine.kind().fluidInputs());
            }
            if(host instanceof ControlHost)control.stock().write(buf);
        });
    }
    private ControlMenu(int id,BlockEntity host,Direction side,Control control){
        super(ModMenus.REDSTONE_CONTROL.get(),id);
        this.host=host;this.side=side;target=control;initial=control.settings();
        kind=Host.of(host);
        var machine=host instanceof SingleMachineBlockEntity m?m:null;
        items=machine==null?(kind==Host.CHEST?1:0):machine.getContainerSize();
        tanks=machine==null?(kind==Host.TANK?1:0):machine.fluids().getTanks();
        itemInputs=machine==null?items:machine.kind().itemInputs();
        fluidInputs=machine==null?tanks:machine.kind().fluidInputs();
        stock=host instanceof ControlHost?control.stock():null;
    }
    public ControlMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){
        super(ModMenus.REDSTONE_CONTROL.get(),id);
        host=null;side=null;target=null;
        kind=buf.readEnum(Host.class);initial=Control.Settings.read(buf);
        items=kind==Host.SINGLE?buf.readVarInt():kind==Host.CHEST?1:0;
        tanks=kind==Host.SINGLE?buf.readVarInt():kind==Host.TANK?1:0;
        itemInputs=kind==Host.SINGLE?buf.readVarInt():items;
        fluidInputs=kind==Host.SINGLE?buf.readVarInt():tanks;
        stock=kind.supports(Control.Condition.STOCK)?StockRules.read(buf):null;
    }
    @Override public boolean stillValid(Player player){
        if(player.level().isClientSide)return true;
        if(host==null || host.isRemoved() || !player.mayBuild() || player.isSpectator() || player.level()!=host.getLevel()
                || !player.blockPosition().closerThan(host.getBlockPos(),8)
                || player.level().getBlockEntity(host.getBlockPos())!=host)return false;
        return host instanceof ControlHost m ? m.control(side)==target
                : host instanceof ControlHatch.Entity h && h.control==target;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}

    public record Apply(int id,Control.Settings settings) implements CustomPacketPayload {
        static final Type<Apply> TYPE=new Type<>(ResourceLocation.parse("orionstech:redstone_control"));
        static final StreamCodec<RegistryFriendlyByteBuf,Apply> CODEC=StreamCodec.of(
                (buf,p)->{buf.writeVarInt(p.id);p.settings.write(buf);},
                buf->new Apply(buf.readVarInt(),Control.Settings.read(buf)));
        @Override public Type<Apply> type(){return TYPE;}
    }
    public record Edit(int id,int index,StockRules.Rule rule,boolean all) implements CustomPacketPayload {
        static final Type<Edit> TYPE=new Type<>(ResourceLocation.parse("orionstech:redstone_stock"));
        static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of(
                (buf,p)->{buf.writeVarInt(p.id);buf.writeByte(p.index);buf.writeBoolean(p.rule!=null);
                    if(p.rule!=null)p.rule.write(buf);buf.writeBoolean(p.all);},
                buf->new Edit(buf.readVarInt(),buf.readByte(),buf.readBoolean()?StockRules.Rule.read(buf):null,buf.readBoolean()));
        @Override public Type<Edit> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("1").playToServer(Edit.TYPE,Edit.CODEC,(p,ctx)->ctx.enqueueWork(()->{
            var player=ctx.player();
            if(!(player.containerMenu instanceof ControlMenu menu) || menu.containerId!=p.id || !menu.stillValid(player)
                    || menu.stock==null || !menu.target.watchesStock() || p.index< -1 || p.index>=StockRules.SIZE
                    || p.rule!=null && !p.rule.valid(menu.items,menu.tanks))return;
            if(p.index>=0)menu.stock.set(p.index,p.rule);
            menu.stock.all(p.all);
            menu.host.setChanged();
            if(menu.target.updateStock(menu.host))
                menu.host.getLevel().updateNeighborsAt(menu.host.getBlockPos(),menu.host.getBlockState().getBlock());
        }));
        event.registrar("1").playToServer(Apply.TYPE,Apply.CODEC,(p,ctx)->ctx.enqueueWork(()->{
            var player=ctx.player();
            if(player.containerMenu instanceof ControlMenu menu && menu.containerId==p.id && menu.stillValid(player) && p.settings.valid()){
                if(menu.kind.storage() || p.settings.condition()==Control.Condition.STOCK && menu.stock==null
                        || menu.target.settings().equals(p.settings))return;
                menu.target.configure(p.settings);
                menu.target.updateStock(menu.host);
                menu.host.setChanged();
                menu.host.getLevel().updateNeighborsAt(menu.host.getBlockPos(),menu.host.getBlockState().getBlock());
            }
        }));
    }
}
