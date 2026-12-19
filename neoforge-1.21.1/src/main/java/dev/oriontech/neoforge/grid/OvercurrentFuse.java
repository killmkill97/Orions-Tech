package dev.oriontech.neoforge.grid;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModMenus;
import java.util.EnumMap;
import java.util.Locale;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.registries.*;

public final class OvercurrentFuse extends BaseEntityBlock {
    public static final DeferredItem<Item> FUSE = ModItems.ITEMS.registerSimpleItem("fuse");
    public static final EnumMap<PowerTier, DeferredBlock<OvercurrentFuse>> BLOCKS = new EnumMap<>(PowerTier.class);

    static {
        for (var tier : PowerTier.values()) {
            String id = tier.name().toLowerCase(Locale.ROOT) + "_overcurrent_fuse";
            var holder = ModBlocks.BLOCKS.register(id, () -> new OvercurrentFuse(Properties.of()
                    .strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .pushReaction(PushReaction.BLOCK), tier));
            ModItems.ITEMS.registerSimpleBlockItem(id, holder);
            BLOCKS.put(tier, holder);
        }
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Box>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("overcurrent_fuse", () -> BlockEntityType.Builder.of(Box::new,
                    BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<Menu>> MENU = ModMenus.MENUS.register("overcurrent_fuse",
            () -> IMenuTypeExtension.create((id, inv, buf) -> new Menu(id, inv, buf.readVarInt(), null)));

    public static void initialize() {}
    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), (box, side) -> box.inventory);
    }

    private final PowerTier tier;

    private OvercurrentFuse(Properties properties, PowerTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override protected MapCodec<OvercurrentFuse> codec() { return simpleCodec(p -> new OvercurrentFuse(p, tier)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Box(pos, state); }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Box box)
            player.openMenu(box, buf -> buf.writeVarInt(box.width));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof Box box) {
            for (int i = 0; i < box.inventory.getSlots(); i++)
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), box.inventory.extractItem(i, 1, false));
        }
        super.onRemove(state, level, pos, next, moving);
    }

    private static class InventoryHandler extends ItemStackHandler {
        InventoryHandler(int width) { super(width * width); }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return stack.is(FUSE.get()); }
    }

    public static final class Box extends BlockEntity implements MenuProvider {
        private final int width;
        private final InventoryHandler inventory;

        private Box(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
            width = ((OvercurrentFuse)state.getBlock()).tier.ordinal() + 2;
            inventory = new InventoryHandler(width) {
                @Override protected void onContentsChanged(int slot) { setChanged(); }
            };
        }

        public boolean blow() {
            if (isRemoved() || !(level instanceof ServerLevel server)) return false;
            for (int i = 0; i < inventory.getSlots(); i++) {
                if (!inventory.getStackInSlot(i).is(FUSE.get())) continue;
                inventory.extractItem(i, 1, false);
                server.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1, 1);
                return true;
            }
            return false;
        }

        @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
        @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) { return new Menu(id, inv, width, this); }
        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("Fuses", inventory.serializeNBT(registries));
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            if (tag.contains("Fuses")) {
                var fuses = tag.getCompound("Fuses").copy();
                fuses.putInt("Size", width * width);
                inventory.deserializeNBT(registries, fuses);
            }
        }
    }

    public static final class Menu extends AbstractContainerMenu {
        private final Box box;
        private final int count;
        public final int inventoryY;

        private Menu(int id, Inventory player, int width, Box box) {
            super(MENU.get(), id);
            this.box = box;
            count = width * width;
            var storage = box == null ? new InventoryHandler(width) : box.inventory;
            for (int i = 0; i < count; i++)
                addSlot(new SlotItemHandler(storage, i, 89 - 9 * width + 18 * (i % width), 19 + 18 * (i / width)));
            inventoryY = 32 + width * 18;
            for (int i = 0; i < 27; i++) addSlot(new Slot(player, i + 9, 8 + 18 * (i % 9), inventoryY + 18 * (i / 9)));
            for (int i = 0; i < 9; i++) addSlot(new Slot(player, i, 8 + 18 * i, inventoryY + 58));
        }

        @Override public boolean stillValid(Player player) { return box == null || Container.stillValidBlockEntity(box, player); }
        @Override public ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem();
            ItemStack before = stack.copy();
            if (index < count) {
                if (!moveItemStackTo(stack, count, slots.size(), true)) return ItemStack.EMPTY;
            } else {
                if (!stack.is(FUSE.get())) return ItemStack.EMPTY;
                for (int i = 0; i < count && !stack.isEmpty(); i++) {
                    Slot target = slots.get(i);
                    if (!target.hasItem()) target.setByPlayer(stack.split(1));
                }
                if (before.getCount() == stack.getCount()) return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            slot.onTake(player, stack);
            return before;
        }
    }
}
