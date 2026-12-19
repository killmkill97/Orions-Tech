package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.block.entity.CreativeFluidTankBlockEntity;
import dev.oriontech.neoforge.registry.ModFluids;
import dev.spacedcore.item.SpaceSuitItem;
import dev.spacedcore.registry.NFContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Temporary creative fluid tank for testing storage-free pipe networks. */
public final class CreativeFluidTankBlock extends BaseEntityBlock {
    public static final EnumProperty<FluidSideMode> DOWN_MODE = EnumProperty.create("down_mode", FluidSideMode.class);
    public static final EnumProperty<FluidSideMode> UP_MODE = EnumProperty.create("up_mode", FluidSideMode.class);
    public static final EnumProperty<FluidSideMode> NORTH_MODE = EnumProperty.create("north_mode", FluidSideMode.class);
    public static final EnumProperty<FluidSideMode> SOUTH_MODE = EnumProperty.create("south_mode", FluidSideMode.class);
    public static final EnumProperty<FluidSideMode> WEST_MODE = EnumProperty.create("west_mode", FluidSideMode.class);
    public static final EnumProperty<FluidSideMode> EAST_MODE = EnumProperty.create("east_mode", FluidSideMode.class);
    private static final TagKey<Item> WRENCHES = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("orionstech", "wrenches")
    );
    private static final MapCodec<CreativeFluidTankBlock> CODEC = simpleCodec(CreativeFluidTankBlock::new);

    public CreativeFluidTankBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(DOWN_MODE, FluidSideMode.INPUT)
                .setValue(UP_MODE, FluidSideMode.INPUT)
                .setValue(NORTH_MODE, FluidSideMode.INPUT)
                .setValue(SOUTH_MODE, FluidSideMode.INPUT)
                .setValue(WEST_MODE, FluidSideMode.INPUT)
                .setValue(EAST_MODE, FluidSideMode.INPUT));
    }

    @Override
    protected MapCodec<? extends CreativeFluidTankBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DOWN_MODE, UP_MODE, NORTH_MODE, SOUTH_MODE, WEST_MODE, EAST_MODE);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CreativeFluidTankBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> blockEntityType
    ) {
        return null;
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        if (stack.is(NFContent.SPACE_SUIT_CHEST_PLATE.get())) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            ItemStack filled = level.getBlockEntity(pos) instanceof CreativeFluidTankBlockEntity tank
                    ? SpaceSuitItem.fillFromTank(stack, tank.getFluidHandler(null))
                    : ItemStack.EMPTY;
            if (!filled.isEmpty()) {
                player.setItemInHand(hand, filled);
                return ItemInteractionResult.CONSUME;
            }
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.is(WRENCHES)) {
            Direction side = hitResult.getDirection();
            FluidSideMode next = state.getValue(property(side)).toggle();
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(property(side), next), Block.UPDATE_ALL);
                player.displayClientMessage(
                        Component.translatable(
                                "message.spaced_core.creative_fluid_tank.side_mode",
                                Component.translatable("direction.minecraft." + side.getName()),
                                Component.translatable("creative_fluid_tank_side.spaced_core." + next.getSerializedName())
                        ),
                        true
                );
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (level.getBlockEntity(pos) instanceof CreativeFluidTankBlockEntity tank) {
            Fluid fluid = ModFluids.bucketFluid(stack);
            if (fluid != Fluids.EMPTY) {
                if (!level.isClientSide) {
                    tank.setSelectedFluid(fluid);
                    player.displayClientMessage(
                            Component.translatable(
                                "message.spaced_core.creative_fluid_tank.selected",
                                    new ItemStack(fluid.getBucket()).getHoverName()
                            ),
                            true
                    );
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (stack.is(Items.BUCKET)) {
                ItemStack filledBucket = tank.selectedBucket();
                if (!filledBucket.isEmpty()) {
                    if (!level.isClientSide) {
                        if (stack.getCount() == 1) {
                            player.setItemInHand(hand, filledBucket);
                        } else if (player.getInventory().add(filledBucket.copy())) {
                            stack.shrink(1);
                        } else {
                            player.drop(filledBucket.copy(), false);
                            stack.shrink(1);
                        }
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof CreativeFluidTankBlockEntity tank) {
            player.openMenu(tank);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (blockEntity instanceof CreativeFluidTankBlockEntity tank) {
            return BlockEntityDropUtil.selfWithBlockEntityData(state, params, tank);
        }
        return super.getDrops(state, params);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    public static FluidSideMode getMode(BlockState state, Direction side) {
        return state.getValue(property(side));
    }

    public static EnumProperty<FluidSideMode> property(Direction direction) {
        return switch (direction) {
            case DOWN -> DOWN_MODE;
            case UP -> UP_MODE;
            case NORTH -> NORTH_MODE;
            case SOUTH -> SOUTH_MODE;
            case WEST -> WEST_MODE;
            case EAST -> EAST_MODE;
        };
    }
}
