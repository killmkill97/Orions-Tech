package dev.oriontech.neoforge.me;

import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.PartRole;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Small adapters for custom multiblock runtimes that predate the common recipe engine. */
public final class MePorts {
    public static final class Items implements Container {
        public final MeDeviceEntity device;public final MeBuffer buffer;public final boolean output;public final int patternSlot;
        public Items(MeDeviceEntity device,MeBuffer buffer,boolean output){this(device,buffer,output,-1);}
        public Items(MeDeviceEntity device,MeBuffer buffer,boolean output,int patternSlot){this.device=device;this.buffer=buffer;this.output=output;this.patternSlot=patternSlot;}
        public int getContainerSize(){return MeBuffer.TYPES;}public int getMaxStackSize(){return 4096;}
        public boolean isEmpty(){for(int i=0;i<MeBuffer.TYPES;i++)if(buffer.amount(i)>0)return false;return true;}
        public ItemStack getItem(int slot){var key=buffer.key(slot);return key==null?ItemStack.EMPTY:key.item().copyWithCount((int)buffer.amount(slot));}
        public void setItem(int slot,ItemStack stack){if(buffer.unresolved(slot))throw new IllegalStateException("Unavailable resource key is preserved");buffer.set(slot,MeKey.of(stack),stack.getCount());device.changed();}
        public ItemStack removeItem(int slot,int count){var stack=getItem(slot);int n=(int)buffer.extract(slot,count,false);if(n>0){if(!output&&patternSlot>=0){var key=MeKey.of(stack);if(key!=null){device.data().consumeOwned(patternSlot,key,n,null);if(device.getLevel() instanceof net.minecraft.server.level.ServerLevel level)device.data().indexOwned(level,device.id());}}device.changed();}return stack.copyWithCount(n);}
        public ItemStack removeItemNoUpdate(int slot){return removeItem(slot,Integer.MAX_VALUE);}
        public boolean stillValid(Player player){return !device.isRemoved();}public void setChanged(){device.changed();}
        public void clearContent(){throw new UnsupportedOperationException("ME resources require explicit extraction");}
    }
    public static List<Container> items(ApiMachineControllerBlockEntity c,PartRole role,List<? extends Container> regular){var out=new ArrayList<Container>(regular);for(var d:MeMultiblocks.devices(c))if(d.kind().role==role&&!d.kind().fluid()&&d.kind()!=MeHatches.Kind.PATTERN)out.add(new Items(d,d.data().main,role==PartRole.ITEM_OUTPUT));return out;}
    public static boolean allows(Container container,int slot,ItemStack stack){return container instanceof Items p?!p.buffer.unresolved(slot)&&p.output&&(p.device.kind()==MeHatches.Kind.PATTERN||p.device.accepts(MeKey.of(stack))):dev.oriontech.neoforge.filter.SlotFilters.allows(container,slot,stack);}
    public static int limit(Container container,ItemStack stack){return container instanceof Items?4096:container.getMaxStackSize(stack);}
    public static PartRole role(Container container){return container instanceof Items p?p.output?PartRole.ITEM_OUTPUT:PartRole.ITEM_INPUT:((dev.kmutliblock.multiblock.MultiblockPart)container).role();}
    public static ItemStack insert(Container container,ItemStack offered){var left=offered.copy();for(int pass=0;pass<2;pass++)for(int i=0;i<container.getContainerSize()&&!left.isEmpty();i++){var held=container.getItem(i);if(!allows(container,i,left)||(pass==0&&held.isEmpty())||(pass==1&&!held.isEmpty())||!held.isEmpty()&&!ItemStack.isSameItemSameComponents(held,left))continue;int n=Math.min(left.getCount(),Math.max(0,limit(container,left)-(held.isEmpty()?0:held.getCount())));if(n>0){container.setItem(i,left.copyWithCount((held.isEmpty()?0:held.getCount())+n));left.shrink(n);}}return left;}
    public static List<net.neoforged.neoforge.fluids.capability.IFluidHandler> fluids(ApiMachineControllerBlockEntity c,PartRole role,List<FluidHatchBlockEntity> nativeHatches){var out=new ArrayList<net.neoforged.neoforge.fluids.capability.IFluidHandler>();for(var h:nativeHatches)out.add(h.getFluidHandler());for(var d:MeMultiblocks.devices(c))if(d.kind().fluid()&&d.role()==role)out.add(d.fluids());return out;}
    private MePorts(){}
}
