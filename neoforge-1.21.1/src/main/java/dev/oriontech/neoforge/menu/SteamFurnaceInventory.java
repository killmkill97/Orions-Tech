package dev.oriontech.neoforge.menu;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe;
import dev.oriontech.neoforge.registry.ModGenerators;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** 입력 3칸과 출력 1칸. 과거 출력 데이터는 남겨 두고 단일 출력 칸으로 순서대로 옮긴다. */
public final class SteamFurnaceInventory extends SimpleContainer implements dev.oriontech.neoforge.filter.FilterInventory {
    @Override public net.minecraft.world.level.block.entity.BlockEntity filterOwner(){return controller;}
    private final ApiMachineControllerBlockEntity controller;
    private boolean loading = true;
    private final String[] snapshots = new String[4];

    public SteamFurnaceInventory(ApiMachineControllerBlockEntity controller) {
        super(4);
        this.controller = controller;
        refresh();
    }

    public void refresh() {
        promoteLegacyOutputs(controller);
        loading = true;
        var registries = controller.getLevel().registryAccess();
        for (int slot = 0; slot < getContainerSize(); slot++) {
            Object value = controller.getVariable(variableName(slot));
            super.setItem(slot, ItemStack.EMPTY);
            if (value instanceof String encoded && !encoded.isBlank()) {
                try {
                    CompoundTag tag = TagParser.parseTag(encoded);
                    super.setItem(slot, ItemStack.parseOptional(registries, tag));
                } catch (Exception ignored) {
                    super.setItem(slot, ItemStack.EMPTY);
                }
            }
            snapshots[slot] = encode(super.getItem(slot));
        }
        loading = false;
    }

    public static Container clientContainer() {
        return new SimpleContainer(4);
    }

    public static boolean hasRecipeItems(ApiMachineControllerBlockEntity controller) {
        return selectedRecipe(controller) != null;
    }

    public static java.util.List<net.minecraft.world.item.crafting.RecipeHolder<DataSteamFurnaceRecipe>> recipes(
            net.minecraft.world.item.crafting.RecipeManager manager) {
        if (manager == null) return java.util.List.of();
        return manager.getAllRecipesFor(ModGenerators.STEAM_FURNACE_TYPE.get()).stream()
                .sorted(java.util.Comparator.<net.minecraft.world.item.crafting.RecipeHolder<DataSteamFurnaceRecipe>>comparingInt(
                        holder -> holder.value().priority()).reversed().thenComparing(net.minecraft.world.item.crafting.RecipeHolder::id))
                .toList();
    }

    public static net.minecraft.world.item.crafting.RecipeHolder<DataSteamFurnaceRecipe> selectedRecipe(
            ApiMachineControllerBlockEntity controller) {
        var manager = controller.getLevel() == null ? null : controller.getLevel().getRecipeManager();
        var stacks = new java.util.ArrayList<ItemStack>(3);
        for (int slot = 0; slot < 3; slot++) stacks.add(read(controller, slot));
        return recipes(manager).stream().filter(holder -> holder.value().matches(stacks)&&hasOutputRoom(controller,holder.value().itemOutput().stack())).findFirst().orElse(null);
    }

    public static boolean acceptsInput(net.minecraft.world.item.crafting.RecipeManager manager, ItemStack stack) {
        return !stack.isEmpty() && recipes(manager).stream().anyMatch(holder -> holder.value().accepts(stack));
    }

    public static void consumeRecipeItems(ApiMachineControllerBlockEntity controller, DataSteamFurnaceRecipe recipe) {
        for (var input : recipe.itemInputs()) {
            int remaining = input.count();
            for (int slot = 0; slot < 3 && remaining > 0; slot++) {
                ItemStack stack = read(controller, slot);
                if (!input.matches(stack)) continue;
                int removed = Math.min(remaining, stack.getCount());
                stack.shrink(removed);
                write(controller, slot, stack);
                remaining -= removed;
            }
            if (remaining > 0) throw new IllegalStateException("Steam furnace recipe stopped matching while consuming: " + input.items());
        }
    }

    public static boolean hasOutputRoom(ApiMachineControllerBlockEntity controller, ItemStack output) {
        if (output.isEmpty()||!dev.oriontech.neoforge.filter.SlotFilters.allows(controller,3,output)) return false;
        promoteLegacyOutputs(controller);
        var registries = controller.getLevel().registryAccess();
        for (int slot = 3; slot < 4; slot++) {
            Object value = controller.getVariable(variableName(slot));
            if (!(value instanceof String encoded) || encoded.isBlank()) return true;
            try {
                ItemStack stack = ItemStack.parseOptional(registries, TagParser.parseTag(encoded));
                if (stack.isEmpty() || ItemStack.isSameItemSameComponents(stack, output)
                        && stack.getCount() + output.getCount() <= stack.getMaxStackSize()) {
                    return true;
                }
            } catch (Exception ignored) {
                return true;
            }
        }
        return false;
    }

    public static ItemStack insertOutput(ApiMachineControllerBlockEntity controller, ItemStack output) {
        var registries = controller.getLevel().registryAccess();
        for (int slot = 3; slot < 4 && !output.isEmpty(); slot++) {
            Object value = controller.getVariable(variableName(slot));
            ItemStack stack = ItemStack.EMPTY;
            if (value instanceof String encoded && !encoded.isBlank()) {
                try {
                    stack = ItemStack.parseOptional(registries, TagParser.parseTag(encoded));
                } catch (Exception ignored) {
                    stack = ItemStack.EMPTY;
                }
            }
            if (!stack.isEmpty() && !ItemStack.isSameItemSameComponents(stack, output)) continue;
            int moved = Math.min(output.getCount(), stack.isEmpty()
                    ? output.getMaxStackSize()
                    : stack.getMaxStackSize() - stack.getCount());
            if (moved <= 0) continue;
            stack = stack.isEmpty() ? output.copyWithCount(moved) : stack.copyWithCount(stack.getCount() + moved);
            controller.setVariable(variableName(slot), stack.save(registries).toString());
            output.shrink(moved);
        }
        return output;
    }

    private static void promoteLegacyOutputs(ApiMachineControllerBlockEntity controller) {
        // 변수 4~8은 기존 월드 호환용이다. 신규 제련 결과는 오직 3번 칸에만 넣는다.
        ItemStack output = read(controller, 3);
        for (int slot = 4; slot < 9; slot++) {
            ItemStack legacy = read(controller, slot);
            if (legacy.isEmpty()) continue;
            if (!output.isEmpty() && !ItemStack.isSameItemSameComponents(output, legacy)) continue;
            int space = output.isEmpty() ? legacy.getMaxStackSize() : output.getMaxStackSize() - output.getCount();
            int moved = Math.min(space, legacy.getCount());
            if (moved <= 0) continue;
            output = output.isEmpty() ? legacy.copyWithCount(moved) : output.copyWithCount(output.getCount() + moved);
            legacy.shrink(moved);
            write(controller, 3, output);
            write(controller, slot, legacy);
        }
    }

    private static ItemStack read(ApiMachineControllerBlockEntity controller, int slot) {
        Object value = controller.getVariable(variableName(slot));
        if (!(value instanceof String encoded) || encoded.isBlank()) return ItemStack.EMPTY;
        try {
            return ItemStack.parseOptional(controller.getLevel().registryAccess(), TagParser.parseTag(encoded));
        } catch (Exception ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static void write(ApiMachineControllerBlockEntity controller, int slot, ItemStack stack) {
        String encoded = stack.isEmpty() ? "" : stack.save(controller.getLevel().registryAccess()).toString();
        controller.setVariable(variableName(slot), encoded);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (!loading && controller != null && controller.getLevel() != null) {
            for (int slot = 0; slot < getContainerSize(); slot++) {
                ItemStack stack = getItem(slot);
                String encoded = encode(stack);
                // GUI에서 변경된 칸만 저장한다. 처리 훅이 바꾼 다른 칸을 오래된 복사본으로 덮지 않는다.
                if (!java.util.Objects.equals(encoded, snapshots[slot])) {
                    controller.setVariable(variableName(slot), encoded);
                    snapshots[slot] = encoded;
                }
            }
        }
    }

    public static String variableName(int slot) {
        return "inventory_" + slot;
    }

    private String encode(ItemStack stack) {
        return stack.isEmpty() ? "" : stack.save(controller.getLevel().registryAccess()).toString();
    }
}
