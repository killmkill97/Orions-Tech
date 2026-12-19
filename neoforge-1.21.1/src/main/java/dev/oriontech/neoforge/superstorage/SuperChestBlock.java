package dev.oriontech.neoforge.superstorage;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.registry.ModSuperStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

public final class SuperChestBlock extends SuperStorageBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private final SuperStorageTier tier;

    public SuperChestBlock(BlockBehaviour.Properties properties, SuperStorageTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    public SuperStorageTier tier() { return tier; }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new SuperChestBlock(properties, tier));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.MODEL;
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SuperChestBlockEntity(ModSuperStorage.CHEST_ENTITY.get(), pos, state);
    }

    @Override public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        ItemStack drop = new ItemStack(this);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof SuperChestBlockEntity chest) {
            if (chest.storedCount() > 0) {
                CompoundTag contents = new CompoundTag();
                contents.put("Key", chest.storedItem().save(params.getLevel().registryAccess()));
                contents.putInt("Count", chest.storedCount());
                drop.set(ModSuperStorage.CHEST_CONTENT.get(), CustomData.of(contents));
            }
            if (chest.voidMode()) drop.set(ModSuperStorage.CHEST_VOID_MODE.get(), true);
        }
        return List.of(drop);
    }

    public static BlockBehaviour.Properties storageProperties() {
        return BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops();
    }
}
