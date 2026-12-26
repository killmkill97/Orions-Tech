package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
import dev.oriontech.neoforge.registry.ModLargeChemicalReactor;
import dev.oriontech.neoforge.registry.ModMetalForming;
import dev.oriontech.neoforge.registry.ModVacuumCooler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** Status and overclock controls for recipe multiblocks. */
public final class RecipeMultiblockMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final net.minecraft.resources.ResourceLocation machine;
    private final ApiMachineControllerBlockEntity controller;
    private final ContainerData data;

    public RecipeMultiblockMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readBlockPos(), buffer.readResourceLocation());
    }

    public RecipeMultiblockMenu(int id, Inventory inventory, BlockPos pos, net.minecraft.resources.ResourceLocation machine) {
        super(ModMenus.RECIPE_MULTIBLOCK.get(), id);
        this.pos = pos;
        this.machine = machine;
        controller = inventory.player.level().getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity c ? c : null;
        int dataCount = parallelMachine() ? 25 : vacuumCooler() ? 14 : 10;
        data = controller != null && !inventory.player.level().isClientSide ? new ContainerData() {
            private long cachedTick = Long.MIN_VALUE;
            private int[] values;

            private void update() {
                if (cachedTick == controller.getLevel().getGameTime()) return;
                cachedTick = controller.getLevel().getGameTime();
                values = RecipeMultiblockOverclockRuntime.view(controller);
            }

            @Override public int get(int index) { update(); return values[index]; }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return dataCount; }
        } : new SimpleContainerData(dataCount);
        addDataSlots(data);
    }

    public int value(int index) { return data.get(index); }
    public boolean vacuumCooler() { return ModVacuumCooler.ID.equals(machine); }
    public int coolerOutputItem() { return (value(10) & 0xFFFF) | (value(11) << 16); }
    public int coolerOutputFluid() { return (value(12) & 0xFFFF) | (value(13) << 16); }

    public static final int MODE_BUTTON = 10;
    public boolean parallelMachine() { return RecipeMultiblockOverclockRuntime.supportsParallel(machine); }
    public boolean metalForming() { return ModMetalForming.ID.equals(machine); }
    public boolean chemicalReactor() { return ModLargeChemicalReactor.ID.equals(machine); }

    @Override
    public boolean stillValid(Player player) {
        if (controller == null || controller.isRemoved() || player.level().getBlockEntity(pos) != controller) return false;
        return machine.equals(controller.targetDefinitionId())
                && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) < 64;
    }

    @Override
    public boolean clickMenuButton(Player player, int tier) {
        if (player.containerMenu != this || !stillValid(player)) return false;
        if (metalForming() && tier >= MODE_BUTTON) {
            int mode = tier - MODE_BUTTON;
            return controller.isFormed() && mode < MetalForming.MODES.size()
                    && controller.setVariable(MetalForming.MODE, mode);
        }
        return RecipeMultiblockOverclockRuntime.select(controller, tier);
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
