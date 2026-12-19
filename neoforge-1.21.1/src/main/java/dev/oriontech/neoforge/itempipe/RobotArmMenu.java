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
    private final BlockPos pos;
    private final Direction face;
    private final BlockEntity pipe;
    private final RobotArmSettings original;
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
        original=settings();
        var block=level.getBlockState(pos).getBlock();
        fluid=block instanceof PipeBlock;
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
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,9+row*9+col,72+col*18,154+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,72+col*18,212));
    }
    public RobotArmSettings settings(){
        if(pipe instanceof PipeBlockEntity liquids)return liquids.pump(face);
        return pipe instanceof ItemPipeBlockEntity items?items.arm(face):null;
    }
    public int indexedSlots(){return slotsAvailable.get();}
    public boolean exporting(){return pipe!=null && PipeBlock.port(pipe.getBlockState(),face)==PipePort.INPUT;}
    public int maximum(int ticks){
        var settings=settings();
        return settings==null?0:TransferSettings.maximum(base,settings.tier,fluid,ticks);
    }
    @Override public boolean stillValid(Player player){
        return pipe!=null && !pipe.isRemoved() && player.level()==pipe.getLevel() && player.level().hasChunkAt(pos)
                && player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64
                && player.level().getBlockEntity(pos)==pipe && original!=null && (player.level().isClientSide||settings()==original);
    }
    private void changed(){
        if(pipe instanceof PipeBlockEntity be)be.changed();
        else ((ItemPipeBlockEntity)pipe).changed();
    }
    public void configure(Player player, SetArmFilterPayload p) {
        if(player.level().isClientSide||!stillValid(player)||!player.mayBuild()||player.isSpectator())return;
        var transfer=original.transfer;
        if(p.slot()==-1){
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
                if(exporting() || p.key()<-2 || p.key()>=TransferSettings.Limit.KEYS)return;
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
        pipe.setChanged();
        player.level().sendBlockUpdated(pos,pipe.getBlockState(),pipe.getBlockState(),2);
    }
    @Override public boolean clickMenuButton(Player player,int id){
        if(player.level().isClientSide||!stillValid(player)||!player.mayBuild()||player.isSpectator())return false;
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
