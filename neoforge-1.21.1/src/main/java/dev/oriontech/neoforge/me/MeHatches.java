package dev.oriontech.neoforge.me;

import dev.oriontech.neoforge.registry.*;
import dev.oriontech.neoforge.voidstorage.VoidStorageData;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.registries.*;

import java.util.*;

public final class MeHatches {
    public enum Kind {
        ITEM_INPUT("me_item_input_hatch", dev.kmutliblock.multiblock.PartRole.ITEM_INPUT), FLUID_INPUT("me_fluid_input_hatch", dev.kmutliblock.multiblock.PartRole.FLUID_INPUT),
        ITEM_OUTPUT("me_item_output_hatch", dev.kmutliblock.multiblock.PartRole.ITEM_OUTPUT), FLUID_OUTPUT("me_fluid_output_hatch", dev.kmutliblock.multiblock.PartRole.FLUID_OUTPUT), PATTERN("me_pattern_buffer", dev.kmutliblock.multiblock.PartRole.ITEM_INPUT);
        public final String id;
        public final dev.kmutliblock.multiblock.PartRole role;

        Kind(String id, dev.kmutliblock.multiblock.PartRole role) {
            this.id = id;
            this.role = role;
        }

        public boolean fluid() {
            return this == FLUID_INPUT || this == FLUID_OUTPUT;
        }

        public int fluidCapacity() {
            return this == FLUID_OUTPUT ? 512_000 : MeBuffer.FLUID_LIMIT;
        }

        public boolean input() {
            return this == ITEM_INPUT || this == FLUID_INPUT;
        }
    }

    public record Entry(Kind kind, DeferredBlock<MeBlock> block, DeferredItem<? extends BlockItem> item) {
    }

    public static final List<Entry> ENTRIES = Arrays.stream(Kind.values()).map(MeHatches::register).toList();
    private static final String MODULE_ID = "active_crafting_module";
    public static final DeferredBlock<ActiveCraftingModule> ACTIVE_MODULE = ModBlocks.BLOCKS.registerBlock(MODULE_ID,
            ActiveCraftingModule::new, Block.Properties.of().strength(4, 12).sound(SoundType.METAL).requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> ACTIVE_MODULE_ITEM = ModItems.ITEMS.registerSimpleBlockItem(MODULE_ID, ACTIVE_MODULE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ActiveCraftingModule.Entity>> ACTIVE_MODULE_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register(MODULE_ID, () -> BlockEntityType.Builder.of(
                    ActiveCraftingModule.Entity::new, ACTIVE_MODULE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MeDeviceEntity>> ENTITY = ModBlocks.BLOCK_ENTITIES.register("me_device", () -> BlockEntityType.Builder.of(MeDeviceEntity::new, ENTRIES.stream().map(e -> e.block.get()).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<MeDeviceMenu>> MENU = ModMenus.MENUS.register("me_device", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create((id, inv, buf) -> new MeDeviceMenu(id, inv, buf)));

    private static Entry register(Kind kind) {
        var block = ModBlocks.BLOCKS.register(kind.id, () -> new MeBlock(Block.Properties.of().strength(4, 12).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK), kind));
        var item = ModItems.ITEMS.register(kind.id, () -> new MeItem(block.get(), new Item.Properties()));
        return new Entry(kind, block, item);
    }

    public static void initialize(IEventBus bus) {
        bus.addListener(MeHatches::capabilities);
        bus.addListener(MeDevicePackets::register);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MeDevicePackets::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MeHatches::interact);
    }

    public static void interact(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof MeDeviceEntity be)) return;
        if (!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
            event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            if (be.data() == null) {
                player.displayClientMessage(Component.translatable("message.orionstech.storage.duplicate"), true);
                return;
            }
            if (!dev.oriontech.neoforge.voidstorage.StorageWireSafety.canCarry(player, ItemStack.EMPTY)) {
                player.displayClientMessage(Component.translatable("gui.orionstech.me.unsafe"), false);
                return;
            }
            player.openMenu(be);
        }
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), (be, side) -> be.kind().fluid() ? null : be.items());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY.get(), (be, side) -> be.kind().fluid() ? be.fluids() : null);
        if (net.neoforged.fml.ModList.get().isLoaded("ae2")) dev.oriontech.neoforge.me.ae2.AeMeBridge.register(event);
    }

    public static UUID id(ItemStack item) {
        var t = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return t.hasUUID("MeDeviceId") ? t.getUUID("MeDeviceId") : null;
    }

    public static ItemStack item(Kind kind, UUID id) {
        var stack = new ItemStack(ENTRIES.get(kind.ordinal()).item.get());
        if (id != null) {
            var t = new CompoundTag();
            t.putUUID("MeDeviceId", id);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        }
        return stack;
    }

    public static final class MeItem extends BlockItem {
        MeItem(Block b, Properties p) {
            super(b, p);
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains("MeDeviceId") ? 1 : super.getMaxStackSize(stack);
        }

        @Override
        public InteractionResult place(BlockPlaceContext context) {
            var id = id(context.getItemInHand());
            if (id != null && context.getLevel() instanceof ServerLevel level && !VoidStorageData.Anchors.get(level).available(id, level.dimension().location().toString(), context.getClickedPos())) {
                if (context.getPlayer() != null)
                    context.getPlayer().displayClientMessage(Component.translatable("message.orionstech.storage.duplicate"), true);
                return InteractionResult.FAIL;
            }
            return super.place(context);
        }
    }

    public static final class MeBlock extends BaseEntityBlock {
        public static final DirectionProperty FACING = BlockStateProperties.FACING;
        public final Kind kind;

        MeBlock(Properties p, Kind kind) {
            super(p);
            this.kind = kind;
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() {
            return simpleCodec(p -> new MeBlock(p, kind));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState().setValue(FACING, c.getNearestLookingDirection().getOpposite());
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
            dev.oriontech.neoforge.hatch.HatchAutomation.tick(level, pos);
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.MODEL;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos p, BlockState s) {
            return new MeDeviceEntity(p, s);
        }

        @Override
        public void setPlacedBy(Level l, BlockPos p, BlockState s, LivingEntity player, ItemStack item) {
            if (l.getBlockEntity(p) instanceof MeDeviceEntity be) {
                be.bind(id(item));
                be.network().changed();
            }
        }

        @Override
        public List<ItemStack> getDrops(BlockState s, LootParams.Builder p) {
            var be = p.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
            return List.of(item(kind, be instanceof MeDeviceEntity device ? device.id() : null));
        }

        @Override
        protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
            if (!s.is(next.getBlock()) && l instanceof ServerLevel server && l.getBlockEntity(p) instanceof MeDeviceEntity be && be.id() != null)
                VoidStorageData.Anchors.get(server).release(be.id(), server.dimension().location().toString(), p);
            super.onRemove(s, l, p, next, moving);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
            if (l.getBlockEntity(p) instanceof MeDeviceEntity be && player instanceof ServerPlayer server)
                server.openMenu(be);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
    }

    private MeHatches() {
    }
}
