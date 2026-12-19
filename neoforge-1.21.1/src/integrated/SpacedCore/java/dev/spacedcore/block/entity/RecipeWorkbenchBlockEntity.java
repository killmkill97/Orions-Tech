package dev.spacedcore.block.entity;

import dev.spacedcore.menu.RecipeWorkbenchMenu;
import dev.spacedcore.registry.NFContent;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import org.jetbrains.annotations.Nullable;

/** Stores a 3x3 shaped layout and its configured output for the recipe maker; no crafting is performed. */
public final class RecipeWorkbenchBlockEntity extends BlockEntity implements Container, MenuProvider, IMenuProviderExtension {
    private static final int GRID_SLOT_COUNT = 9;
    private static final int OUTPUT_SLOT = 9;
    private static final int SLOT_COUNT = GRID_SLOT_COUNT + 1;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);

    public RecipeWorkbenchBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.RECIPE_WORKBENCH_BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.spaced_core.recipe_workbench");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new RecipeWorkbenchMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(this.worldPosition);
    }

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    public boolean hasIngredients() {
        for (int slot = 0; slot < GRID_SLOT_COUNT; slot++) {
            if (!items.get(slot).isEmpty()) return true;
        }
        return false;
    }

    public ItemStack getConfiguredOutput() {
        return getItem(OUTPUT_SLOT);
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? items.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot < 0 || slot >= SLOT_COUNT || amount <= 0) return ItemStack.EMPTY;
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) return ItemStack.EMPTY;
        return items.set(slot, ItemStack.EMPTY);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        items.set(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(Math.min(stack.getCount(), getMaxStackSize())));
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return level != null
                && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getCenter()) <= 64.0D;
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    /** Builds a copyable vanilla-shaped recipe from the stored 3x3 layout and configured output. */
    public String recipeJson() {
        Map<ResourceLocation, Character> keys = new LinkedHashMap<>();
        String[] pattern = new String[3];
        for (int row = 0; row < 3; row++) {
            StringBuilder line = new StringBuilder(3);
            for (int column = 0; column < 3; column++) {
                ItemStack stack = getItem(column + row * 3);
                if (stack.isEmpty()) {
                    line.append(' ');
                    continue;
                }
                ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
                Character key = keys.get(itemId);
                if (key == null) {
                    key = (char) ('A' + keys.size());
                    keys.put(itemId, key);
                }
                line.append(key);
            }
            pattern[row] = line.toString();
        }

        StringBuilder json = new StringBuilder();
        json.append("{\n")
                .append("  \"type\": \"minecraft:crafting_shaped\",\n")
                .append("  \"pattern\": [\"").append(escape(pattern[0])).append("\", \"")
                .append(escape(pattern[1])).append("\", \"").append(escape(pattern[2])).append("\"],\n")
                .append("  \"key\": {");
        int index = 0;
        for (Map.Entry<ResourceLocation, Character> entry : keys.entrySet()) {
            if (index++ > 0) json.append(',');
            json.append("\n    \"").append(entry.getValue()).append("\": {\"item\": \"")
                    .append(entry.getKey()).append("\"}");
        }
        if (!keys.isEmpty()) json.append('\n').append("  ");
        json.append("},\n")
                .append("  \"result\": {\"id\": \"")
                .append(BuiltInRegistries.ITEM.getKey(getConfiguredOutput().getItem()))
                .append("\", \"count\": ")
                .append(getConfiguredOutput().getCount())
                .append("}\n")
                .append('}');
        return json.toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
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
}
