package dev.oriontech.neoforge.heat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class HeatMenu extends AbstractContainerMenu {
    private final BlockEntity source;
    private final SimpleContainerData data = new SimpleContainerData(16 * 4);

    public HeatMenu(int id, BlockEntity source) {
        super(Heat.MENU.get(), id);
        this.source = source;
        update();
        addDataSlots(data);
    }
    private void put(int index,long number) {
        for (int i=0;i<4;i++) data.set(index*4+i, (int)(number >>> (16*i)) & 65535);
    }
    public long value(int index) {
        long n=0;
        for (int i=0;i<4;i++) n |= (data.get(index*4+i)&65535L) << (16*i);
        return n;
    }
    public double number(int index) { return Double.longBitsToDouble(value(index)); }
    private void decimal(int index,double v) { put(index,Double.doubleToLongBits(v)); }
    private void update() {
        if (source == null) return;
        HeatNetworks.Node node;
        if (source instanceof CoolingFan.Entity fan) {
            node=fan.contact;
            put(0,1);
            put(1,fan.status);
            put(2,fan.parallel);
            put(3,fan.removed);
            put(4,fan.energy);
            put(5,fan.tier.voltage());
        } else {
            var hatch=(HeatHatch.Entity)source;
            node=hatch.contact;
            put(1,node==null ? 5 : node.group.status!=0 ? node.group.status : !node.full()?3:0);
            put(2,hatch.owner==null?0:1);
            put(3,hatch.flow);
            decimal(4,hatch.owner==null?0:hatch.owner.body.temperature());
        }
        var body=node==null?null:node.body;
        var group=node==null?null:node.group;
        decimal(6,body==null?ThermalBody.AMBIENT:body.temperature());
        put(7,body==null?0:body.heat());
        decimal(8,body==null?0:body.capacity);
        put(9,group==null?0:group.filled);
        put(10,group==null?0:group.nodes.size());
        put(11,group==null?0:group.volume);
        put(12,group==null||group.coolant.isEmpty()?0:BuiltInRegistries.FLUID.getId(group.coolant.getFluid()));
        decimal(13,group==null||group.properties==null?0:group.properties.conductivity());
        decimal(14,group==null||group.properties==null?0:group.properties.specificHeat());
        put(15,group==null?5:group.status);
    }
    @Override public void broadcastChanges() { update(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player player) {
        return source==null || !source.isRemoved() && player.canInteractWithBlock(source.getBlockPos(),4.0);
    }
    @Override public ItemStack quickMoveStack(Player player,int slot) { return ItemStack.EMPTY; }
}
