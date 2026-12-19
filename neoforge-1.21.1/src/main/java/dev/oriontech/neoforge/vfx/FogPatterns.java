package dev.oriontech.neoforge.vfx;

import net.minecraft.world.phys.Vec3;

/** 모드별 입자 목표 위치. 인덱스 범위마다 역할(받침판, 흐름, 패드, 주변 입자)이 정해져 있다. */
public final class FogPatterns {
    public record Target(Vec3 pos, float alpha, float size, boolean flow, boolean anchored) {
        Target(Vec3 pos, float alpha, float size, boolean flow) { this(pos, alpha, size, flow, false); }
    }

    private static final double TAU = Math.PI * 2;

    private FogPatterns() {}

    private static double fr(double x) { return x - Math.floor(x); }
    private static double s1(int i) { return fr(i * 0.6180339); }
    private static double s2(int i) { return fr(i * 0.7548777); }
    private static double s3(int i) { return fr(i * 0.5698403); }

    public static Target target(FogContext c, int i) {
        return switch (c.mode()) {
            case IDLE -> idle(c, i);
            case FLY -> fly(c, i);
            case AIR_WALK -> i < FogFooting.COUNT ? c.footing().target(c, i) : ambient(c, i);
            case WALL_CLIMB -> wall(c, i);
            case STEP -> step(c, i);
        };
    }

    /** 몸 주변을 느리게 도는 옅은 입자. */
    private static Target ambient(FogContext c, int i) {
        double a = s1(i) * TAU + c.time() * (0.25 + 0.5 * s2(i));
        double r = 0.55 + 0.5 * s3(i);
        Vec3 p = c.pos().add(Math.cos(a) * r, 0.9 + (s2(i) - 0.5) * 1.6, Math.sin(a) * r);
        return new Target(p, 0.25f, 0.018f, false);
    }

    private static Target ring(FogContext c, int i) {
        double a = s1(i) * TAU + c.time() * 0.8;
        double r = 0.38 + (i % 3) * 0.03;
        Vec3 p = c.pos().add(Math.cos(a) * r, 0.12 + Math.sin(a * 2 + c.time()) * 0.02, Math.sin(a) * r);
        return new Target(p, 0.9f, 0.026f, false);
    }

    private static Target idle(FogContext c, int i) {
        return i < 24 ? ring(c, i) : ambient(c, i);
    }

    private static Target fly(FogContext c, int i) {
        double t = c.time();
        if (i < 28) {
            int n = i < 8 ? 8 : 20, idx = i < 8 ? i : i - 8;
            double rad = i < 8 ? 0.25 : 0.5;
            double a = (double) idx / n * TAU + t * (i < 8 ? 0.6 : -0.6);
            Vec3 p = c.pos().add(Math.cos(a) * rad, -0.12 + Math.sin(a * 3 + t * 3) * 0.02, Math.sin(a) * rad);
            return new Target(p, 0.9f, 0.03f, false);
        }
        if (i < 68) {
            double u = fr(i * 0.618 + t * 0.9);
            Vec3 v = c.vel();
            double sp = v.length();
            Vec3 back = sp > 0.03 ? v.scale(-1 / sp) : new Vec3(0, -1, 0);
            double len = 0.6 + Math.min(3.0, sp * 8);
            Vec3 p1 = Math.abs(back.y) > 0.9 ? new Vec3(1, 0, 0) : back.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 p2 = back.cross(p1);
            Vec3 p = c.pos().add(0, 0.2, 0)
                    .add(back.scale(u * len))
                    .add(p1.scale(Math.sin(u * 10 + i) * 0.12 * u))
                    .add(p2.scale(Math.cos(u * 8 + i * 1.3) * 0.1 * u));
            return new Target(p, (float) (1 - u), 0.022f, true);
        }
        return ambient(c, i);
    }

    private static Target wall(FogContext c, int i) {
        Vec3 n = c.wallNormal();
        Vec3 s = new Vec3(-n.z, 0, n.x);
        double t = c.time();
        double ph = c.pos().y * 5.0, cc = Math.cos(ph);
        if (i < 24) {
            int g = i / 6;
            double sign = (g & 1) == 0 ? -1 : 1;
            double lat = sign * (g < 2 ? 0.22 : 0.15);
            double y = g < 2 ? 1.45 - sign * Math.sin(ph) * 0.22 : 0.3 + sign * Math.sin(ph) * 0.2;
            double w = switch (g) { case 0, 3 -> cc > 0 ? 1 : 0; default -> cc < 0 ? 1 : 0; };
            double a = s1(i) * TAU;
            Vec3 center = c.pos().add(n.scale(c.wallDistance() - 0.12 * (1 - w) * s2(i))).add(s.scale(lat)).add(0, y, 0);
            Vec3 p = center.add(s.scale(Math.cos(a) * 0.05 * (1.6 - w))).add(0, Math.sin(a) * (0.14 + (1 - w) * 0.1), 0);
            return new Target(p, (float) (0.45 + 0.55 * w), (float) (0.03 + 0.012 * w), false);
        }
        if (i < 56) {
            double u = fr(i * 0.37 + t * 0.55);
            Vec3 p = c.pos().add(n.scale(c.wallDistance())).add(s.scale(Math.sin(u * 9 + i) * 0.06)).add(0, -0.1 + u * 2.4, 0);
            return new Target(p, (float) Math.sin(Math.PI * u), 0.022f, true);
        }
        return ambient(c, i);
    }

    private static Target step(FogContext c, int i) {
        var st = c.step();
        if (st == null || i >= 40) return idle(c, i);
        int row = i / 5;
        int levels = Math.clamp((int)Math.ceil(st.height() * 2), 2, 8);
        double rise = st.height() * (1 + row * levels / 8) / levels;
        double along = -0.75 + 0.14 * row;
        double side = (i % 5 - 2) * 0.11;
        Vec3 dir = st.dir();
        Vec3 pos = st.start().add(dir.x * along - dir.z * side, rise + 0.04,
                dir.z * along + dir.x * side);
        float fade = Math.clamp((FogModeResolver.StepInfo.LIFETIME - c.stepAge()) / 5f, 0f, 1f);
        return new Target(pos, 0.9f * fade, 0.033f, false, true);
    }
}
