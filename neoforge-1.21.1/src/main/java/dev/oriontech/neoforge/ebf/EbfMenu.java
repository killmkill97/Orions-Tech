package dev.oriontech.neoforge.ebf;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** 관찰·전압 설정만 제공한다. 플레이어/컨트롤러 아이템·유체 슬롯은 없다. */
public final class EbfMenu extends AbstractContainerMenu {
    public static final int GAS_BUTTON = 64;
    private final BlockPos pos;
    private final ApiMachineControllerBlockEntity controller;
    private final ContainerData data;
    public EbfMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){this(id,inventory,buffer.readBlockPos());}
    public EbfMenu(int id,Inventory inventory,BlockPos pos){
        super(ModMenus.EBF.get(),id);this.pos=pos;
        controller=inventory.player.level().getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity c?c:null;
        data=controller!=null&&!inventory.player.level().isClientSide?new ContainerData(){
            private long tick=Long.MIN_VALUE;private int[] values=new int[13];
            private void update(){
                if(tick==controller.getLevel().getGameTime())return;tick=controller.getLevel().getGameTime();
                var r=EbfRuntime.current(controller);
                int maximum=EbfRuntime.maximum(controller),selected=EbfRuntime.selected(controller,maximum);
                var cycle=r==null?null:EbfRuntime.cycle(controller,r,selected);
                long power=cycle==null?0:cycle.power();
                values=new int[]{controller.isFormed()?1:0,cycle==null?0:cycle.elapsed(controller.processProgress()),cycle==null?0:cycle.duration(),selected,maximum,EbfRuntime.status(controller,r,selected,power),
                    r==null||r.itemInputs().isEmpty()?0:BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(r.itemInputs().getFirst().itemId())),
                    r==null||r.itemOutputs().isEmpty()?0:BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.get(r.itemOutputs().getFirst().itemId())),
                    EbfRuntime.coilGrade(controller),(int)(power&0xFFFF),(int)(power>>>16),r==null?0:EbfData.required(r.id()),EbfGasRecipes.enabled(controller)?1:0};
            }
            @Override public int get(int index){update();return values[index];}@Override public void set(int index,int value){}@Override public int getCount(){return 13;}
        }:new SimpleContainerData(13);addDataSlots(data);
    }
    public int value(int index){return data.get(index);}
    @Override public boolean stillValid(Player player){return controller!=null&&!controller.isRemoved()&&player.level().getBlockEntity(pos)==controller&&player.level().getBlockState(pos).is(ModBlocks.ELECTRIC_BLAST_FURNACE_CONTROLLER.get())&&player.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
    @Override public boolean clickMenuButton(Player player,int tier){
        if(player.containerMenu!=this||!stillValid(player))return false;
        if(tier==GAS_BUTTON)return EbfGasRecipes.toggle(controller);
        if(tier<0||tier>EbfRuntime.maximum(controller))return false;
        return controller.setVariable("ebf_selected_tier",tier);
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}

