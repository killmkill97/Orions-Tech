package dev.oriontech.neoforge.itempipe;

import dev.oriontech.neoforge.pipe.*;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RobotArmMenu extends AbstractContainerMenu {
    public static final int CLEAR_FILTERS = 8;
    private final BlockPos pos;
    private final Direction face;
    private final BlockEntity pipe;
    private RobotArmSettings original;
    public final PrecisionValve.ValveEntity valve;
    public static final int PROFILE=10, ENABLE=19, FALLBACK=20, RANGE=-2;
    private int profile;
    private final DataSlot signal=DataSlot.standalone(), outlet=DataSlot.standalone();
    private final DataSlot slotsAvailable=DataSlot.standalone();
    private final int base;
    public final boolean fluid;
    public RobotArmMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){
        this(id,inventory,buffer.readBlockPos(),buffer.readEnum(Direction.class));
    }
    public RobotArmMenu(int id,Inventory inventory,BlockPos pos,Direction face){
        super(ModMenus.ROBOT_ARM.get(),id);
        this.pos=pos;this.face=face;
        var level=inventory.player.level();
        pipe=level.getBlockEntity(pos);
        valve=pipe instanceof PrecisionValve.ValveEntity v?v:null;
        original=settings();
        var block=level.getBlockState(pos).getBlock();
        fluid=block instanceof PipeBlock||valve!=null&&!valve.items();
        base=block instanceof PipeBlock liquids?liquids.rate():block instanceof ItemPipeBlock items?items.rate():0;
        if(!level.isClientSide && !exporting() && level.hasChunkAt(pos.relative(face))) {
            if(fluid) {
                var tank=level.getCapability(Capabilities.FluidHandler.BLOCK,pos.relative(face),face.getOpposite());
                if(tank!=null && TransferSettings.indexed(tank))slotsAvailable.set(Math.min(32767,tank.getTanks()));
            } else {
                var handler=level.getCapability(Capabilities.ItemHandler.BLOCK,pos.relative(face),face.getOpposite());
                if(handler!=null)slotsAvailable.set(Math.min(32767,handler.getSlots()));
            }
        }
        addDataSlot(slotsAvailable);
        addDataSlot(signal);
        addDataSlot(outlet);
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,9+row*9+col,72+col*18,154+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,72+col*18,212));
    }
    @Override public void broadcastChanges() {
        if(valve!=null && valve.getLevel() instanceof net.minecraft.server.level.ServerLevel level){
            signal.set(valve.signal());
            var next=pos.relative(face);
            if(fluid){
                var tank=level.hasChunkAt(next)?level.getCapability(Capabilities.FluidHandler.BLOCK,next,face.getOpposite()):null;
                outlet.set(tank!=null && tank.getTanks()>0?1:0);
                slotsAvailable.set(tank!=null && TransferSettings.indexed(tank)?Math.min(32767,tank.getTanks()):0);
            }else{
                var handler=level.hasChunkAt(next)?level.getCapability(Capabilities.ItemHandler.BLOCK,next,face.getOpposite()):null;
                int slots=handler==null?0:Math.min(32767,handler.getSlots());
                outlet.set(slots>0?1:0);
                slotsAvailable.set(slots);
            }
        }
        super.broadcastChanges();
    }
    public boolean storage(){return valve==null||outlet.get()!=0;}
    public int signal(){return signal.get();}
    public int profile(){return profile;}
    public void select(int i){profile=i;original=settings();}
    public RobotArmSettings settings(){
        if(valve!=null)return valve.profiles[profile].settings;
        if(pipe instanceof PipeBlockEntity liquids)return liquids.pump(face);
        return pipe instanceof ItemPipeBlockEntity items?items.arm(face):null;
    }
    public int indexedSlots(){return slotsAvailable.get();}
    public boolean exporting() {
        if (valve != null || pipe == null || PipeBlock.port(pipe.getBlockState(),face) == PipePort.NONE) return false;
        if (pipe.getLevel() instanceof net.minecraft.server.level.ServerLevel server) {
            return (fluid ? dev.oriontech.neoforge.pipe.PipeConnections.mode(server,pos,pipe.getBlockState(),face)
                    : ItemPipeConnections.mode(server,pos,pipe.getBlockState(),face)) == PipePort.INPUT;
        }
        return PipePort.decode(dev.oriontech.neoforge.pipe.PipePortSync.clientModes(pos),face) == PipePort.INPUT;
    }
    public int maximum(int ticks){
        var settings=settings();
        return settings==null?0:TransferSettings.maximum(base,settings.tier,fluid,ticks);
    }
    @Override public boolean stillValid(Player player){
        return pipe!=null && !pipe.isRemoved() && player.level()==pipe.getLevel() && player.level().hasChunkAt(pos)
                && player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64
                && player.level().getBlockEntity(pos)==pipe && original!=null && (player.level().isClientSide||settings()==original)
                && (valve==null||valve.getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)==face);
    }
    private void changed(){
        if(valve!=null)valve.changed();
        else if(pipe instanceof PipeBlockEntity be)be.changed();
        else ((ItemPipeBlockEntity)pipe).changed();
    }
    public void configure(Player player, SetArmFilterPayload p) {
        if(player.level().isClientSide||!stillValid(player)||!player.mayBuild()||player.isSpectator())return;
        var transfer=original.transfer;
        if(p.slot()==RANGE){
            if(valve==null||p.index()<0||p.amount()>15||p.index()>p.amount())return;
            var range=valve.profiles[profile];
            range.min=p.index();range.max=p.amount();
        } else if(p.slot()==-1){
            if(!exporting()||p.index()<0||p.index()>=TransferSettings.UNITS.length||p.amount()<0||!p.stack().isEmpty()||!p.fluid().isEmpty())return;
            int ticks=p.period();
            if(ticks<1 || ticks%TransferSettings.UNITS[p.index()]!=0 || p.amount()<1 || p.amount()>maximum(ticks))return;
            int active=p.enabled()?ticks:0;
            if(transfer.ticks!=active){
                long due=player.level().getGameTime()+(active>0?active:fluid?1:ItemPipeMaterial.interval(original.tier));
                if(pipe instanceof PipeBlockEntity be)be.nextTransfer[face.ordinal()]=due;
                else ((ItemPipeBlockEntity)pipe).nextTransfer[face.ordinal()]=due;
            }
            transfer.ticks=active;
            transfer.pausedTicks=ticks;
            transfer.amount=p.amount();transfer.exact=p.flag();transfer.unit=p.index();
        } else {
            if(p.slot()<0||p.slot()>=18||!(fluid?p.stack().isEmpty():p.fluid().isEmpty()))return;
            var item=p.stack().isEmpty()?ItemStack.EMPTY:p.stack().copyWithCount(1);
            var liquid=p.fluid().isEmpty()?FluidStack.EMPTY:p.fluid().copyWithAmount(1);
            if(p.slot()<9) {
                if(fluid)original.fluids.set(p.slot(),TransferSettings.canonical(liquid));
                else original.filter(p.slot(),item);
            } else {
                if(exporting() || !storage() || p.key()<-2 || p.key()>=TransferSettings.Limit.KEYS)return;
                int row=p.slot()-9;
                if(p.key()==-2)transfer.limits[row]=null;
                else{
                    if(p.amount()<0 || p.index()<TransferSettings.ALL || p.index()>=indexedSlots())return;
                    var rule=transfer.limits[row];
                    if(rule==null)transfer.limits[row]=rule=new TransferSettings.Limit();
                    rule.slot=p.index();rule.count=p.amount();rule.data=p.flag();rule.whitelist=p.enabled();
                    if(p.key()>=0)rule.set(p.key(),item,liquid);
                }
            }
        }
        // 필터·재고·주기는 실시간으로 읽으므로 키 입력마다 경로를 재구축할 필요가 없다.
        if(valve!=null){valve.changed();return;}
        pipe.setChanged();
        player.level().sendBlockUpdated(pos,pipe.getBlockState(),pipe.getBlockState(),2);
    }
    @Override public boolean clickMenuButton(Player player,int id){
        if(player.level().isClientSide||!stillValid(player)||!player.mayBuild()||player.isSpectator())return false;
        if(valve!=null) {
            if(id==7 || id>=3 && id<=6 && !storage())return false;
            if(id>=PROFILE && id<ENABLE){select(id-PROFILE);return true;}
            if(id>=ENABLE){
                var p=valve.profiles[profile];
                if(id==ENABLE)p.enabled=!p.enabled;
                else if(id==FALLBACK)valve.defaultOpen=!valve.defaultOpen;
                else return false;
                changed();
                return true;
            }
        }
        switch(id){
            case 0->original.whitelist=!original.whitelist;
            case 1->original.matchData=!original.matchData;
            case 2->{if(!exporting())return false;original.distribution=RobotArmSettings.Distribution.values()[(original.distribution.ordinal()+1)%4];}
            case 3,4,5,6->{if(exporting())return false;int delta=switch(id){case 3->-10;case 4->-1;case 5->1;default->10;};original.priority=Math.clamp(original.priority+delta,-999,999);}
            case 7->{
                if(pipe instanceof PipeBlockEntity be)be.detach(face,player);
                else ((ItemPipeBlockEntity)pipe).detach(face,player);
                player.closeContainer();return true;
            }
            case CLEAR_FILTERS -> {
                if (fluid) java.util.Collections.fill(original.fluids, FluidStack.EMPTY);
                else java.util.Collections.fill(original.filters, ItemStack.EMPTY);
            }
            default->{return false;}
        }
        changed();return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        var stack=slot.getItem();var copy=stack.copy();
        if(!moveItemStackTo(stack,index<27?27:0,index<27?36:27,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        return copy;
    }
}
