package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
import dev.oriontech.neoforge.registry.ModLargeChemicalReactor;
import dev.oriontech.neoforge.registry.ModVacuumCooler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** Status and overclock controls for the precision engraver and vacuum cooler. */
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
        data = controller != null && !inventory.player.level().isClientSide ? new ContainerData() {
            private long cachedTick = Long.MIN_VALUE;
            private int[] values = new int[10];

            private void update() {
                if (cachedTick == controller.getLevel().getGameTime()) return;
                cachedTick = controller.getLevel().getGameTime();
                values = RecipeMultiblockOverclockRuntime.view(controller);
            }

            @Override public int get(int index) { update(); return values[index]; }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 10; }
        } : new SimpleContainerData(10);
        addDataSlots(data);
    }

    public int value(int index) { return data.get(index); }
    public boolean vacuumCooler() { return ModVacuumCooler.ID.equals(machine); }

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
        return RecipeMultiblockOverclockRuntime.select(controller, tier);
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
