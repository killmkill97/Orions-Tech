package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.MultiblockValidator;
import dev.oriontech.neoforge.registry.ModLaserPrecisionBlocks;
import dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** Client-only, locally interpolated laser path for the precision laser engraver. */
public final class PrecisionLaserEngraverRenderer implements BlockEntityRenderer<ApiMachineControllerBlockEntity> {
    private static final BlockPos STRUCTURE_OFFSET = new BlockPos(2, 0, 0);
    private static final double[][] PATH = {
            {0.00, 0.00},
            {-0.27, -0.24}, {0.27, -0.24}, {0.27, 0.24}, {-0.27, 0.24},
            {-0.27, -0.12}, {0.13, -0.12}, {0.13, 0.12}, {-0.13, 0.12},
            {-0.13, 0.00}, {0.00, 0.00}
    };
    private static final double PATH_LENGTH = pathLength();
    private static final double SPEED_BLOCKS_PER_SECOND = 0.72;
    private static final double REIGNITE_EASE_TICKS = 2.0;
    private static final Map<ApiMachineControllerBlockEntity, Long> ACTIVE_SINCE = new WeakHashMap<>();

    public PrecisionLaserEngraverRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ApiMachineControllerBlockEntity controller, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        if (!(controller.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel level)
                || !(controller.getBlockState().getBlock() instanceof MachineControllerBlock machine)
                || !ModPrecisionLaserEngraver.ID.equals(machine.machineId())) {
            ACTIVE_SINCE.remove(controller);
            return;
        }
        if (!controller.getBlockState().getValue(MachineControllerBlock.ACTIVE)) {
            ACTIVE_SINCE.remove(controller);
            return;
        }
        long activeSince = ACTIVE_SINCE.computeIfAbsent(controller, ignored -> level.getGameTime());
        double turnOnProgress = Math.clamp((level.getGameTime() + partialTick - activeSince) / REIGNITE_EASE_TICKS, 0.0, 1.0);
        // Ease out quickly: most of the beam brightness returns in the first tick.
        double brightness = 1.0 - Math.pow(1.0 - turnOnProgress, 3.0);
        BeamPalette palette = paletteFor(controller.currentRecipeId());

        Direction facing = controller.getBlockState().getValue(MachineControllerBlock.FACING);
        BlockPos controllerPos = controller.getBlockPos();
        Anchors anchors = findAnchors(level, controllerPos, facing);
        if (anchors == null) return;
        BlockPos emitterPos = anchors.emitter();
        BlockPos pedestalPos = anchors.pedestal();

        Vec3 start = relativeCenter(emitterPos, controllerPos).add(0, -0.5, 0);
        Vec3 pedestalCenter = new Vec3(pedestalPos.getX() - controllerPos.getX() + 0.5,
                pedestalPos.getY() - controllerPos.getY() + 1.004,
                pedestalPos.getZ() - controllerPos.getZ() + 0.5);
        Vec3 xAxis = Vec3.atLowerCornerOf(facing.getClockWise().getNormal());
        Vec3 zAxis = Vec3.atLowerCornerOf(facing.getOpposite().getNormal());

        double elapsedTicks = Math.floorMod(level.getGameTime(), 20_000L) + partialTick;
        Vec3 endpoint = pedestalCenter.add(pathPoint(elapsedTicks * SPEED_BLOCKS_PER_SECOND / 20.0, xAxis, zAxis));
        Vec3 beam = endpoint.subtract(start);
        if (beam.lengthSqr() < 1.0e-8) return;

        Vec3 direction = beam.normalize();
        Vec3 cameraLocal = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .subtract(Vec3.atLowerCornerOf(controllerPos));
        Vec3 view = cameraLocal.subtract(start).normalize();
        Vec3 side = direction.cross(view);
        if (side.lengthSqr() < 1.0e-8) side = direction.cross(new Vec3(0, 0, 1));
        if (side.lengthSqr() < 1.0e-8) side = direction.cross(new Vec3(1, 0, 0));
        side = side.normalize();
        Vec3 otherSide = direction.cross(side).normalize();

        VertexConsumer beamVertices = buffers.getBuffer(RenderType.lightning());
        ribbon(beamVertices, pose, start, endpoint, side, 0.018, brighten(palette.outer(), brightness));
        ribbon(beamVertices, pose, start, endpoint, otherSide, 0.018, brighten(palette.outer(), brightness));
        ribbon(beamVertices, pose, start, endpoint, side, 0.008, brighten(palette.inner(), brightness));
        ribbon(beamVertices, pose, start, endpoint, otherSide, 0.008, brighten(palette.inner(), brightness));
        ribbon(beamVertices, pose, start, endpoint, side, 0.0025, brighten(palette.core(), brightness));
        ribbon(beamVertices, pose, start, endpoint, otherSide, 0.0025, brighten(palette.core(), brightness));
        contactRing(beamVertices, pose, endpoint, xAxis, zAxis, 0.035, 0.003, brighten(palette.contact(), brightness));
        contactRing(beamVertices, pose, endpoint, xAxis, zAxis, 0.012, 0.0025, brighten(palette.core(), brightness));

        // A crisp position-color line is the visible core; lightning ribbons add the soft halo.
        VertexConsumer core = buffers.getBuffer(RenderType.lines());
        line(core, pose, start, endpoint, brighten(palette.core(), brightness));
        line(core, pose, start.add(side.scale(0.006)), endpoint.add(side.scale(0.006)), brighten(palette.inner(), brightness));
        line(core, pose, start.add(side.scale(-0.006)), endpoint.add(side.scale(-0.006)), brighten(palette.inner(), brightness));
        line(core, pose, start.add(otherSide.scale(0.006)), endpoint.add(otherSide.scale(0.006)), brighten(palette.inner(), brightness));
        line(core, pose, start.add(otherSide.scale(-0.006)), endpoint.add(otherSide.scale(-0.006)), brighten(palette.inner(), brightness));
        contactRingLines(core, pose, endpoint, xAxis, zAxis, brighten(palette.contact(), brightness));
    }

    /** The beam glow stays visible even when its controller is outside the camera frustum. */
    @Override
    public boolean shouldRenderOffScreen(ApiMachineControllerBlockEntity controller) {
        return true;
    }

    /** Include the full machine, so visible beam segments keep the controller BE in the render list. */
    @Override
    public AABB getRenderBoundingBox(ApiMachineControllerBlockEntity controller) {
        BlockPos controllerPos = controller.getBlockPos();
        Direction facing = controller.getBlockState().getValue(MachineControllerBlock.FACING);
        BlockPos first = MultiblockValidator.toWorldPos(controllerPos, facing, STRUCTURE_OFFSET, 0, 0, 0);
        BlockPos last = MultiblockValidator.toWorldPos(controllerPos, facing, STRUCTURE_OFFSET, 4, 7, 3);
        int minX = Math.min(controllerPos.getX(), Math.min(first.getX(), last.getX()));
        int minY = Math.min(controllerPos.getY(), Math.min(first.getY(), last.getY()));
        int minZ = Math.min(controllerPos.getZ(), Math.min(first.getZ(), last.getZ()));
        int maxX = Math.max(controllerPos.getX(), Math.max(first.getX(), last.getX()));
        int maxY = Math.max(controllerPos.getY(), Math.max(first.getY(), last.getY()));
        int maxZ = Math.max(controllerPos.getZ(), Math.max(first.getZ(), last.getZ()));
        return new AABB(minX, minY, minZ, maxX + 1.0, maxY + 1.0, maxZ + 1.0).inflate(0.5);
    }

    private static BeamPalette paletteFor(String recipeId) {
        int tint = PrecisionLensColors.forRecipe(recipeId);
        return new BeamPalette(argb(tint, 0x70), argb(blendWhite(tint, 0.55), 0xE6),
                argb(blendWhite(tint, 0.88), 0xFF), argb(blendWhite(tint, 0.42), 0xFF));
    }

    private record BeamPalette(int outer, int inner, int core, int contact) {}

    private static int argb(int rgb, int alpha) {
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    private static int blendWhite(int rgb, double amount) {
        int red = (rgb >>> 16) & 0xFF;
        int green = (rgb >>> 8) & 0xFF;
        int blue = rgb & 0xFF;
        red = (int) Math.round(red + (255 - red) * amount);
        green = (int) Math.round(green + (255 - green) * amount);
        blue = (int) Math.round(blue + (255 - blue) * amount);
        return (red << 16) | (green << 8) | blue;
    }

    private static Anchors findAnchors(net.minecraft.client.multiplayer.ClientLevel level, BlockPos controller,
                                      Direction facing) {
        BlockPos expectedEmitter = MultiblockValidator.toWorldPos(controller, facing, STRUCTURE_OFFSET, 2, 7, 1);
        BlockPos expectedPedestal = MultiblockValidator.toWorldPos(controller, facing, STRUCTURE_OFFSET, 2, 0, 1);
        if (level.getBlockState(expectedEmitter).is(ModLaserPrecisionBlocks.PRECISION_LASER_EMITTER.get())
                && level.getBlockState(expectedPedestal).is(ModLaserPrecisionBlocks.PRECISION_PEDESTAL.get()))
            return new Anchors(expectedEmitter, expectedPedestal);

        Anchors nearest = null;
        int nearestScore = Integer.MAX_VALUE;
        // Fall back to locating the paired parts in their local structure footprint. This also
        // tolerates the layer ordering used by datapack definition variants on older saves.
        for (int y = -1; y <= 1; y++) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            BlockPos pedestal = controller.offset(x, y, z);
            if (!level.getBlockState(pedestal).is(ModLaserPrecisionBlocks.PRECISION_PEDESTAL.get())) continue;
            BlockPos emitter = pedestal.above(7);
            if (!level.getBlockState(emitter).is(ModLaserPrecisionBlocks.PRECISION_LASER_EMITTER.get())) continue;
            int score = x * x + y * y + z * z;
            if (score < nearestScore) {
                nearest = new Anchors(emitter, pedestal);
                nearestScore = score;
            }
        }
        return nearest;
    }

    private record Anchors(BlockPos emitter, BlockPos pedestal) {}

    private static Vec3 relativeCenter(BlockPos target, BlockPos origin) {
        return new Vec3(target.getX() - origin.getX() + 0.5,
                target.getY() - origin.getY() + 0.5,
                target.getZ() - origin.getZ() + 0.5);
    }

    private static Vec3 pathPoint(double distance, Vec3 xAxis, Vec3 zAxis) {
        double remaining = distance % PATH_LENGTH;
        for (int i = 0; i < PATH.length - 1; i++) {
            double dx = PATH[i + 1][0] - PATH[i][0];
            double dz = PATH[i + 1][1] - PATH[i][1];
            double segmentLength = Math.hypot(dx, dz);
            if (remaining <= segmentLength) {
                double t = segmentLength == 0 ? 0 : remaining / segmentLength;
                // Smoothly accelerate and decelerate on each straight waypoint segment.
                t = t * t * (3.0 - 2.0 * t);
                double x = PATH[i][0] + dx * t;
                double z = PATH[i][1] + dz * t;
                return xAxis.scale(x).add(zAxis.scale(z));
            }
            remaining -= segmentLength;
        }
        return xAxis.scale(PATH[0][0]).add(zAxis.scale(PATH[0][1]));
    }

    private static double pathLength() {
        double length = 0;
        for (int i = 0; i < PATH.length - 1; i++)
            length += Math.hypot(PATH[i + 1][0] - PATH[i][0], PATH[i + 1][1] - PATH[i][1]);
        return length;
    }

    private static int brighten(int color, double brightness) {
        int alpha = (int) Math.round(((color >>> 24) & 0xFF) * brightness);
        int red = (int) Math.round(((color >>> 16) & 0xFF) * brightness);
        int green = (int) Math.round(((color >>> 8) & 0xFF) * brightness);
        int blue = (int) Math.round((color & 0xFF) * brightness);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static void ribbon(VertexConsumer vertices, PoseStack pose, Vec3 start, Vec3 end,
                               Vec3 across, double halfWidth, int color) {
        Vec3 half = across.scale(halfWidth);
        vertices.addVertex(pose.last(), (float) (start.x + half.x), (float) (start.y + half.y), (float) (start.z + half.z)).setColor(color);
        vertices.addVertex(pose.last(), (float) (end.x + half.x), (float) (end.y + half.y), (float) (end.z + half.z)).setColor(color);
        vertices.addVertex(pose.last(), (float) (end.x - half.x), (float) (end.y - half.y), (float) (end.z - half.z)).setColor(color);
        vertices.addVertex(pose.last(), (float) (start.x - half.x), (float) (start.y - half.y), (float) (start.z - half.z)).setColor(color);
    }

    private static void contactRing(VertexConsumer vertices, PoseStack pose, Vec3 center,
                                    Vec3 xAxis, Vec3 zAxis, double radius, double halfWidth, int color) {
        final int segments = 16;
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2 * i / segments;
            double b = Math.PI * 2 * (i + 1) / segments;
            Vec3 from = center.add(xAxis.scale(Math.cos(a) * radius)).add(zAxis.scale(Math.sin(a) * radius));
            Vec3 to = center.add(xAxis.scale(Math.cos(b) * radius)).add(zAxis.scale(Math.sin(b) * radius));
            Vec3 radial = from.add(to).scale(0.5).subtract(center).normalize();
            ribbon(vertices, pose, from, to, radial, halfWidth, color);
        }
    }

    private static void line(VertexConsumer vertices, PoseStack pose, Vec3 from, Vec3 to, int color) {
        Vec3 normal = to.subtract(from).normalize();
        vertices.addVertex(pose.last(), (float) from.x, (float) from.y, (float) from.z)
                .setColor(color).setNormal(pose.last(), (float) normal.x, (float) normal.y, (float) normal.z);
        vertices.addVertex(pose.last(), (float) to.x, (float) to.y, (float) to.z)
                .setColor(color).setNormal(pose.last(), (float) normal.x, (float) normal.y, (float) normal.z);
    }

    private static void contactRingLines(VertexConsumer vertices, PoseStack pose, Vec3 center,
                                         Vec3 xAxis, Vec3 zAxis, int color) {
        final int segments = 16;
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2 * i / segments;
            double b = Math.PI * 2 * (i + 1) / segments;
            Vec3 from = center.add(xAxis.scale(Math.cos(a) * 0.035)).add(zAxis.scale(Math.sin(a) * 0.035));
            Vec3 to = center.add(xAxis.scale(Math.cos(b) * 0.035)).add(zAxis.scale(Math.sin(b) * 0.035));
            line(vertices, pose, from, to, color);
        }
    }
}
