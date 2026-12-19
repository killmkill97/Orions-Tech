package dev.oriontech.neoforge.largefurnace;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** 해치에서만 처리하며, 메뉴에는 상태 동기화 값만 둔다. */
public final class LargeFurnaceMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final ApiMachineControllerBlockEntity controller;
    private final ContainerData data;
    public LargeFurnaceMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos());}
    public LargeFurnaceMenu(int id,Inventory inventory,BlockPos pos){
        super(ModMenus.LARGE_FURNACE.get(),id);this.pos=pos;
        controller=inventory.player.level().getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity c?c:null;
        data=controller!=null&&!inventory.player.level().isClientSide?new ContainerData(){
            private long tick=Long.MIN_VALUE;private int[] values=new int[13];
            private void update(){if(tick!=controller.getLevel().getGameTime()){tick=controller.getLevel().getGameTime();values=LargeFurnaceRuntime.view(controller);}}
            @Override public int get(int i){update();return i<13?values[i]&0xFFFF:values[i-13]>>>16;}@Override public void set(int i,int v){}@Override public int getCount(){return 26;}
        }:new SimpleContainerData(26);addDataSlots(data);
    }
    public int value(int i){return (data.get(i)&0xFFFF)|(data.get(i+13)<<16);}
    @Override public boolean stillValid(Player p){return controller!=null&&!controller.isRemoved()&&p.level().getBlockEntity(pos)==controller&&p.level().getBlockState(pos).is(ModBlocks.LARGE_FURNACE_CONTROLLER.get())&&p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
    @Override public boolean clickMenuButton(Player player,int id){
        if(player.containerMenu!=this||!stillValid(player)||id!=0)return false;
        return player.level().isClientSide||LargeFurnaceRuntime.toggleMode(controller);
    }
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
