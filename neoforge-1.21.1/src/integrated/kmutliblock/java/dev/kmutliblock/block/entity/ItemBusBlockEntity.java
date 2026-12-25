package dev.kmutliblock.block.entity;

import dev.kmutliblock.block.ItemBusBlock;
import dev.kmutliblock.menu.ItemBusMenu;
import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

public final class ItemBusBlockEntity extends CasingCamouflagedHatchBlockEntity
        implements MultiblockPart, MenuProvider, IMenuProviderExtension, Container {
    private static final String ITEMS_TAG = "Items";
    private static final String SLOT_TAG = "Slot";
    private static final String STACK_TAG = "Stack";
    private static final String COUNT_TAG = "StoredCount";

    private final NavigableMap<Integer, ItemStack> items = new TreeMap<>();

    public ItemBusBlockEntity(BlockPos pos, BlockState state) {
        super(ApiContent.ITEM_BUS_BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        dev.oriontech.neoforge.hatch.HatchAutomation.schedule(this);
    }

    @Override
    public Component getDisplayName() {
        return this.getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ItemBusMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(this.getContainerSize());
        buffer.writeVarInt(this.gridSideLength());
        buffer.writeVarInt(this.bulkCapacity());
    }

    @Override
    public PartRole role() {
        return this.getBlockState().getBlock() instanceof ItemBusBlock block
                ? block.role()
                : PartRole.ITEM_INPUT;
    }

    @Override
    public NFVoltageTier tier() {
        return this.getBlockState().getBlock() instanceof ItemBusBlock block
                ? block.tier()
                : NFVoltageTier.LV;
    }

    public int gridSideLength() {
        return this.getBlockState().getBlock() instanceof ItemBusBlock block
                ? block.gridSideLength()
                : 2;
    }

    @Override
    public BlockPos partPos() {
        return this.worldPosition;
    }

    @Override
    public int getContainerSize() {
        long slots = this.getBlockState().getBlock() instanceof ItemBusBlock block
                ? block.virtualSlotCount()
                : 4L;
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, slots));
    }

    @Override
    public boolean isEmpty() {
        return this.items.isEmpty();
    }

    public int bulkCapacity() {
        return this.getBlockState().getBlock() instanceof ItemBusBlock block ? block.bulkCapacity() : 0;
    }

    @Override
    public int getMaxStackSize() {
        int capacity = this.bulkCapacity();
        return capacity > 0 ? capacity : Container.super.getMaxStackSize();
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        int capacity = this.bulkCapacity();
        return capacity > 0 ? capacity : Container.super.getMaxStackSize(stack);
    }

    @Override
    public ItemStack getItem(int slot) {
        if (!this.isValidSlot(slot)) {
            return ItemStack.EMPTY;
        }
        return this.items.getOrDefault(slot, ItemStack.EMPTY);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (!this.isValidSlot(slot) || amount <= 0) {
            return ItemStack.EMPTY;
        }

        ItemStack existing = this.items.get(slot);
        if (existing == null || existing.isEmpty()) {
            return ItemStack.EMPTY;
        }

        ItemStack removed = existing.split(amount);
        if (existing.isEmpty()) {
            this.items.remove(slot);
        }
        if (!removed.isEmpty()) {
            this.setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (!this.isValidSlot(slot)) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = this.items.remove(slot);
        return removed == null ? ItemStack.EMPTY : removed;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (!this.isValidSlot(slot)) {
            return;
        }

        if (stack.isEmpty()) {
            this.items.remove(slot);
        } else {
            if (stack.getCount() > this.getMaxStackSize()) {
                stack.setCount(this.getMaxStackSize());
            }
            this.items.put(slot, stack);
        }
        this.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return this.level != null
                && this.level.getBlockEntity(this.worldPosition) == this
                && player.distanceToSqr(
                this.worldPosition.getX() + 0.5D,
                this.worldPosition.getY() + 0.5D,
                this.worldPosition.getZ() + 0.5D
        ) <= 64.0D;
    }

    @Override
    public void clearContent() {
        this.items.clear();
        this.setChanged();
    }

    public Iterable<Map.Entry<Integer, ItemStack>> storedItems() {
        return Collections.unmodifiableMap(this.items).entrySet();
    }

    public int findInsertSlot(ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }

        for (Map.Entry<Integer, ItemStack> entry : this.items.entrySet()) {
            ItemStack existing = entry.getValue();
            if (ItemStack.isSameItemSameComponents(existing, stack)
                    && existing.getCount() < this.getMaxStackSize(existing)) {
                return entry.getKey();
            }
        }

        int maxSlots = this.getContainerSize();
        for (int slot = 0; slot < maxSlots; slot++) {
            if (!this.items.containsKey(slot)) {
                return slot;
            }
        }
        return -1;
    }

    /** Sparse-map extraction used by multiblock controllers without scanning billions of virtual slots. */
    public int extractMatching(net.minecraft.world.item.Item item, int requested, boolean simulate) {
        if (item == null || requested <= 0) {
            return 0;
        }
        int remaining = requested;
        java.util.List<Integer> slots = this.items.entrySet().stream()
                .filter(entry -> entry.getValue().is(item))
                .map(Map.Entry::getKey)
                .toList();
        for (int slot : slots) {
            ItemStack stack = this.items.get(slot);
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            int moved = Math.min(remaining, stack.getCount());
            remaining -= moved;
            if (!simulate) {
                this.removeItem(slot, moved);
            }
            if (remaining <= 0) {
                break;
            }
        }
        return requested - remaining;
    }

    /** Inserts in one selected slot without modifying the offered stack. */
    public int insertIntoSlot(int slot, ItemStack offered, int amount) {
        if (amount <= 0 || offered.isEmpty() || !this.isValidSlot(slot) || !this.canPlaceItem(slot, offered)) return 0;
        ItemStack existing = this.getItem(slot);
        if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, offered)) return 0;
        int moved = Math.min(Math.min(amount, offered.getCount()), this.getMaxStackSize(offered) - existing.getCount());
        if (moved <= 0) return 0;
        if (existing.isEmpty()) {
            this.setItem(slot, offered.copyWithCount(moved));
        } else {
            existing.grow(moved);
            this.setChanged();
        }
        return moved;
    }

    /** Inserts as much as possible and returns the remainder. */
    public ItemStack insertFromController(ItemStack stack) {
        ItemStack remainder = stack.copy();
        while (!remainder.isEmpty()) {
            int slot = this.findInsertSlot(remainder);
            if (slot < 0) {
                break;
            }
            int moved = this.insertIntoSlot(slot, remainder, remainder.getCount());
            if (moved <= 0) {
                break;
            }
            remainder.shrink(moved);
        }
        return remainder;
    }

    public IItemHandler getItemHandler(@Nullable Direction side) {
        return new SidedItemHandler(side);
    }

    private boolean isValidSlot(int slot) {
        return slot >= 0 && slot < this.getContainerSize();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items.clear();

        ListTag list = tag.getList(ITEMS_TAG, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            int slot = entry.getInt(SLOT_TAG);
            if (!this.isValidSlot(slot)) {
                continue;
            }

            ItemStack.parse(registries, entry.getCompound(STACK_TAG)).ifPresent(stack -> {
                if (this.bulkCapacity() > 0 && entry.contains(COUNT_TAG, Tag.TAG_INT)) {
                    stack.setCount(Math.clamp(entry.getInt(COUNT_TAG), 0, this.bulkCapacity()));
                }
                if (!stack.isEmpty()) {
                    this.items.put(slot, stack);
                }
            });
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (Map.Entry<Integer, ItemStack> entry : this.items.entrySet()) {
            ItemStack stack = entry.getValue();
            if (stack.isEmpty() || !this.isValidSlot(entry.getKey())) {
                continue;
            }

            CompoundTag itemTag = new CompoundTag();
            itemTag.putInt(SLOT_TAG, entry.getKey());
            // Vanilla ItemStack codecs limit the count. Keep components on one item and persist the total separately.
            if (this.bulkCapacity() > 0) {
                itemTag.put(STACK_TAG, stack.copyWithCount(1).save(registries, new CompoundTag()));
                itemTag.putInt(COUNT_TAG, stack.getCount());
            } else {
                itemTag.put(STACK_TAG, stack.save(registries, new CompoundTag()));
            }
            list.add(itemTag);
        }
        tag.put(ITEMS_TAG, list);
    }

    private final class SidedItemHandler implements dev.oriontech.neoforge.itempipe.StockCount {
        @Override public long storedCount(int slot) {
            return ItemBusBlockEntity.this.isValidSlot(slot) ? ItemBusBlockEntity.this.getItem(slot).getCount() : 0;
        }
        @Nullable
        private final Direction side;

        private SidedItemHandler(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int getSlots() {
            return ItemBusBlockEntity.this.getContainerSize();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStack stack = ItemBusBlockEntity.this.getItem(slot);
            return stack.copyWithCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !this.canInsert() || !ItemBusBlockEntity.this.isValidSlot(slot)) {
                return stack;
            }
            ItemStack existing = ItemBusBlockEntity.this.getItem(slot);
            if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
                return stack;
            }
            int limit = ItemBusBlockEntity.this.getMaxStackSize(stack);
            int space = limit - (existing.isEmpty() ? 0 : existing.getCount());
            int inserted = Math.min(space, stack.getCount());
            if (inserted <= 0) {
                return stack;
            }
            if (!simulate) {
                if (existing.isEmpty()) {
                    ItemBusBlockEntity.this.setItem(slot, stack.copyWithCount(inserted));
                } else {
                    existing.grow(inserted);
                    ItemBusBlockEntity.this.setChanged();
                }
            }
            return inserted == stack.getCount()
                    ? ItemStack.EMPTY
                    : stack.copyWithCount(stack.getCount() - inserted);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || !this.canExtract() || !ItemBusBlockEntity.this.isValidSlot(slot)) {
                return ItemStack.EMPTY;
            }
            ItemStack existing = ItemBusBlockEntity.this.getItem(slot);
            if (existing.isEmpty()) {
                return ItemStack.EMPTY;
            }
            int extracted = Math.min(Math.min(amount, existing.getCount()), existing.getMaxStackSize());
            if (simulate) {
                return existing.copyWithCount(extracted);
            }
            return ItemBusBlockEntity.this.removeItem(slot, extracted);
        }

        @Override
        public int getSlotLimit(int slot) {
            return ItemBusBlockEntity.this.getMaxStackSize();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return this.canInsert() && ItemBusBlockEntity.this.isValidSlot(slot) && !stack.isEmpty();
        }

        private boolean canInsert() {
            BlockState state = ItemBusBlockEntity.this.getBlockState();
            return ItemBusBlockEntity.this.role() != PartRole.ITEM_OUTPUT;
        }

        private boolean canExtract() {
            BlockState state = ItemBusBlockEntity.this.getBlockState();
            return ItemBusBlockEntity.this.role() == PartRole.ITEM_OUTPUT;
        }
    }
}
