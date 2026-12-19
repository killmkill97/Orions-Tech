package dev.oriontech.neoforge.tank;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import dev.oriontech.neoforge.registry.ModTanks;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import java.util.List;

public final class FluidTankBlock extends BaseEntityBlock {
    public static final int STEEL_CAPACITY = 32_000;
    private final boolean creative;
    private final int capacity;
    public FluidTankBlock(Properties properties, boolean creative) { this(properties, creative, STEEL_CAPACITY); }
    public FluidTankBlock(Properties properties, boolean creative, int capacity) {
        super(properties);
        this.creative = creative;
        this.capacity = capacity;
    }
    public int capacity() { return capacity; }
    public static int itemCapacity(ItemStack stack) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem item)) return 0;
        if (item.getBlock() instanceof dev.oriontech.neoforge.superstorage.SuperTankBlock tank)
            return tank.tier().fluidCapacity();
        return item.getBlock() instanceof FluidTankBlock block && !block.creative ? block.capacity : 0;
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new FluidTankBlock(properties, creative, capacity));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidTankBlockEntity(ModTanks.TANK_ENTITY.get(), pos, state, creative);
    }
    @Override public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (!creative && params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof FluidTankBlockEntity tank) {
            ItemStack drop = new ItemStack(this);
            var fluid = tank.storedFluid();
            if (!fluid.isEmpty()) drop.set(ModTanks.CONTENT.get(), SimpleFluidContent.copyOf(fluid));
            return List.of(drop);
        }
        return super.getDrops(state, params);
    }
}
