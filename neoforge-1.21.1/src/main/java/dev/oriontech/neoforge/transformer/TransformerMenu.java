package dev.oriontech.neoforge.transformer;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class TransformerMenu extends AbstractContainerMenu {
 private static final int VALUES=12;
 private final BlockPos pos;private final TransformerBlockEntity be;private final ContainerData data;
 public TransformerMenu(int id,Inventory inv,RegistryFriendlyByteBuf b){this(id,inv,b.readBlockPos());}
 public TransformerMenu(int id,Inventory inv,BlockPos p){
  super(ModMenus.TRANSFORMER.get(),id);pos=p;be=inv.player.level().getBlockEntity(p) instanceof TransformerBlockEntity t?t:null;
  data=be!=null&&!inv.player.level().isClientSide?new ContainerData(){
   long tick=Long.MIN_VALUE;long[] values=new long[VALUES];
   public int get(int i){if(tick!=be.getLevel().getGameTime()){tick=be.getLevel().getGameTime();values=be.view();}return (int)(values[i/4]>>>((i%4)*16));}
   public void set(int i,int v){}public int getCount(){return VALUES*4;}
  }:new SimpleContainerData(VALUES*4);addDataSlots(data);
 }
 public long value(int index){long n=0;for(int i=0;i<4;i++)n|=(data.get(index*4+i)&0xFFFFL)<<(i*16);return n;}
 public boolean stillValid(Player p){return be!=null&&!be.isRemoved()&&p.level().getBlockEntity(pos)==be&&p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<64;}
 public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
