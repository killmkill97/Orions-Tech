package dev.oriontech.neoforge.turbine;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.ModRotors;
import dev.oriontech.neoforge.turbine.LargeRotorItem.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class RotorHolderBlock extends DirectionalBlock implements EntityBlock {
    public static final EnumProperty<Material> ROTOR = EnumProperty.create("rotor", Material.class);

    public final PowerTier tier;
    public final int acceleration;

    public RotorHolderBlock(PowerTier tier) {
        super(Properties.of().strength(3F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops());
        this.tier = tier;
        this.acceleration = (int) (tier.voltage() / PowerTier.EV.voltage());
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ROTOR, Material.EMPTY));
    }

    @Override protected MapCodec<RotorHolderBlock> codec() { return simpleCodec(properties -> new RotorHolderBlock(tier)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, ROTOR); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Entity(pos, state); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || player.isSpectator()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Entity holder) {
            player.openMenu(holder);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public int maxRpm(Material rotor) {
        return (int) ((tier.voltage() * 4 * rotor.generationPercent + 50) / 100);
    }

    @Override protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos,
                                  net.minecraft.util.RandomSource random) {
        if (level.getBlockEntity(pos) instanceof Entity holder && holder.rpm > 0 && holder.owner == null) {
            holder.coast();
        }
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof Entity holder) {
            popResource(level, pos, holder.inventory.removeItemNoUpdate(0));
        }
        super.onRemove(state, level, pos, next, moving);
    }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MenuProvider {
        private int rpm, wearTicks;
        private int rpmLimit;
        private LargeGasTurbine owner;

        public int rpm() { return rpm; }
        public int rpmLimit() { return rpmLimit; }
        public RotorHolderBlock block() { return (RotorHolderBlock) getBlockState().getBlock(); }

        void bind(LargeGasTurbine turbine) { owner = turbine; }

        void release(LargeGasTurbine turbine) {
            if (owner != turbine) return;
            owner = null;
            if (rpm > 0 && !isRemoved()) level.scheduleTick(worldPosition, block(), 1);
        }

        @Override public void onLoad() {
            super.onLoad();
            if (rpm > 0 && level != null && !level.isClientSide) level.scheduleTick(worldPosition, block(), 2);
        }

        void coast() {
            setSpeed(Math.max(0, rpm - 2 * block().acceleration));
            if (rpm > 0 && owner == null) level.scheduleTick(worldPosition, block(), 1);
        }

        void spin(int limit) {
            setSpeed(Math.min(limit, rpm + block().acceleration), limit);
            if (++wearTicks == 20) {
                wearTicks = 0;
                consumeSeconds(1);
            }
            setChanged();
        }

        private void setSpeed(int value) {
            setSpeed(value, rpmLimit);
        }

        private void setSpeed(int value, int limit) {
            if (value == rpm && limit == rpmLimit) return;
            // Bound visual updates to 64 steps across the actual rotor and output hatch range.
            int scale = Math.max(1, limit);
            boolean sync = limit != rpmLimit || rpm == 0 || value == 0
                    || rpm * 64L / scale != value * 64L / scale;
            rpm = value;
            rpmLimit = limit;
            setChanged();
            if (sync) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registry) {
            var tag = super.getUpdateTag(registry);
            tag.putInt("Rpm", rpm);
            tag.putInt("RotorRpmLimit", rpmLimit);
            return tag;
        }

        @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registry) {
            super.handleUpdateTag(tag, registry);
            rpm = tag.getInt("Rpm");
            rpmLimit = tag.getInt("RotorRpmLimit");
        }

        @Override public void onDataPacket(net.minecraft.network.Connection connection,
                net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registry) {
            super.onDataPacket(connection, packet, registry);
            rpm = packet.getTag().getInt("Rpm");
            rpmLimit = packet.getTag().getInt("RotorRpmLimit");
        }

        private final SimpleContainer inventory = new SimpleContainer(1) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean stillValid(Player player) {
                return player.mayBuild() && !player.isSpectator() && Container.stillValidBlockEntity(Entity.this, player);
            }
        };

        public Entity(BlockPos pos, BlockState state) {
            super(ModRotors.ENTITY.get(), pos, state);
            inventory.addListener(container -> changed());
        }

        @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
        @Override public AbstractContainerMenu createMenu(int id, Inventory player, Player owner) {
            return new RotorHolderMenu(id, player, inventory, this);
        }

        public Material material() { return LargeRotorItem.material(inventory.getItem(0)); }
        public int remainingSeconds() { return LargeRotorItem.remainingSeconds(inventory.getItem(0)); }

        /** The controller accounts for working ticks and charges only completed seconds. */
        public int consumeSeconds(int seconds) {
            if (level == null || level.isClientSide || isRemoved() || seconds <= 0) return 0;
            int available = remainingSeconds();
            int used = Math.min(available, seconds);
            if (used == 0) return 0;
            if (used == available) {
                inventory.setItem(0, ItemStack.EMPTY);
            } else {
                var rotor = inventory.getItem(0);
                rotor.setDamageValue(rotor.getDamageValue() + used);
                inventory.setChanged();
            }
            return used;
        }

        private void changed() {
            if (level == null || level.isClientSide || isRemoved()) return;
            setChanged();
            var state = getBlockState();
            if (material() == Material.EMPTY) setSpeed(0);
            if (state.getValue(ROTOR) != material()) {
                level.setBlock(worldPosition, state.setValue(ROTOR, material()), Block.UPDATE_ALL);
            }
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registry) {
            super.saveAdditional(tag, registry);
            tag.putInt("Rpm", rpm);
            tag.putInt("RotorRpmLimit", rpmLimit);
            tag.putInt("WearTicks", wearTicks);
            var rotor = inventory.getItem(0);
            if (!rotor.isEmpty()) tag.put("Rotor", rotor.save(registry));
        }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registry) {
            super.loadAdditional(tag, registry);
            var stack = ItemStack.parseOptional(registry, tag.getCompound("Rotor"));
            inventory.getItems().set(0, LargeRotorItem.remainingSeconds(stack) > 0 ? stack.copyWithCount(1) : ItemStack.EMPTY);
            rpm = Math.clamp(tag.getInt("Rpm"), 0, block().maxRpm(material()));
            rpmLimit = Math.clamp(tag.getInt("RotorRpmLimit"), rpm, block().maxRpm(material()));
            wearTicks = Math.clamp(tag.getInt("WearTicks"), 0, 19);
        }
    }
}
