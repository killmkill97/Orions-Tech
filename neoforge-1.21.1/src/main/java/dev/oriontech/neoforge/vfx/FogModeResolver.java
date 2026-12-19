package dev.oriontech.neoforge.vfx;

import dev.oriontech.neoforge.suspensor.SuspensorMovement;
import dev.oriontech.neoforge.suspensor.SuspensorSettings;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 플레이어의 현재 상태에서 어떤 이펙트를 보여줄지 결정한다. 장치가 없으면 null. */
public final class FogModeResolver {
    public record StepInfo(Vec3 start, Vec3 dir, double height, int tick) {
        static final int LIFETIME = 12;
    }
    public record Resolved(FogMode mode, Vec3 wallNormal, @Nullable StepInfo step) {}

    private FogModeResolver() {}

    @Nullable
    public static Resolved resolve(Player player, @Nullable StepInfo step) {
        // PersonalSuspensorRuntime.before가 같은 틱에 인벤토리와 Curios를 이미 확인했다.
        if (!SuspensorMovement.active(player) || !player.isAlive() || player.isInvisible()) return null;
        var settings = SuspensorSettings.read(player);

        if (step != null && settings.step() > 0 && !player.getAbilities().flying) {
            return new Resolved(FogMode.STEP, Vec3.ZERO, step);
        }
        if (settings.wallClimb() && SuspensorMovement.wall(player)) {
            return new Resolved(FogMode.WALL_CLIMB, wallNormal(player), null);
        }
        if (settings.flight() && player.getAbilities().flying) {
            return new Resolved(FogMode.FLY, Vec3.ZERO, null);
        }
        if (settings.airWalk() && !player.getAbilities().flying && !player.isInWaterOrBubble()
                && !player.isInLava() && !player.isShiftKeyDown() && !hasGroundBelow(player)) {
            return new Resolved(FogMode.AIR_WALK, Vec3.ZERO, null);
        }
        return new Resolved(FogMode.IDLE, Vec3.ZERO, null);
    }

    private static boolean blocked(Player p, AABB box) {
        return p.level().getBlockCollisions(p, box).iterator().hasNext();
    }

    /** 실제 블록이 발 아래 0.6칸 안에 있는지. 가상 바닥은 블록 충돌이 아니므로 영향이 없다. */
    private static boolean hasGroundBelow(Player p) {
        AABB b = p.getBoundingBox();
        return blocked(p, new AABB(b.minX, b.minY - 0.6, b.minZ, b.maxX, b.minY, b.maxZ));
    }

    private static Vec3 wallNormal(Player p) {
        AABB box = p.getBoundingBox().deflate(0, 0.1, 0);
        for (Direction d : Direction.orderedByNearest(p)) {
            if (!d.getAxis().isHorizontal()) continue;
            if (blocked(p, box.move(d.getStepX() * 0.06, 0, d.getStepZ() * 0.06))) {
                return new Vec3(d.getStepX(), 0, d.getStepZ());
            }
        }
        return Vec3.directionFromRotation(0, p.getYRot());
    }
}
