package dev.oriontech.neoforge.fluid;

import net.minecraft.core.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.fluids.FluidType;
import java.util.function.Supplier;

/** 탱크·해치·파이프 전용 액체. 대응 유체 블록/흐르는 변종을 등록하지 않는다. */
public final class StoredLiquid extends Fluid {
    private final Supplier<? extends FluidType> type;
    private final Supplier<? extends Item> bucket;
    public StoredLiquid(Supplier<? extends FluidType> type, Supplier<? extends Item> bucket) { this.type=type; this.bucket=bucket; }
    @Override public FluidType getFluidType() { return type.get(); }
    @Override public Item getBucket() { return bucket.get(); }
    @Override protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid other, Direction side) { return false; }
    @Override protected Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState state) { return Vec3.ZERO; }
    @Override public int getTickDelay(LevelReader level) { return 5; }
    @Override protected float getExplosionResistance() { return 100; }
    @Override public float getHeight(FluidState state, BlockGetter level, BlockPos pos) { return 1; }
    @Override public float getOwnHeight(FluidState state) { return 1; }
    @Override protected BlockState createLegacyBlock(FluidState state) { return Blocks.AIR.defaultBlockState(); }
    @Override public boolean isSource(FluidState state) { return true; }
    @Override public int getAmount(FluidState state) { return 8; }
    @Override public VoxelShape getShape(FluidState state, BlockGetter level, BlockPos pos) { return Shapes.empty(); }
}
