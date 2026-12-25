package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.filter.SlotFilters;
import dev.oriontech.neoforge.filter.SlotRule;
import dev.oriontech.neoforge.registry.ModSuperStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

public final class SuperChestBlockEntity extends SuperStorageEntity implements MenuProvider {
    private final SuperStorageTier tier;
    private ItemStack item = ItemStack.EMPTY;
    private int count;
    private boolean voidMode;
    private final IItemHandler handler = new dev.oriontech.neoforge.itempipe.StockCount() {
        @Override public long storedCount(int slot) { return slot==0 ? count : 0; }
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int slot) {
            if (slot != 0 || count <= 0 || item.isEmpty()) return ItemStack.EMPTY;
            // NeoForge allows bulk counts on inspection. Only extraction is stack-limited.
            return item.copyWithCount(count);
        }
        @Override public ItemStack insertItem(int slot, ItemStack offered, boolean simulate) {
            if (slot != 0 || offered.isEmpty()) return offered;
            // Voided overflow counts as accepted even when no storage space remains.
            int accepted = (int)insertAmount(offered, offered.getCount(), simulate);
            if (accepted == 0) return offered;
            if (accepted == offered.getCount()) return ItemStack.EMPTY;
            return offered.copyWithCount(offered.getCount() - accepted);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != 0 || amount <= 0 || count <= 0 || item.isEmpty()) return ItemStack.EMPTY;
            int extracted = Math.min(Math.min(amount, count), item.getMaxStackSize());
            ItemStack result = item.copyWithCount(extracted);
            if (!simulate) {
                count -= extracted;
                if (count == 0) item = ItemStack.EMPTY;
                contentsChanged();
            }
            return result;
        }
        @Override public int getSlotLimit(int slot) { return slot == 0 ? capacity() : 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && accepts(stack);
        }
    };

    public SuperChestBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.tier = state.getBlock() instanceof SuperChestBlock block ? block.tier() : SuperStorageTier.LV;
    }

    public int capacity() { return tier.itemCapacity(); }
    public int storedCount() { return count; }
    public boolean voidMode() { return voidMode; }
    public void setVoidMode(boolean enabled) {
        if (voidMode == enabled) return;
        voidMode = enabled;
        contentsChanged();
    }
    public ItemStack storedItem() { return count > 0 ? item.copyWithCount(1) : ItemStack.EMPTY; }
    public IItemHandler handler() { return handler; }

    boolean matchesFilter(ItemStack stack) { return SlotFilters.allows(this, 0, stack); }

    private boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && (count < capacity() || voidMode)
                && (count == 0 || ItemStack.isSameItemSameComponents(item, stack)) && matchesFilter(stack);
    }

    public long insertAmount(ItemStack key, long amount, boolean simulate) {
        if (amount <= 0 || !accepts(key)) return 0;
        long inserted = Math.min(amount, (long)capacity() - count);
        if (!simulate && inserted > 0) {
            if (count == 0) item = key.copyWithCount(1);
            count += (int)inserted;
            contentsChanged();
        }
        return voidMode ? amount : inserted;
    }

    public long extractAmount(ItemStack key, long amount, boolean simulate) {
        if (key.isEmpty() || amount <= 0 || count <= 0 || !ItemStack.isSameItemSameComponents(item, key)) return 0;
        long extracted = Math.min(amount, count);
        if (!simulate && extracted > 0) {
            count -= (int)extracted;
            if (count == 0) item = ItemStack.EMPTY;
            contentsChanged();
        }
        return extracted;
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        voidMode = input.getOrDefault(ModSuperStorage.CHEST_VOID_MODE.get(), false);
        CustomData encoded = input.get(ModSuperStorage.CHEST_CONTENT.get());
        if (encoded == null || level == null) return;
        CompoundTag contents = encoded.copyTag();
        if (!level.isClientSide && contents.contains("Filter")) {
            var filter = SlotRule.load(contents.getCompound("Filter"), level.registryAccess());
            if (filter.mode() != 0) SlotFilters.set(this, 0, filter);
        }
        if (!contents.contains("Key")) return;
        try {
            ItemStack parsed = ItemStack.parse(level.registryAccess(), contents.getCompound("Key")).orElse(ItemStack.EMPTY);
            int parsedCount = contents.getInt("Count");
            if (!parsed.isEmpty() && parsedCount > 0) {
                item = parsed.copyWithCount(1);
                count = Math.min(parsedCount, capacity());
            }
        } catch (RuntimeException ignored) {
            item = ItemStack.EMPTY;
            count = 0;
        }
    }

    // A filtered, empty chest retains its rule. Plain empty chests have no extra component.
    CustomData storedContents() {
        if (level == null) return CustomData.EMPTY;
        CompoundTag contents = new CompoundTag();
        if (count > 0) {
            contents.put("Key", item.copyWithCount(1).save(level.registryAccess()));
            contents.putInt("Count", count);
        }
        var filter = SlotFilters.get(this, 0);
        if (filter.mode() != 0) contents.put("Filter", filter.save(level.registryAccess()));
        return contents.isEmpty() ? CustomData.EMPTY : CustomData.of(contents);
    }

    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        var contents = storedContents();
        if (!contents.isEmpty()) builder.set(ModSuperStorage.CHEST_CONTENT.get(), contents);
        if (voidMode) builder.set(ModSuperStorage.CHEST_VOID_MODE.get(), true);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("VoidMode", voidMode);
        if (count > 0 && !item.isEmpty()) {
            tag.put("Key", item.copyWithCount(1).save(registries));
            tag.putInt("Count", count);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        voidMode = tag.getBoolean("VoidMode");
        count = Math.clamp(tag.getInt("Count"), 0, capacity());
        try {
            item = count > 0 ? ItemStack.parse(registries, tag.getCompound("Key")).orElse(ItemStack.EMPTY).copyWithCount(1)
                    : ItemStack.EMPTY;
        } catch (RuntimeException ignored) {
            item = ItemStack.EMPTY;
            count = 0;
        }
        if (item.isEmpty()) count = 0;
    }

    public boolean stores(net.minecraft.world.item.Item key) { return item.is(key); }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        // The default client update handler skips completely empty packet tags.
        // Send an explicit zero so the last extraction clears the displayed item/count as well.
        tag.putInt("Count", count);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new SuperChestMenu(id, inventory, worldPosition);
    }
}
