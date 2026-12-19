package dev.oriontech.neoforge.generator;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public final class GeneratorMenu extends AbstractContainerMenu implements dev.oriontech.neoforge.menu.FluidClearTarget.Menu {
    private final BlockPos pos;
    private final GeneratorBlockEntity generator;
    private final ContainerData data;
    public GeneratorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) { this(id, inventory, buffer.readBlockPos()); }
    public GeneratorMenu(int id, Inventory inventory, BlockPos pos) {
        super(ModMenus.GENERATOR.get(), id); this.pos = pos;
        generator = inventory.player.level().getBlockEntity(pos) instanceof GeneratorBlockEntity be ? be : null;
        data = inventory.player.level().isClientSide || generator == null ? new SimpleContainerData(14) : new ContainerData() {
            @Override public int get(int index) { return switch (index) {
                case 0 -> (int) generator.buffer().energy(); case 1 -> (int) (generator.buffer().energy() >>> 16);
                case 2 -> (int) generator.capacity(); case 3 -> (int) (generator.capacity() >>> 16);
                case 4 -> generator.fuel().getFluidAmount(); case 5 -> BuiltInRegistries.FLUID.getId(generator.fuel().getFluid().getFluid());
                case 6 -> generator.buffer().parallels(); case 7 -> (int) generator.buffer().generated(); case 8 -> generator.output().ordinal(); case 9 -> generator.status(); default -> index>=10&&index<14?(int)(generator.remainingFuelEnergy()>>>((index-10)*16)):0;
            }; }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 14; }
        };
        addDataSlots(data);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, 9+row*9+col, 8+col*18, 84+row*18));
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8+col*18, 142));
    }
    public long energy() { return (data.get(0)&0xFFFFL)|((data.get(1)&0xFFFFL)<<16); }
    public long capacity() { return (data.get(2)&0xFFFFL)|((data.get(3)&0xFFFFL)<<16); }
    public long remainingFuelEnergy(){long result=0;for(int i=0;i<4;i++)result|=(data.get(10+i)&0xFFFFL)<<(i*16);return result;}
    public int amount() { return data.get(4)&0xFFFF; }
    public int parallels() { return data.get(6)&0xFFFF; }
    public int generated() { return data.get(7)&0xFFFF; }
    public int status() { return data.get(9); }
    public Direction output() { return Direction.from3DDataValue(data.get(8)); }
    public FluidStack fluid() { var fluid = BuiltInRegistries.FLUID.byId(data.get(5)); return fluid == null || amount() <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, amount()); }
    @Override public boolean stillValid(Player player) { return player.level().getBlockEntity(pos) instanceof GeneratorBlockEntity
            && (player.level().isClientSide || player.level().getBlockEntity(pos) == generator)
            && player.distanceToSqr(pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5) < 64; }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (id != 0 || generator == null || !stillValid(player)) return false;
        if (player.level().isClientSide) return true;
        boolean changed = dev.oriontech.neoforge.tank.FluidTankItemTransfer.interact(this, player, generator.fuel()); broadcastChanges(); return changed;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !slots.get(index).hasItem()) return ItemStack.EMPTY;
        Slot slot = slots.get(index); ItemStack stack = slot.getItem(), original = stack.copy();
        if (!moveItemStackTo(stack, index < 27 ? 27 : 0, index < 27 ? 36 : 27, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged(); slot.onTake(player, stack); return original;
    }
    @Override public dev.oriontech.neoforge.menu.FluidClearTarget fluidClearTarget(int slot){return slot==0&&generator!=null&&!generator.isRemoved()?dev.oriontech.neoforge.menu.FluidClearTarget.tank(generator,generator.fuel()):null;}
}

