package dev.oriontech.neoforge.machine;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/** 기계 한 블록만 제거하고 시청각 효과를 전송한다. 실제 월드 폭발은 생성하지 않는다. */
public final class MachineDestruction {
    private MachineDestruction() {}

    public static void destroy(BlockEntity machine) {
        if (machine.isRemoved() || !(machine.getLevel() instanceof ServerLevel level)) return;
        var pos = machine.getBlockPos();
        // 오래된 전력/유체 핸들러의 반복 호출로 효과가 중복되거나 새 블록이 제거되지 않게 한다.
        if (level.getBlockEntity(pos) != machine || !level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) return;
        double x = pos.getX() + .5, y = pos.getY() + .5, z = pos.getZ() + .5;
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0, 0, 0, 0);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1F, 1F);
    }
}
