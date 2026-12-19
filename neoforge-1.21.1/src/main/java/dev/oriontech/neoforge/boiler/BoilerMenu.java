package dev.oriontech.neoforge.boiler;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class BoilerMenu extends AbstractContainerMenu implements dev.oriontech.neoforge.menu.FluidClearTarget.Menu {
    private final BlockPos pos;
    private final BoilerBlockEntity boiler;
    private final ContainerData data;
    public BoilerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) { this(id, inventory, buffer.readBlockPos()); }
    public BoilerMenu(int id, Inventory inventory, BlockPos pos) {
        super(ModMenus.BOILER.get(), id); this.pos = pos;
        boiler = inventory.player.level().getBlockEntity(pos) instanceof BoilerBlockEntity be ? be : null;
        var storage = boiler == null ? new SimpleContainer(2) : boiler;
        addSlot(new Slot(storage, 0, 24, 43) {
            @Override public boolean mayPlace(ItemStack stack) { return BoilerBlockEntity.fuelTime(stack) > 0; }
        });
        addSlot(new Slot(storage, 1, 136, 43) { @Override public boolean mayPlace(ItemStack stack) { return false; } });
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 84 + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        data = inventory.player.level().isClientSide || boiler == null ? new SimpleContainerData(8) : new ContainerData() {
            @Override public int get(int index) {
                var cycle = boiler.cycle();
                return switch (index) {
                    case 7 -> cycle.rate();
                    case 6 -> dev.oriontech.neoforge.tool.MachineWorkControl.paused(boiler) ? 1 : 0;
                    case 0 -> cycle.heat(); case 1 -> cycle.water(); case 2 -> cycle.steam();
                    case 3 -> cycle.burnTotal() <= 0 ? 0 : (int) (1000L * cycle.burnRemaining() / cycle.burnTotal());
                    case 4 -> cycle.burning() ? 1 : 0; case 5 -> cycle.boiling() ? 1 : 0; default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 8; }
        };
        addDataSlots(data);
    }
    public int heat() { return data.get(0) & 0xFFFF; }
    public int water() { return data.get(1) & 0xFFFF; }
    public int steam() { return data.get(2) & 0xFFFF; }
    public int fuelFraction() { return Math.clamp(data.get(3), 0, 1000); }
    public boolean burning() { return data.get(4) != 0; }
    public boolean boiling() { return data.get(5) != 0; }
    public boolean paused(){return data.get(6)!=0;}
    public int productionRate(){return data.get(7)>0?data.get(7):BoilerCycle.RATE;}
    @Override public boolean stillValid(Player player) {
        return player.level().getBlockEntity(pos) instanceof BoilerBlockEntity
                && (player.level().isClientSide || player.level().getBlockEntity(pos) == boiler)
                && player.distanceToSqr(pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5) < 64;
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (boiler == null || !stillValid(player)) return false;
        if (id == 0 || id == 1) {
            if (player.level().isClientSide) return true;
            boolean changed = dev.oriontech.neoforge.tank.FluidTankItemTransfer.interact(this, player,
                    id == 0 ? boiler.waterContainer() : boiler.steamContainer());
            broadcastChanges(); return changed;
        }
        return false;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index < 2) {
            if (!moveItemStackTo(stack, 2, 38, true)) return ItemStack.EMPTY;
        } else if (BoilerBlockEntity.fuelTime(stack) > 0) {
            if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        } else if (index < 29) {
            if (!moveItemStackTo(stack, 29, 38, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 2, 29, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player, stack); return original;
    }
    @Override public dev.oriontech.neoforge.menu.FluidClearTarget fluidClearTarget(int slot){
        if(boiler==null||boiler.isRemoved()||slot<0||slot>1)return null;
        return new dev.oriontech.neoforge.menu.FluidClearTarget(boiler,()->new net.neoforged.neoforge.fluids.FluidStack(slot==0?net.minecraft.world.level.material.Fluids.WATER:dev.oriontech.neoforge.registry.ModFluids.STEAM.get(),slot==0?boiler.cycle().water():boiler.cycle().steam()),()->{if(slot==0)boiler.cycle().drainWater(Integer.MAX_VALUE,true);else boiler.cycle().drainSteam(Integer.MAX_VALUE,true);boiler.setChanged();},slot==0?boiler.waterContainer():boiler.steamContainer());
    }
}

