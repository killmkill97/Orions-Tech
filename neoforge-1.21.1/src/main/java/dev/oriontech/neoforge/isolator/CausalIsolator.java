package dev.oriontech.neoforge.isolator;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.*;

import java.util.*;

public final class CausalIsolator extends BaseEntityBlock {
    public static final String ID = "causal_isolator";
    public static final DeferredBlock<CausalIsolator> BLOCK = ModBlocks.BLOCKS.register(ID, () ->
            new CausalIsolator(Properties.of().strength(4, 12).noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(ID, () ->
            new BlockItem(BLOCK.get(), new Item.Properties()) {
                @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    for (int i = 1; i <= 3; i++) {
                        if (i > 1) lines.add(Component.empty());
                        lines.add(Component.translatable("tooltip.orionstech.causal_isolator." + i).withStyle(ChatFormatting.GRAY));
                    }
                }
            });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Device>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register(ID, () -> BlockEntityType.Builder.of(Device::new, BLOCK.get()).build(null));

    public static void initialize() {}
    private CausalIsolator(Properties properties) { super(properties); }
    @Override protected MapCodec<CausalIsolator> codec() { return simpleCodec(CausalIsolator::new); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Device(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ENTITY.get(), Device::tick);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && !player.isSpectator() && level.getBlockEntity(pos) instanceof Device device) {
            server.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, device), getName()), buffer -> {
                buffer.writeBoolean(device.blacklist);
                buffer.writeBitSet(device.selected);
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // Use registered attributes to populate the list without spawning any entities.
    public static boolean selectable(EntityType<?> type) {
        return type != null && type != EntityType.PLAYER && type != EntityType.ARMOR_STAND && DefaultAttributes.hasSupplier(type);
    }

    public static final class Device extends BlockEntity {
        private final AABB area;
        private boolean blacklist;
        private BitSet selected = new BitSet();

        Device(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
            area = new AABB(pos).inflate(5);
        }

        private static void tick(Level level, BlockPos pos, BlockState state, Device device) {
            if (!device.blacklist && device.selected.isEmpty()) return;
            // Discard after the query so removal cannot modify a section being traversed.
            for (var mob : level.getEntitiesOfClass(Mob.class, device.area, device::matches)) mob.discard();
        }

        private boolean matches(Mob mob) {
            return mob.isAlive() && area.contains(mob.position())
                    && selected.get(BuiltInRegistries.ENTITY_TYPE.getId(mob.getType())) != blacklist;
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.saveAdditional(tag, lookup);
            tag.putBoolean("Blacklist", blacklist);
            var types = new ListTag();
            var registry = BuiltInRegistries.ENTITY_TYPE;
            selected.stream().forEach(id -> types.add(StringTag.valueOf(registry.getKey(registry.byId(id)).toString())));
            tag.put("MobTypes", types);
        }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.loadAdditional(tag, lookup);
            blacklist = tag.getBoolean("Blacklist");
            selected = new BitSet();
            var registry = BuiltInRegistries.ENTITY_TYPE;
            for (var entry : tag.getList("MobTypes", Tag.TAG_STRING)) {
                var key = ResourceLocation.tryParse(entry.getAsString());
                if (key != null) registry.getOptional(key).filter(CausalIsolator::selectable).ifPresent(t -> selected.set(registry.getId(t)));
            }
        }
    }

    public static final class Menu extends AbstractContainerMenu {
        public static final int MODE = 0, CLEAR_FILTERS = 1, FIRST_TYPE = 2;
        private final Device device;
        private BitSet snapshot;
        private final BitSet selected;
        private boolean blacklist;

        private Menu(int id, Device device) {
            super(ModMenus.CAUSAL_ISOLATOR.get(), id);
            this.device = device;
            snapshot = device.selected;
            selected = (BitSet)snapshot.clone();
            blacklist = device.blacklist;
        }

        public Menu(int id, Inventory inv, RegistryFriendlyByteBuf buffer) {
            super(ModMenus.CAUSAL_ISOLATOR.get(), id);
            device = null;
            blacklist = buffer.readBoolean();
            selected = buffer.readBitSet();
        }

        public boolean blacklist() { return blacklist; }
        public boolean selected(int id) { return selected.get(id); }
        public int count() { return selected.cardinality(); }

        @Override public boolean stillValid(Player player) {
            return device == null ? player.level().isClientSide :
                    !device.isRemoved() && snapshot == device.selected && device.getLevel() == player.level()
                    && player.level().getBlockEntity(device.getBlockPos()) == device
                    && player.distanceToSqr(Vec3.atCenterOf(device.getBlockPos())) <= 64;
        }

        @Override public boolean clickMenuButton(Player player, int button) {
            if (!stillValid(player) || player.isSpectator()) return false;
            if (button == MODE) {
                blacklist = !blacklist;
            } else if (button == CLEAR_FILTERS) {
                // An empty blacklist would immediately discard every nearby mob.
                blacklist = false;
                selected.clear();
            } else {
                int id = button - FIRST_TYPE;
                var registry = BuiltInRegistries.ENTITY_TYPE;
                if (button < FIRST_TYPE || id >= registry.size() || !selectable(registry.byId(id))) return false;
                selected.flip(id);
            }
            if (device != null) {
                // Keep this menu open, but reject stale edits from another viewer.
                device.blacklist = blacklist;
                device.selected = (BitSet)selected.clone();
                snapshot = device.selected;
                device.setChanged();
            }
            return true;
        }

        @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    }
}
