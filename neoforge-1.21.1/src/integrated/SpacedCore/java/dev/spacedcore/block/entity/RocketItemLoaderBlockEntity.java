package dev.spacedcore.block.entity;

import dev.spacedcore.block.RocketLoaderBlock;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.rocket.RocketItemLoaderMenu;
import dev.spacedcore.rocket.RocketStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

public final class RocketItemLoaderBlockEntity extends BlockEntity implements Container, MenuProvider, IMenuProviderExtension {
    public static final int SLOT_COUNT = 4;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private final IItemHandler itemHandler = new LoaderItemHandler();
    private boolean transferring;

    public RocketItemLoaderBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.ROCKET_ITEM_LOADER_BLOCK_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RocketItemLoaderBlockEntity loader) {
        loader.transferItems();
    }

    public IItemHandler itemHandler(@Nullable Direction side) {
        return itemHandler;
    }

    @Nullable
    public RocketEntity dockedRocket() {
        if (!(level instanceof ServerLevel server)) return null;
        return RocketStructure.findDockedRocket(server, worldPosition);
    }

    public boolean hasTargetRocket() {
        return dockedRocket() != null;
    }

    public int cargoSlotCount() {
        return SLOT_COUNT;
    }

    public boolean loading() {
        return RocketLoaderBlock.isLoading(getBlockState());
    }

    public boolean toggleLoadingMode() {
        if (level == null || level.isClientSide) return false;
        level.setBlock(worldPosition, RocketLoaderBlock.toggleMode(getBlockState()), Block.UPDATE_ALL);
        setChanged();
        return true;
    }

    public boolean stillValid(Player player) {
        return !isRemoved()
                && level != null
                && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getCenter()) <= 64.0D;
    }

    /** Moves staged input into the docked rocket, or stages cargo pulled from it for output. */
    public void transferItems() {
        if (level == null || level.isClientSide || transferring) return;
        RocketEntity rocket = dockedRocket();
        if (rocket == null) return;

        transferring = true;
        try {
            if (loading()) transferInput(rocket);
            else transferOutput(rocket);
        } finally {
            transferring = false;
        }
    }

    private void transferInput(RocketEntity rocket) {
        IItemHandler rocketHandler = rocket.cargoItemHandler(true);
        boolean changed = false;
        for (int localSlot = 0; localSlot < SLOT_COUNT; localSlot++) {
            ItemStack remaining = items.get(localSlot);
            if (remaining.isEmpty()) continue;
            for (int rocketSlot = 0; rocketSlot < rocketHandler.getSlots() && !remaining.isEmpty(); rocketSlot++) {
                remaining = rocketHandler.insertItem(rocketSlot, remaining, false);
            }
            if (!ItemStack.matches(items.get(localSlot), remaining)) {
                items.set(localSlot, remaining.isEmpty() ? ItemStack.EMPTY : remaining.copy());
                changed = true;
            }
        }
        if (changed) super.setChanged();
    }

    private void transferOutput(RocketEntity rocket) {
        IItemHandler rocketHandler = rocket.cargoItemHandler(false);
        boolean changed = false;
        for (int rocketSlot = 0; rocketSlot < rocketHandler.getSlots(); rocketSlot++) {
            ItemStack available = rocketHandler.extractItem(rocketSlot, Integer.MAX_VALUE, true);
            if (available.isEmpty()) continue;
            int localSlot = outputSlotFor(available);
            if (localSlot < 0) continue;
            ItemStack staged = items.get(localSlot);
            int limit = Math.min(getMaxStackSize(), staged.isEmpty() ? available.getMaxStackSize() : staged.getMaxStackSize());
            int space = limit - (staged.isEmpty() ? 0 : staged.getCount());
            int amount = Math.min(space, available.getCount());
            if (amount <= 0) continue;
            ItemStack extracted = rocketHandler.extractItem(rocketSlot, amount, false);
            if (extracted.isEmpty()) continue;
            if (staged.isEmpty()) items.set(localSlot, extracted.copy());
            else staged.grow(extracted.getCount());
            changed = true;
        }
        if (changed) super.setChanged();
    }

    private int outputSlotFor(ItemStack stack) {
        int emptySlot = -1;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            ItemStack staged = items.get(slot);
            if (!staged.isEmpty()) {
                if (ItemStack.isSameItemSameComponents(staged, stack)
                        && staged.getCount() < Math.min(getMaxStackSize(), staged.getMaxStackSize())) return slot;
            } else if (emptySlot < 0) {
                emptySlot = slot;
            }
        }
        return emptySlot;
    }

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) if (!stack.isEmpty()) return false;
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? items.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (loading() || slot < 0 || slot >= SLOT_COUNT || amount <= 0) return ItemStack.EMPTY;
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (loading() || slot < 0 || slot >= SLOT_COUNT) return ItemStack.EMPTY;
        return items.set(slot, ItemStack.EMPTY);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (!loading() || !hasTargetRocket() || slot < 0 || slot >= SLOT_COUNT) return;
        items.set(slot, stack.isEmpty()
                ? ItemStack.EMPTY
                : stack.copyWithCount(Math.min(stack.getCount(), getMaxStackSize())));
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return loading() && hasTargetRocket() && slot >= 0 && slot < SLOT_COUNT && !stack.isEmpty();
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    @Override
    public void setChanged() {
        super.setChanged();
        transferItems();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        if (tag.contains("Items", Tag.TAG_LIST)) ContainerHelper.loadAllItems(tag, items, registries);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.spaced_core.rocket_item_loader");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new RocketItemLoaderMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(worldPosition);
        buffer.writeVarInt(SLOT_COUNT);
        buffer.writeBoolean(loading());
        buffer.writeBoolean(hasTargetRocket());
    }

    private final class LoaderItemHandler implements IItemHandler {
        @Override
        public int getSlots() {
            return SLOT_COUNT;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return getItem(slot).copy();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!loading() || stack.isEmpty() || slot < 0 || slot >= SLOT_COUNT || !hasTargetRocket()) return stack;
            RocketEntity rocket = dockedRocket();
            if (rocket == null) return stack;
            IItemHandler rocketHandler = rocket.cargoItemHandler(true);
            ItemStack remaining = stack;
            for (int rocketSlot = 0; rocketSlot < rocketHandler.getSlots() && !remaining.isEmpty(); rocketSlot++) {
                remaining = rocketHandler.insertItem(rocketSlot, remaining, simulate);
            }
            return remaining;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (loading() || slot < 0 || slot >= SLOT_COUNT || amount <= 0) return ItemStack.EMPTY;
            ItemStack existing = items.get(slot);
            if (existing.isEmpty()) return ItemStack.EMPTY;
            int extracted = Math.min(amount, existing.getCount());
            return simulate ? existing.copyWithCount(extracted) : removeItem(slot, extracted);
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= 0 && slot < SLOT_COUNT ? getMaxStackSize() : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return loading() && hasTargetRocket() && slot >= 0 && slot < SLOT_COUNT && !stack.isEmpty();
        }
    }
}
