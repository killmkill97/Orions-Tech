package dev.oriontech.neoforge.vfx;

import net.minecraft.world.phys.Vec3;

/** 공중 발판의 입자를 월드에 고정하고, 발밑을 벗어난 점만 진행 방향 앞쪽으로 넘긴다. */
final class FogFooting {
    static final int COUNT = 48;
    private static final double RADIUS = 0.62;
    private static final double RADIUS_SQ = RADIUS * RADIUS;
    private final Vec3[] anchors = new Vec3[COUNT];
    private Vec3 previous;

    void reset() { previous = null; }

    void update(Vec3 feet) {
        double dx = previous == null ? 0 : feet.x - previous.x;
        double dz = previous == null ? 0 : feet.z - previous.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (previous == null || distance >= RADIUS || Math.abs(feet.y - previous.y) > 0.55) {
            // 황금각으로 흩어 놓아 시선에 맞춰 회전하는 줄무늬가 생기지 않는다.
            for (int i = 0; i < COUNT; i++) {
                double angle = i * Math.PI * (3 - Math.sqrt(5));
                double r = RADIUS * Math.sqrt(((i * 29 % COUNT) + 0.5) / COUNT);
                anchors[i] = feet.add(r * Math.cos(angle), 0, r * Math.sin(angle));
            }
        } else if (distance > 0) {
            double ux = dx / distance, uz = dz / distance;
            for (int i = 0; i < COUNT; i++) {
                Vec3 anchor = anchors[i];
                double x = anchor.x - feet.x, z = anchor.z - feet.z;
                if (x * x + z * z <= RADIUS_SQ) continue;
                // 가로 위치를 유지한 채 원판의 같은 현을 따라 반대쪽 끝으로 재배치한다.
                double side = z * ux - x * uz;
                double half = Math.sqrt(Math.max(0, RADIUS_SQ - side * side));
                double along = x * ux + z * uz;
                double advance = half + along < 0 ? Math.min(distance, -half - along) : 0;
                double front = Math.max(0, half - advance);
                anchors[i] = feet.add(ux * front - uz * side, 0, uz * front + ux * side);
            }
        }
        previous = feet;
    }

    FogPatterns.Target target(FogContext c, int i) {
        Vec3 a = anchors[i];
        double x = a.x - c.pos().x, z = a.z - c.pos().z;
        double d = Math.sqrt(x * x + z * z);
        double ripple = Math.sin(d * 9 - c.time() * 10) * (0.006 + c.limbAmp() * 0.022);
        float weight = (float)Math.clamp(1 - d / RADIUS, 0, 1);
        Vec3 pos = new Vec3(a.x, c.pos().y - 0.065 + ripple, a.z);
        return new FogPatterns.Target(pos, 0.28f + 0.72f * weight, 0.023f + 0.023f * weight, false, true);
    }
}
