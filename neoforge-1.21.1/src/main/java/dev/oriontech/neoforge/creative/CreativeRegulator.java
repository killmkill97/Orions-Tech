package dev.oriontech.neoforge.creative;

import dev.oriontech.neoforge.heat.HeatNetworks;
import dev.oriontech.neoforge.heat.HeatPipe;
import dev.oriontech.neoforge.heat.ThermalBody;
import dev.oriontech.neoforge.pressure.PressureNetworks;
import dev.oriontech.neoforge.pressure.PressurePipe;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModMenus;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.IContainerFactory;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class CreativeRegulator extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final DeferredBlock<CreativeRegulator> COMPRESSOR = register("creative_air_compressor", false);
    public static final DeferredBlock<CreativeRegulator> THERMOSTAT = register("creative_temperature_regulator", true);
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Entity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("creative_regulator", () ->
                    BlockEntityType.Builder.of(Entity::new, COMPRESSOR.get(), THERMOSTAT.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<RegulatorMenu>> MENU =
            ModMenus.MENUS.register("creative_regulator", () -> new MenuType<>(
                    (IContainerFactory<RegulatorMenu>) RegulatorMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private static DeferredBlock<CreativeRegulator> register(String id, boolean heat) {
        var block = ModBlocks.BLOCKS.register(id, () -> new CreativeRegulator(heat));
        ModItems.ITEMS.registerSimpleBlockItem(id, block);
        return block;
    }
    public static void initialize() {}

    private final boolean heat;
    private CreativeRegulator(boolean heat) {
        super(Properties.of().strength(3.5F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops());
        this.heat = heat;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction side = context.getClickedFace().getOpposite();
        var neighbor = context.getLevel().getBlockState(context.getClickedPos().relative(side)).getBlock();
        boolean pipe = heat ? neighbor instanceof HeatPipe : neighbor instanceof PressurePipe;
        return defaultBlockState().setValue(FACING, pipe ? side : context.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Entity(pos, state); }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("regulator.orionstech." + (heat ? "heat_hint" : "pressure_hint")).withStyle(ChatFormatting.GRAY));
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof Entity unit) {
            server.openMenu(new SimpleMenuProvider((id, inv, owner) -> new RegulatorMenu(id, unit), getName()),
                    buf -> buf.writeBoolean(heat).writeInt(unit.amount).writeBoolean(unit.reverse));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Entity extends BlockEntity {
        public final boolean heat;
        private int amount;
        private boolean reverse;
        public long transfer;
        public ThermalBody contact;
        public int status = 5;

        private Entity(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
            heat = ((CreativeRegulator)state.getBlock()).heat;
        }
        public int pressure() { return reverse ? 0 : amount; }
        public boolean absorbing() { return reverse; }
        int amount() { return amount; }

        public void configure(int value, boolean reversed) {
            if (!(level instanceof ServerLevel server) || value < 0 || (amount == value && reverse == reversed)) return;
            amount = value;
            reverse = reversed;
            setChanged();
            if (!heat) PressureNetworks.wake(server, worldPosition);
        }

        public boolean regulateHeat(ThermalBody body, int state) {
            status = state;
            contact = body;
            transfer = 0;
            if (body == null || amount == 0) return false;
            long request = amount * ThermalBody.UNIT;
            transfer = reverse ? -Math.min(request, body.heat()) : Math.min(request, Long.MAX_VALUE - body.heat());
            if (transfer == 0) return false;
            body.setHeat(body.heat() + transfer);
            return true;
        }

        private void topologyChanged() {
            if (level instanceof ServerLevel server) {
                if (heat) HeatNetworks.changed(server, worldPosition);
                else PressureNetworks.changed(server, worldPosition);
            }
        }
        @Override public void onLoad() { super.onLoad(); topologyChanged(); }
        @Override public void setRemoved() { topologyChanged(); super.setRemoved(); }
        @Override public void setBlockState(BlockState state) {
            boolean rotated = state != getBlockState();
            super.setBlockState(state);
            if (rotated) topologyChanged();
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            amount = Math.max(0, tag.getInt("Amount"));
            reverse = tag.getBoolean("Reverse");
        }
        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putInt("Amount", amount);
            tag.putBoolean("Reverse", reverse);
        }
    }
}
