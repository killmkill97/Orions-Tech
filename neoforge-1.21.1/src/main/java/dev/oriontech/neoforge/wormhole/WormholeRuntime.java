package dev.oriontech.neoforge.wormhole;

import dev.oriontech.neoforge.registry.ModWormholes;
import dev.oriontech.neoforge.bubble.BubbleRuntime;
import dev.spacedcore.space.OrbitDimensions;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.*;

public final class WormholeRuntime {
    private static final double TRANSIT_RADIUS = 1.0D;
    private static final double TRANSIT_QUERY_RADIUS = 3.0D;
    private static final Map<MinecraftServer, State> SERVERS = new WeakHashMap<>();

    private static final class State {
        final Map<WormholeData.Address, WormholeBlockEntity> loaded = new HashMap<>();
        final Map<WormholeData.Address, Set<UUID>> inside = new HashMap<>();
        final Set<WormholeData.Address> dirty = new HashSet<>(), removing = new HashSet<>();
    }

    private static State state(ServerLevel level) {
        return SERVERS.computeIfAbsent(level.getServer(), s -> new State());
    }

    public static void loaded(ServerLevel level, WormholeBlockEntity be) {
        var address = new WormholeData.Address(level.dimension().location(), be.getBlockPos());
        var end = WormholeData.get(level).at(address);
        if (end == null) {
            level.scheduleTick(be.getBlockPos(), ModWormholes.BLOCK.get(), 1);
            return;
        }
        state(level).loaded.put(address, be);
        be.bind(end, WormholeData.get(level).peer(end));
        changed(level, address.center());
    }

    public static void unloaded(ServerLevel level, WormholeBlockEntity be) {
        var s = SERVERS.get(level.getServer());
        if (s == null) return;
        var address = new WormholeData.Address(level.dimension().location(), be.getBlockPos());
        s.loaded.remove(address, be);
        s.dirty.add(address);
    }

    public static void changed(ServerLevel level, BlockPos center) {
        state(level).dirty.add(new WormholeData.Address(level.dimension().location(), center));
    }

    public static boolean place(UseOnContext context) {
        var level = (ServerLevel) context.getLevel();
        var player = context.getPlayer();
        var stack = context.getItemInHand();
        var pair = WormholeItem.pair(stack);
        if (pair == null) {
            message(player, "unpaired");
            return false;
        }
        var center = context.getClickedPos().relative(context.getClickedFace(), 2);
        var data = WormholeData.get(level);
        if (!data.canBind(pair)) {
            message(player, "full");
            return false;
        }
        for (var cursor : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (!level.hasChunkAt(cursor) || !level.getWorldBorder().isWithinBounds(cursor) || level.isOutsideBuildHeight(cursor)) {
                message(player, "space");
                return false;
            }
            var existing = level.getBlockState(cursor);
            if (!existing.isAir() && (!existing.canBeReplaced() || !existing.getFluidState().isEmpty())) {
                message(player, "space");
                return false;
            }
            if (!player.mayUseItemAt(cursor, context.getClickedFace(), stack)) {
                message(player, "space");
                return false;
            }
        }
        var address = new WormholeData.Address(level.dimension().location(), center);
        var end = data.bind(pair, address, player.getDirection().getOpposite(), 3);
        // 주소를 먼저 기록하여 배치 중 이웃 갱신이 정상 블록을 고아로 판단하지 않게 한다.
        for (var cursor : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            var offset = cursor.subtract(center);
            level.setBlock(cursor, ModWormholes.BLOCK.get().defaultBlockState().setValue(WormholeBlock.X, offset.getX() + 2).setValue(WormholeBlock.Y, offset.getY() + 2).setValue(WormholeBlock.Z, offset.getZ() + 2), 2);
        }
        if (level.getBlockEntity(center) instanceof WormholeBlockEntity be) {
            be.bind(end, data.peer(end));
            loaded(level, be);
        }
        for (var cursor : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1)))
            level.updateNeighborsAt(cursor, ModWormholes.BLOCK.get());
        if (!player.isCreative()) stack.shrink(1);
        changed(level, center);
        return true;
    }

    public static void destroy(ServerLevel level, BlockPos center, boolean drop) {
        var s = state(level);
        var address = new WormholeData.Address(level.dimension().location(), center);
        if (!s.removing.add(address)) return;
        try {
            var end = WormholeData.get(level).remove(address);
            if (end == null) return;
            s.inside.remove(address);
            s.dirty.add(address);
            var peer = WormholeData.get(level).peer(end);
            if (peer != null) s.dirty.add(peer.address());
            int r = end.size() / 2;
            for (var cursor : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r)))
                if (level.hasChunkAt(cursor) && level.getBlockState(cursor).getBlock() instanceof WormholeBlock && WormholeBlock.center(level.getBlockState(cursor), cursor).equals(center))
                    level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 3);
            if (drop) {
                var item = new ItemStack(ModWormholes.ITEM.get());
                WormholeItem.pair(item, end.pair());
                net.minecraft.world.level.block.Block.popResource(level, center, item);
            }
        } finally {
            s.removing.remove(address);
        }
    }

    public static void rotate(ServerLevel level, BlockPos center, Player player, Direction front) {
        if (front.getAxis() == Direction.Axis.Y) {
            message(player, "horizontal");
            return;
        }
        var data = WormholeData.get(level);
        var address = new WormholeData.Address(level.dimension().location(), center);
        var end = data.at(address);
        if (end == null) return;
        var peer = data.peer(end);
        // 미로드된 반대편은 안전하게 연결 여부를 확인할 수 없으므로 회전을 거절한다.
        if (connected(level, end) || peer != null && (level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, peer.address().dimension())) == null || !canRotatePeer(level, peer))) {
            message(player, "connected");
            return;
        }
        var next = data.rotate(address, front);
        if (level.getBlockEntity(center) instanceof WormholeBlockEntity be) be.bind(next, data.peer(next));
        changed(level, center);
    }

    private static boolean canRotatePeer(ServerLevel level, WormholeData.End peer) {
        var target = level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, peer.address().dimension()));
        return target != null && WormholeLinks.loaded(target, peer) && !connected(target, peer);
    }

    private static boolean connected(ServerLevel level, WormholeData.End end) {
        for (var p : end.frame().ports()) {
            var pos = end.frame().outside(p);
            if (!level.hasChunkAt(pos)) return true;
            var block = level.getBlockState(pos).getBlock();
            if (block instanceof dev.gridengineering.block.WireBlock || block instanceof dev.oriontech.neoforge.pipe.PipeBlock || block instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock)
                return true;
        }
        return false;
    }

    private static void message(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.orionstech.wormhole." + key), true);
    }

    public static void chunkLoad(ChunkEvent.Load event) {
        chunk(event);
    }

    public static void chunkUnload(ChunkEvent.Unload event) {
        chunk(event);
    }

    private static void chunk(ChunkEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            if (event instanceof ChunkEvent.Load) {
                var chunkData = event.getChunk();
                var cp = chunkData.getPos();
                var sections = chunkData.getSections();
                for (int i = 0; i < sections.length; i++) {
                    var section = sections[i];
                    if (section == null || !section.maybeHas(st -> st.getBlock() instanceof WormholeBlock)) continue;
                    int bottom = chunkData.getMinBuildHeight() + i * 16;
                    for (int y = 0; y < 16; y++)
                        for (int z = 0; z < 16; z++)
                            for (int x = 0; x < 16; x++) {
                                var st = section.getBlockState(x, y, z);
                                if (!(st.getBlock() instanceof WormholeBlock)) continue;
                                var pos = new BlockPos(cp.getMinBlockX() + x, bottom + y, cp.getMinBlockZ() + z);
                                if (WormholeData.get(level).at(new WormholeData.Address(level.dimension().location(), WormholeBlock.center(st, pos))) == null)
                                    level.scheduleTick(pos, ModWormholes.BLOCK.get(), 1);
                            }
                }
            }
            var s = SERVERS.get(level.getServer());
            if (s == null) {
                if (event instanceof ChunkEvent.Unload && event.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk)
                    WormholePower.unloadGridWires(level, chunk);
                return;
            }
            WormholePower.changed(level);
            var chunk = event.getChunk().getPos();
            for (var end : WormholeData.get(level).ends())
                if (end.address().dimension().equals(level.dimension().location()) && Math.abs((end.address().center().getX() >> 4) - chunk.x) <= 1 && Math.abs((end.address().center().getZ() >> 4) - chunk.z) <= 1)
                    s.dirty.add(end.address());
        }
    }

    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            WormholePower.clear(level);
            var s = SERVERS.get(level.getServer());
            if (s != null) {
                s.loaded.keySet().removeIf(a -> a.dimension().equals(level.dimension().location()));
                if (level == level.getServer().overworld()) SERVERS.remove(level.getServer());
            }
        }
    }

    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        var s = SERVERS.get(level.getServer());
        if (s == null) return;
        if (!s.dirty.isEmpty()) {
            var affected = new HashSet<WormholeLinks.Node>();
            var dirty = new HashSet<>(s.dirty);
            s.dirty.clear();
            var data = WormholeData.get(level);
            for (var a : List.copyOf(dirty)) {
                var end = data.at(a);
                if (end != null) {
                    var peer = data.peer(end);
                    if (peer != null) dirty.add(peer.address());
                }
            }
            for (var address : dirty) {
                var target = level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, address.dimension()));
                if (target == null) continue;
                var end = data.at(address);
                var be = s.loaded.get(address);
                if (be != null && end != null) be.bind(end, data.peer(end));
                if (be != null && end != null) topology(target, be);
                var frame = end == null ? new WormholeFrame(address.center(), Direction.NORTH, 3) : end.frame();
                for (var port : frame.ports()) {
                    var pos = frame.outside(port);
                    affected.add(new WormholeLinks.Node(target, pos));
                    if (!target.hasChunkAt(pos)) continue;
                    var block = target.getBlockState(pos).getBlock();
                    if (block instanceof dev.oriontech.neoforge.pipe.PipeBlock) target.scheduleTick(pos, block, 1);
                    else if (block instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock)
                        target.scheduleTick(pos, block, 1);
                    target.neighborChanged(pos, ModWormholes.BLOCK.get(), frame.surface(port));
                }
            }
            for (var node : affected) WormholePower.changed(node.level(), node.pos());
            dev.oriontech.neoforge.pipe.PipeNetworks.wormholesChanged(level, affected);
            dev.oriontech.neoforge.itempipe.ItemPipeNetworks.wormholesChanged(level, affected);
        }
        for (var be : List.copyOf(s.loaded.values()))
            if (!be.isRemoved() && be.end() != null && be.peer() != null && be.getLevel() instanceof ServerLevel source && source.shouldTickBlocksAt(be.getBlockPos())) {
                var end = be.end();
                var center = Vec3.atCenterOf(end.address().center());
                double radius = TRANSIT_RADIUS;
                var previous = s.inside.getOrDefault(end.address(), Set.of());
                var present = new HashSet<UUID>();
                for (var entity : source.getEntities((Entity) null, new AABB(center, center).inflate(TRANSIT_QUERY_RADIUS), e -> e.isAlive() && !e.isSpectator() && !e.isPassenger())) {
                    if (!touchesTransitZone(entity, center, radius)) continue;
                    present.add(entity.getUUID());
                    if (previous.contains(entity.getUUID()) || entity.getPersistentData().getLong("OTWormholeUntil") > level.getGameTime())
                        continue;
                    travel(source, entity, end, be.peer());
                }
                s.inside.put(end.address(), present);
            }
    }

    private static boolean touchesTransitZone(Entity entity, Vec3 center, double radius) {
        var box = entity.getBoundingBox();
        double x = Math.max(box.minX, Math.min(center.x, box.maxX));
        double y = Math.max(box.minY, Math.min(center.y, box.maxY));
        double z = Math.max(box.minZ, Math.min(center.z, box.maxZ));
        return center.distanceToSqr(x, y, z) <= radius * radius;
    }

    private static void topology(ServerLevel level, WormholeBlockEntity be) {
        var end = be.end();
        var peer = be.peer();
        boolean ready = false;
        long mask = 0;
        if (peer != null) {
            var target = level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, peer.address().dimension()));
            ready = target != null && WormholeLinks.loaded(target, peer);
        }
        if (ready) for (var port : end.frame().ports()) {
            var pos = end.frame().outside(port);
            var toward = end.frame().normal(port.face()).getOpposite();
            if (!level.hasChunkAt(pos)) continue;
            var link = WormholeLinks.remote(level, pos, toward);
            if (link == null) continue;
            var local = level.getBlockState(pos);
            var remote = link.target().level().getBlockState(link.target().pos());
            boolean linked = false;
            if (local.getBlock() instanceof dev.gridengineering.block.WireBlock && remote.getBlock() instanceof dev.gridengineering.block.WireBlock)
                linked = dev.gridengineering.block.WireBlock.isConnected(local, toward) && dev.gridengineering.block.WireBlock.isConnected(remote, link.face());
            if (local.getBlock() instanceof dev.oriontech.neoforge.pipe.PipeBlock && remote.getBlock() instanceof dev.oriontech.neoforge.pipe.PipeBlock)
                linked = dev.oriontech.neoforge.pipe.PipeBlock.port(local, toward) != dev.oriontech.neoforge.pipe.PipePort.NONE && dev.oriontech.neoforge.pipe.PipeBlock.port(remote, link.face()) != dev.oriontech.neoforge.pipe.PipePort.NONE;
            if (local.getBlock() instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock && remote.getBlock() instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock)
                linked = dev.oriontech.neoforge.itempipe.ItemPipeBlock.port(local, toward) != dev.oriontech.neoforge.pipe.PipePort.NONE && dev.oriontech.neoforge.itempipe.ItemPipeBlock.port(remote, link.face()) != dev.oriontech.neoforge.pipe.PipePort.NONE;
            if (linked)
                mask |= 1L << (port.face().ordinal() * end.size() * end.size() + port.u() * end.size() + port.v());
        }
        be.topology(ready, mask);
    }

    // Only an actual view or transit may open a dormant orbit. Network probes stay load-free.
    static ServerLevel openDestination(ServerLevel source, WormholeData.End peer) {
        var server = source.getServer();
        var key = ResourceKey.create(Registries.DIMENSION, peer.address().dimension());
        var target = server.getLevel(key);
        if (target == null && OrbitDimensions.isOrbit(key)) target = OrbitDimensions.ensure(server, key);
        if (target == null) return null;
        var center = peer.address().center();
        target.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(center), 2, center);
        return target;
    }

    private static void travel(ServerLevel source, Entity root, WormholeData.End from, WormholeData.End to) {
        var target = openDestination(source, to);
        if (target == null) return;
        var center = to.address().center();
        target.getChunk(center);
        if (!WormholeLinks.loaded(target, to)) return;
        var origin = Vec3.atCenterOf(from.address().center());
        var sourcePosition = root.position();
        float sourceYaw = root.getYRot(), sourcePitch = root.getXRot();
        var destination = Vec3.atCenterOf(center);
        var offset = from.frame().transformVector(sourcePosition.subtract(origin), to.frame());
        var point = destination.add(offset);
        var tree = root.getSelfAndPassengers().toList();
        for (var e : tree) {
            var p = point.add(from.frame().transformVector(e.position().subtract(sourcePosition), to.frame()));
            var box = e.getBoundingBox().move(p.subtract(e.position()));
            if (!target.getWorldBorder().isWithinBounds(box) || !target.noCollision(e, box) || !BubbleRuntime.allowsWormholeArrival(target, e, p)) {
                if (root instanceof Player player) message(player, "blocked");
                root.getPersistentData().putLong("OTWormholeUntil", source.getGameTime() + 20);
                return;
            }
        }
        // 차원 이동의 바닐라 승객 처리를 사용하여 중복 엔티티 생성을 피한다.
        for (var e : tree) e.getPersistentData().putLong("OTWormholeUntil", source.getGameTime() + 40);
        float yaw = root.getYRot() + to.front().toYRot() - from.front().toYRot();
        state(source).inside.computeIfAbsent(to.address(), a -> new HashSet<>()).add(root.getUUID());
        Entity moved = root.changeDimension(new DimensionTransition(target, point, from.frame().transformVector(root.getDeltaMovement(), to.frame()), yaw, sourcePitch, DimensionTransition.DO_NOTHING));
        if (moved == null) return;
        if (moved instanceof ServerPlayer player)
            BubbleRuntime.wormholeArrival(player, source.dimension().location(), sourcePosition, sourceYaw, sourcePitch, target, point);
        playTransitEffects(source, origin, target, destination);
    }

    private static void playTransitEffects(ServerLevel source, Vec3 from, ServerLevel target, Vec3 to) {
        float sourcePitch = .85F + source.getRandom().nextFloat() * .3F, targetPitch = .85F + target.getRandom().nextFloat() * .3F;
        source.playSound(null, from.x, from.y, from.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, .75F, sourcePitch);
        source.sendParticles(ParticleTypes.PORTAL, from.x, from.y, from.z, 32, .45, .6, .45, .18);
        target.playSound(null, to.x, to.y, to.z, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, .75F, targetPitch);
        target.sendParticles(ParticleTypes.REVERSE_PORTAL, to.x, to.y, to.z, 32, .45, .6, .45, .12);
    }

    private WormholeRuntime() {
    }
}
