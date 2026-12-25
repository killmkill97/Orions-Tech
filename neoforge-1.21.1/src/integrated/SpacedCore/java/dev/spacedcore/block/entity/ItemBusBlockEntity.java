package dev.spacedcore.block.entity;

import dev.oriontech.neoforge.api.rdu.RduCapabilities;
import dev.oriontech.neoforge.optical.OpticalNetworks;
import net.minecraft.server.level.ServerLevel;
import dev.spacedcore.block.ItemBusBlock;
import dev.spacedcore.block.RoomBridgeBlock;
import dev.spacedcore.menu.ItemBusMenu;
import dev.spacedcore.multiblock.MultiblockPart;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.voltage.NFVoltageTier;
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

public final class ItemBusBlockEntity extends BlockEntity
        implements MultiblockPart, MenuProvider, IMenuProviderExtension, Container {
    private static final String ITEMS_TAG = "Items";
    private static final String SLOT_TAG = "Slot";
    private static final String STACK_TAG = "Stack";

    private final NavigableMap<Integer, ItemStack> items = new TreeMap<>();

    public ItemBusBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.ITEM_BUS_BLOCK_ENTITY.get(), pos, state);
    }

    public static void serverTickBridge(
            Level level,
            BlockPos pos,
            BlockState state,
            ItemBusBlockEntity bus
    ) {
        if (!level.isClientSide && state.getBlock() instanceof RoomBridgeBlock bridge
                && bridge.kind() == RoomBridgeBlock.Kind.ITEM) {
            bus.pushFront(level, state);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        dev.oriontech.neoforge.hatch.HatchAutomation.schedule(this);
        if (isDataHatch() && level instanceof ServerLevel server) OpticalNetworks.changed(server, worldPosition);
    }

    @Override public void setRemoved() {
        if (isDataHatch() && level instanceof ServerLevel server) OpticalNetworks.changed(server, worldPosition);
        super.setRemoved();
    }

    @Override public void setChanged() {
        super.setChanged();
        if (!isRemoved() && isDataHatch() && level instanceof ServerLevel server) OpticalNetworks.wake(server, worldPosition);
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

    public boolean isDataHatch() {
        return role() == PartRole.DATA_INPUT;
    }

    @Override
    public boolean isAvailableForMultiblock() {
        return isDataHatch();
    }

    @Override
    public int getMaxStackSize() {
        return isDataHatch() ? 1 : Container.super.getMaxStackSize();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return isValidSlot(slot) && (!isDataHatch() || RduCapabilities.isMedium(stack));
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
        if (!isValidSlot(slot) || (!stack.isEmpty() && !canPlaceItem(slot, stack))) {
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
        if (stack.isEmpty() || !canPlaceItem(0, stack)) {
            return -1;
        }

        for (Map.Entry<Integer, ItemStack> entry : this.items.entrySet()) {
            ItemStack existing = entry.getValue();
            if (ItemStack.isSameItemSameComponents(existing, stack)
                    && existing.getCount() < Math.min(existing.getMaxStackSize(), this.getMaxStackSize())) {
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

    /** Inserts as much as possible and returns the remainder. */
    public ItemStack insertFromController(ItemStack stack) {
        ItemStack remainder = stack.copy();
        while (!remainder.isEmpty()) {
            int slot = this.findInsertSlot(remainder);
            if (slot < 0) {
                break;
            }
            ItemStack existing = this.getItem(slot);
            int limit = Math.min(remainder.getMaxStackSize(), this.getMaxStackSize());
            int space = limit - (existing.isEmpty() ? 0 : existing.getCount());
            int moved = Math.min(space, remainder.getCount());
            if (moved <= 0) {
                break;
            }
            if (existing.isEmpty()) {
                this.setItem(slot, remainder.copyWithCount(moved));
            } else {
                existing.grow(moved);
                this.setChanged();
            }
            remainder.shrink(moved);
        }
        return remainder;
    }

    public IItemHandler getItemHandler(@Nullable Direction side) {
        return new SidedItemHandler(side);
    }

    private void pushFront(Level level, BlockState state) {
        Direction front = RoomBridgeBlock.front(state);
        IItemHandler target = level.getCapability(
                Capabilities.ItemHandler.BLOCK,
                this.worldPosition.relative(front),
                front.getOpposite()
        );
        if (target == null) {
            return;
        }
        for (int sourceSlot = 0; sourceSlot < this.getContainerSize(); sourceSlot++) {
            ItemStack stored = this.getItem(sourceSlot);
            if (stored.isEmpty()) {
                continue;
            }
            ItemStack remainder = stored.copy();
            for (int targetSlot = 0; targetSlot < target.getSlots() && !remainder.isEmpty(); targetSlot++) {
                remainder = target.insertItem(targetSlot, remainder, false);
            }
            int moved = stored.getCount() - remainder.getCount();
            if (moved > 0) {
                this.removeItem(sourceSlot, moved);
            }
        }
    }

    private boolean isValidSlot(int slot) {
        return slot >= 0 && slot < this.getContainerSize();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items.clear();

        ListTag list = tag.getList(ITEMS_TAG, Tag.TAG_COMPOUND);
        int firstValid = Integer.MAX_VALUE;
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            int slot = entry.getInt(SLOT_TAG);
            if (isDataHatch()) {
                // Legacy hatches used a 4x4 grid. Keep the first compatible device in slot order.
                if (slot < 0 || slot >= 16 || slot >= firstValid) continue;
                var stack = ItemStack.parseOptional(registries, entry.getCompound(STACK_TAG));
                if (canPlaceItem(0, stack)) {
                    items.put(0, stack.copyWithCount(1));
                    firstValid = slot;
                }
                continue;
            }
            if (!this.isValidSlot(slot)) {
                continue;
            }

            ItemStack.parse(registries, entry.getCompound(STACK_TAG)).ifPresent(stack -> {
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
            itemTag.put(STACK_TAG, stack.save(registries, new CompoundTag()));
            list.add(itemTag);
        }
        tag.put(ITEMS_TAG, list);
    }

    private final class SidedItemHandler implements IItemHandler {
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
            return ItemBusBlockEntity.this.getItem(slot).copy();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !isItemValid(slot, stack)) {
                return stack;
            }
            ItemStack existing = ItemBusBlockEntity.this.getItem(slot);
            if (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) {
                return stack;
            }
            int limit = Math.min(stack.getMaxStackSize(), ItemBusBlockEntity.this.getMaxStackSize());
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
            int extracted = Math.min(amount, existing.getCount());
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
            return canInsert() && !stack.isEmpty() && canPlaceItem(slot, stack);
        }

        private boolean canInsert() {
            BlockState state = ItemBusBlockEntity.this.getBlockState();
            if (state.getBlock() instanceof RoomBridgeBlock) {
                return this.side == null || this.side != RoomBridgeBlock.front(state);
            }
            return ItemBusBlockEntity.this.role() != PartRole.ITEM_OUTPUT;
        }

        private boolean canExtract() {
            BlockState state = ItemBusBlockEntity.this.getBlockState();
            if (state.getBlock() instanceof RoomBridgeBlock) {
                return this.side == null || this.side == RoomBridgeBlock.front(state);
            }
            return isDataHatch() || ItemBusBlockEntity.this.role() == PartRole.ITEM_OUTPUT;
        }
    }
}
