package dev.oriontech.neoforge.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** 한 플레이어를 따라다니는 입자 무리. 입자 슬롯 인덱스가 곧 패턴에서의 역할이다. */
public final class FogSwarm {
    public static final int MAX = 96;
    private static final int SPAWN_PER_TICK = 8;

    private final FogDotParticle[] slots = new FogDotParticle[MAX];
    private final RandomSource random = RandomSource.create();
    private final FogFooting footing = new FogFooting();
    private FogContext ctx;
    private long lastTick;

    public void update(LocalPlayer player, FogModeResolver.Resolved resolved) {
        ctx = FogContext.of(player, resolved, footing);
        lastTick = player.level().getGameTime();

        int want = wantCount();
        int spawned = 0;
        for (int i = 0; i < MAX; i++) {
            var cur = slots[i];
            // 밀도를 낮춰도 각 패턴의 앞쪽과 뒤쪽 역할을 고르게 남긴다.
            if (i * want % MAX >= want) {
                if (cur != null) { cur.detach(); slots[i] = null; }
                continue;
            }
            if (cur != null && cur.isAlive() && cur.recentlyTicked(lastTick)) continue;
            // 리소스 새로고침이나 입자 수 제한으로 엔진에서 빠져도 isAlive()는 true일 수 있다.
            if (cur != null) {
                cur.detach();
                slots[i] = null;
            }
            if (spawned >= SPAWN_PER_TICK) continue;
            spawn(player, i);
            spawned++;
        }
    }

    private int wantCount() {
        double factor = switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1.0;
            case DECREASED -> 0.6;
            case MINIMAL -> 0.3;
        };
        return (int) Math.round(MAX * FogConfig.DENSITY.get() * factor);
    }

    private void spawn(LocalPlayer p, int i) {
        Vec3 at = p.position().add((random.nextDouble() - 0.5) * 0.4, 0.8, (random.nextDouble() - 0.5) * 0.4);
        var particle = Minecraft.getInstance().particleEngine
                .createParticle(ModParticles.FOG_DOT.get(), at.x, at.y, at.z, 0, 0, 0);
        if (particle instanceof FogDotParticle dot) {
            dot.bind(this, i, lastTick);
            slots[i] = dot;
        }
    }

    public FogPatterns.Target targetFor(int index) { return FogPatterns.target(ctx, index); }

    /** 갱신이 3틱 이상 끊겼으면(플레이어 제거, 월드 이탈 등) 입자는 스스로 사라진다. */
    public boolean isStale() {
        var level = Minecraft.getInstance().level;
        return ctx == null || level == null || level.getGameTime() - lastTick > 3;
    }

    public void release() {
        for (int i = 0; i < MAX; i++) {
            if (slots[i] != null) { slots[i].detach(); slots[i] = null; }
        }
    }
}
