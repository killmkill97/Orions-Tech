package dev.oriontech.neoforge.drill;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class MineralDrillMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final ApiMachineControllerBlockEntity controller;
    private final ContainerData data;
    private static final int VALUES=15;
    public MineralDrillMenu(int id,Inventory inv,RegistryFriendlyByteBuf buffer){this(id,inv,buffer.readBlockPos());}
    public MineralDrillMenu(int id,Inventory inv,BlockPos pos){
        super(ModMenus.MINERAL_DRILL.get(),id);this.pos=pos;controller=inv.player.level().getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity c?c:null;
        data=controller!=null&&!inv.player.level().isClientSide?new ContainerData(){
            private long tick=Long.MIN_VALUE;private int[] values=new int[VALUES];
            private void update(){if(tick!=controller.getLevel().getGameTime()){tick=controller.getLevel().getGameTime();values=MineralDrillRuntime.view(controller);}}
            @Override public int get(int i){update();return i<VALUES?values[i]&0xFFFF:values[i-VALUES]>>>16;}@Override public void set(int i,int v){}@Override public int getCount(){return VALUES*2;}
        }:new SimpleContainerData(VALUES*2);addDataSlots(data);
    }
    public int value(int i){return (data.get(i)&0xFFFF)|(data.get(i+VALUES)<<16);}
    @Override public boolean stillValid(Player p){return controller!=null&&!controller.isRemoved()&&p.level().getBlockEntity(pos)==controller&&MineralDrillRuntime.owns(controller)&&p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
    @Override public boolean clickMenuButton(Player p,int tier){return p.containerMenu==this&&stillValid(p)&&MineralDrillRuntime.select(controller,tier);}
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
