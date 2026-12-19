package dev.spacedcore.block.entity;

import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;

public final class GuidanceComputerBlockEntity extends BlockEntity implements Container {
    public static final int SLOT_COUNT = 1;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private final IItemHandler itemHandler = new InvWrapper(this);

    public GuidanceComputerBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.GUIDANCE_COMPUTER_BLOCK_ENTITY.get(), pos, state);
    }

    public IItemHandler itemHandler(@Nullable Direction side) {
        return itemHandler;
    }

    public static ItemStack readLinker(CompoundTag tag, HolderLookup.Provider registries) {
        NonNullList<ItemStack> loaded = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        if (tag.contains("Items", Tag.TAG_LIST)) ContainerHelper.loadAllItems(tag, loaded, registries);
        return loaded.get(0);
    }

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        return items.get(0).isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot == 0 ? items.get(0) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot != 0 || amount <= 0) return ItemStack.EMPTY;
        ItemStack removed = ContainerHelper.removeItem(items, 0, amount);
        if (!removed.isEmpty()) setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return slot == 0 ? items.set(0, ItemStack.EMPTY) : ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot != 0 || (!stack.isEmpty() && !(stack.getItem() instanceof RocketLinkerItem))) return;
        items.set(0, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == 0 && stack.getItem() instanceof RocketLinkerItem;
    }

    @Override
    public boolean stillValid(net.minecraft.world.entity.player.Player player) {
        return level != null
                && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getCenter()) <= 64.0D;
    }

    @Override
    public void clearContent() {
        items.set(0, ItemStack.EMPTY);
        setChanged();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        if (tag.contains("Items", Tag.TAG_LIST)) ContainerHelper.loadAllItems(tag, items, registries);
        if (!items.get(0).isEmpty() && !(items.get(0).getItem() instanceof RocketLinkerItem)) {
            items.set(0, ItemStack.EMPTY);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
    }
}
