package dev.oriontech.neoforge.block;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class BlackHoleBlock extends BaseEntityBlock {
    private static final MapCodec<BlackHoleBlock> CODEC = simpleCodec(BlackHoleBlock::new);
    public static final float DISC_RADIUS = 6;

    public BlackHoleBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<BlackHoleBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Anchor(pos, state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, ModBlocks.BLACK_HOLE_ENTITY.get(), Anchor::particles) : null;
    }

    public static final class Anchor extends BlockEntity {
        public Anchor(BlockPos pos, BlockState state) { super(ModBlocks.BLACK_HOLE_ENTITY.get(), pos, state); }

        private static void particles(Level level, BlockPos pos, BlockState state, Anchor anchor) {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
            if (!level.hasNearbyAlivePlayer(x, y, z, 32)) return;
            for (int i = 0; i < 3; i++) {
                float angle = level.random.nextFloat() * Mth.TWO_PI;
                float r = 3 + level.random.nextFloat() * (DISC_RADIUS - 3);
                float c = Mth.cos(angle), s = Mth.sin(angle);
                level.addParticle(ParticleTypes.SMALL_FLAME, x + c * r, y, z + s * r,
                        -0.25 * s - 0.08 * c, 0, 0.25 * c - 0.08 * s);
            }
        }
    }
}
