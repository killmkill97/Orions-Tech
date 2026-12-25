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
        SINGLE, PROCESSOR, STATION, TRANSFORMER, UNBOUND, CHEST, TANK, GENERATOR, TURBINE, COMBUSTION;
        private boolean turbine(){return this==TURBINE || this==COMBUSTION;}
        public boolean storage(){return this==CHEST || this==TANK;}
        static Host of(BlockEntity host){
            if(host instanceof SingleMachineBlockEntity)return SINGLE;
            if(host instanceof dev.oriontech.neoforge.superstorage.SuperChestBlockEntity)return CHEST;
            if(host instanceof dev.oriontech.neoforge.superstorage.SuperTankBlockEntity)return TANK;
            if(host instanceof ControlHatch.Entity hatch)host=hatch.controller();
            if(host instanceof dev.oriontech.neoforge.generator.GeneratorBlockEntity)return GENERATOR;
            if(host instanceof dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity c && c.turbine!=null)
                return c.turbine instanceof dev.oriontech.neoforge.turbine.LargeCombustionTurbine ? COMBUSTION : TURBINE;
            if(host instanceof dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity station)
                return station.isActiveTransformer()?TRANSFORMER:STATION;
            return host==null?UNBOUND:PROCESSOR;
        }
        private boolean supports(Control.Condition condition){
            if(storage())return false;
            return switch(condition){
                case OUTPUT -> this==STATION || this==TRANSFORMER || this==UNBOUND;
                case GENERATION -> this==GENERATOR || turbine() || this==UNBOUND;
                case BASE_GENERATION -> this==COMBUSTION || this==UNBOUND;
                case STORED -> this!=TRANSFORMER && !turbine();
                case INPUT, CONSUMPTION -> this!=GENERATOR && !turbine() &&
                        (condition==Control.Condition.INPUT || this!=STATION && this!=TRANSFORMER);
                case PROGRESS -> this!=GENERATOR && this!=STATION && this!=TRANSFORMER;
                default -> true;
            };
        }
        public boolean supports(Control.Reason reason){
            return switch(this){
                case SINGLE -> reason.ordinal()<=Control.Reason.FILTER.ordinal();
                case GENERATOR,TURBINE,COMBUSTION -> reason==Control.Reason.ANY || reason==Control.Reason.MANUAL
                        || reason==Control.Reason.REDSTONE || reason==Control.Reason.OUTPUT_FULL;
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
    public final long defaultWatts;
    private static long defaultWatts(BlockEntity host){
        return host instanceof dev.oriontech.neoforge.generator.GeneratorBlockEntity generator
                ?generator.tier().voltage():16384;
    }
    private final boolean heat;
    public final ControlSensors.Pressure pressure;

    public static void open(Player player,BlockEntity host,Direction side,Control control){
        if(!(player instanceof ServerPlayer server) || !player.mayBuild() || player.isSpectator())return;
        var title=Component.translatable(host instanceof ControlHost
                ?"item.orionstech.redstone_controller_module":"block.orionstech.redstone_control_hatch");
        var slots=Slots.of(host);
        var sensors=ControlSensors.of(host);
        server.openMenu(new SimpleMenuProvider((id,inv,p)->new ControlMenu(id,host,side,control,slots,sensors),title),buf->{
            buf.writeEnum(Host.of(host));
            if(host instanceof dev.oriontech.neoforge.generator.GeneratorBlockEntity)buf.writeVarLong(defaultWatts(host));
            buf.writeBoolean(sensors.microHu()!=null);
            buf.writeEnum(sensors.pressure());
            control.settings().write(buf);
            buf.writeVarInt(slots.items);buf.writeVarInt(slots.tanks);
            buf.writeVarInt(slots.itemInputs);buf.writeVarInt(slots.fluidInputs);
            if(slots.items>0 || slots.tanks>0)control.stock().write(buf);
        });
    }
    private record Slots(int items,int tanks,int itemInputs,int fluidInputs){
        static Slots of(BlockEntity host){
            if(host instanceof SingleMachineBlockEntity machine)
                return new Slots(machine.getContainerSize(),machine.fluids().getTanks(),
                        machine.kind().itemInputs(),machine.kind().fluidInputs());
            if(host instanceof ControlHatch.Entity hatch)
                return new Slots(hatch.buses.size(),0,hatch.buses.inputs(),0);
            return switch(Host.of(host)){
                case CHEST -> new Slots(1,0,1,0);
                case TANK -> new Slots(0,1,0,1);
                default -> new Slots(0,0,0,0);
            };
        }
    }
    private ControlMenu(int id,BlockEntity host,Direction side,Control control,Slots slots,ControlSensors sensors){
        super(ModMenus.REDSTONE_CONTROL.get(),id);
        this.host=host;this.side=side;target=control;initial=control.settings();
        kind=Host.of(host);
        defaultWatts=defaultWatts(host);
        heat=sensors.microHu()!=null;pressure=sensors.pressure();
        items=slots.items;tanks=slots.tanks;itemInputs=slots.itemInputs;fluidInputs=slots.fluidInputs;
        stock=items>0 || tanks>0?control.stock():null;
    }
    public ControlMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){
        super(ModMenus.REDSTONE_CONTROL.get(),id);
        host=null;side=null;target=null;
        kind=buf.readEnum(Host.class);
        defaultWatts=kind==Host.GENERATOR?buf.readVarLong():16384;
        heat=buf.readBoolean();pressure=buf.readEnum(ControlSensors.Pressure.class);
        initial=Control.Settings.read(buf);
        items=buf.readVarInt();tanks=buf.readVarInt();
        itemInputs=buf.readVarInt();fluidInputs=buf.readVarInt();
        stock=items>0 || tanks>0?StockRules.read(buf):null;
    }
    public boolean supports(Control.Condition condition){
        return switch(condition){
            case HEAT -> heat || kind==Host.UNBOUND;
            case PRESSURE -> pressure!=ControlSensors.Pressure.NONE || kind==Host.UNBOUND;
            case STOCK -> stock!=null;
            default -> kind.supports(condition);
        };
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
                if(menu.kind.storage() || !p.settings.input() && !menu.supports(p.settings.condition())
                        || menu.target.settings().equals(p.settings))return;
                menu.target.configure(p.settings);
                menu.target.updateStock(menu.host);
                menu.host.setChanged();
                menu.host.getLevel().updateNeighborsAt(menu.host.getBlockPos(),menu.host.getBlockState().getBlock());
            }
        }));
    }
}
