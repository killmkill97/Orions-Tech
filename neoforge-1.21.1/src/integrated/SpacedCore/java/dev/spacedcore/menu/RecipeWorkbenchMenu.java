package dev.spacedcore.menu;

import dev.spacedcore.block.entity.RecipeWorkbenchBlockEntity;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Vanilla crafting-table layout with a configurable output slot and no recipe execution. */
public final class RecipeWorkbenchMenu extends AbstractContainerMenu {
    private static final int GRID_SLOTS = 9;
    private static final int OUTPUT_SLOT = 9;
    private static final int WORKBENCH_SLOTS = GRID_SLOTS + 1;
    private final Container grid;
    @Nullable
    private final RecipeWorkbenchBlockEntity workbench;

    public RecipeWorkbenchMenu(int containerId, Inventory inventory, @Nullable RecipeWorkbenchBlockEntity workbench) {
        super(NFContent.RECIPE_WORKBENCH_MENU.get(), containerId);
        this.workbench = workbench;
        this.grid = workbench == null ? new SimpleContainer(WORKBENCH_SLOTS) : workbench;
        checkContainerSize(grid, WORKBENCH_SLOTS);
        grid.startOpen(inventory.player);

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                addSlot(new Slot(grid, column + row * 3, 30 + column * 18, 17 + row * 18));
            }
        }
        addSlot(new Slot(grid, OUTPUT_SLOT, 124, 35));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        }
    }

    public RecipeWorkbenchMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, findWorkbench(inventory, buffer.readBlockPos()));
    }

    @Nullable
    private static RecipeWorkbenchBlockEntity findWorkbench(Inventory inventory, BlockPos pos) {
        return inventory.player.level().getBlockEntity(pos) instanceof RecipeWorkbenchBlockEntity workbench
                ? workbench
                : null;
    }

    @Override
    public boolean stillValid(Player player) {
        return workbench == null ? player.level().isClientSide : workbench.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem().copy();
        ItemStack moving = slot.getItem();
        if (index < WORKBENCH_SLOTS) {
            if (!moveItemStackTo(moving, WORKBENCH_SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (!moveItemStackTo(moving, 0, GRID_SLOTS, false)) return ItemStack.EMPTY;
        }
        if (moving.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        grid.stopOpen(player);
    }
}
