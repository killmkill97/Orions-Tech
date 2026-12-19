package dev.oriontech.neoforge.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 스웜의 목표 위치로 스프링처럼 끌려가는 파란 점. 스웜에서 떨어지면 서서히 사라진다. */
public final class FogDotParticle extends TextureSheetParticle {
    private static final double K = 90, C = 14, DT = 0.05;

    @Nullable private FogSwarm swarm;
    private int index;
    private long lastTick;
    private float smoothAlpha;
    private boolean anchored;
    private Vec3 vel = Vec3.ZERO;

    FogDotParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        lifetime = Integer.MAX_VALUE;
        hasPhysics = false;
        alpha = 0;
        quadSize = 0.02f;
        if (random.nextInt(3) == 0) setColor(0.52f, 0.72f, 0.92f);
        else setColor(0.22f, 0.54f, 0.87f);
    }

    void bind(FogSwarm swarm, int index, long time) {
        this.swarm = swarm;
        this.index = index;
        lastTick = time;
    }
    boolean recentlyTicked(long time) { return time - lastTick <= 3; }
    void detach() { this.swarm = null; }

    @Override
    public void tick() {
        xo = x; yo = y; zo = z;
        age++;
        lastTick = level.getGameTime();
        if (swarm == null || swarm.isStale()) {
            smoothAlpha -= 0.12f;
            alpha = Math.max(0, smoothAlpha * nearFade());
            if (smoothAlpha <= 0) remove();
            return;
        }
        var t = swarm.targetFor(index);
        if (t.anchored()) {
            // 재배치되는 점은 발밑을 가로질러 미끄러지지 않게 새 위치에서 밝아진다.
            var at = t.pos();
            boolean moved = !anchored || x != at.x || z != at.z;
            setPos(at.x, at.y, at.z);
            if (moved) {
                xo = x; yo = y; zo = z;
                vel = Vec3.ZERO;
                smoothAlpha = 0;
            }
            anchored = true;
            smoothAlpha += (t.alpha() - smoothAlpha) * 0.65f;
            quadSize = t.size();
            alpha = smoothAlpha * nearFade();
            return;
        }
        Vec3 tp = t.pos().add(Math.sin(age * 0.35 + index * 1.7) * 0.006, Math.cos(age * 0.3 + index * 2.1) * 0.006, 0);

        if (anchored || tp.distanceToSqr(x, y, z) > (t.flow() ? 4.0 : 64.0)) {
            if (anchored) smoothAlpha = 0;
            anchored = false;
            setPos(tp.x, tp.y, tp.z);
            xo = x; yo = y; zo = z;
            vel = Vec3.ZERO;
        } else {
            Vec3 acc = tp.subtract(x, y, z).scale(K).subtract(vel.scale(C));
            vel = vel.add(acc.scale(DT));
            setPos(x + vel.x * DT, y + vel.y * DT, z + vel.z * DT);
        }
        smoothAlpha = t.flow() ? t.alpha() : smoothAlpha + (t.alpha() - smoothAlpha) * 0.3f;
        quadSize += (t.size() - quadSize) * 0.3f;
        alpha = smoothAlpha * nearFade();
    }

    /** 1인칭에서 카메라에 너무 가까운 입자는 시야를 가리지 않게 흐리게 한다. */
    private float nearFade() {
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (cam.isDetached()) return 1f;
        double d = Math.sqrt(cam.getPosition().distanceToSqr(x, y, z));
        return (float) Math.max(0, Math.min(1, (d - 0.35) / 0.6));
    }

    @Override
    public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

    @Override
    protected int getLightColor(float partialTick) { return LightTexture.FULL_BRIGHT; }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        public Provider(SpriteSet sprites) { this.sprites = sprites; }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z, double xd, double yd, double zd) {
            return new FogDotParticle(level, x, y, z, sprites);
        }
    }
}
