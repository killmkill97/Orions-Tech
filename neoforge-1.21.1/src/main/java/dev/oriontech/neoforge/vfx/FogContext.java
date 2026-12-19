package dev.oriontech.neoforge.vfx;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 한 틱 동안 모든 입자가 공유하는 기준값. */
public record FogContext(FogMode mode, Vec3 pos, Vec3 vel, double time, float limbAmp,
                         Vec3 wallNormal, double wallDistance, FogFooting footing,
                         FogModeResolver.StepInfo step, int stepAge) {

    static FogContext of(Player p, FogModeResolver.Resolved r, FogFooting footing) {
        if (r.mode() == FogMode.AIR_WALK) footing.update(p.position());
        else footing.reset();
        return new FogContext(r.mode(), p.position(), p.getDeltaMovement(), p.tickCount / 20.0,
                Math.min(1f, p.walkAnimation.speed()), r.wallNormal(), Math.max(0, p.getBbWidth() * 0.5 - 0.055),
                footing, r.step(), r.step() == null ? 0 : p.tickCount - r.step().tick());
    }
}
