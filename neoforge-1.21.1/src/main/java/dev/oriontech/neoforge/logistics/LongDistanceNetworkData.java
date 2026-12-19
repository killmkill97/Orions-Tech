package dev.oriontech.neoforge.logistics;

import dev.oriontech.neoforge.itempipe.ItemPipeNetworks;
import dev.oriontech.neoforge.pipe.PipeNetworks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.*;

/**
 * 장거리 링크의 정적 토폴로지. 청크가 언로드되어도 노드 주소만 보존하고,
 * Capability/BlockEntity는 상대 터미널이 실제 로드된 경우에만 조회한다.
 */
public final class LongDistanceNetworkData extends SavedData {
    public record Network(List<BlockPos> terminals, int nodeCount, List<Long> nodes) {}

    private final LongDistanceKind kind;
    // Both directions live in the same dimension save, even when the other end is unloaded.
    private final Map<Long, Long> pairs = new HashMap<>();
    private final Map<Long, UUID> selections = new HashMap<>();
    private final Set<Long> pipes = new HashSet<>();
    private final Set<Long> terminals = new HashSet<>();
    private final Map<Long, Network> componentCache = new HashMap<>();
    private final Map<Long, Boolean> portConflicts = new HashMap<>();
    private final Set<Long> recentlyAffectedTerminals = new HashSet<>();
    private final Map<Long, Set<Long>> terminalsByChunk = new HashMap<>();
    private boolean terminalChunkIndexBuilt;

    private LongDistanceNetworkData(LongDistanceKind kind) { this.kind = kind; }

    public static LongDistanceNetworkData get(ServerLevel level, boolean items) {
        return get(level, items ? LongDistanceKind.ITEM : LongDistanceKind.FLUID);
    }

    public static LongDistanceNetworkData get(ServerLevel level, LongDistanceKind kind) {
        String key = "orionstech_long_distance_" + kind.id + "_network";
        return level.getDataStorage().computeIfAbsent(new Factory<>(() -> new LongDistanceNetworkData(kind),
                (tag, registries) -> load(tag, kind)), key);
    }

    private static LongDistanceNetworkData load(CompoundTag tag, LongDistanceKind kind) {
        var data = new LongDistanceNetworkData(kind);
        for (long p : tag.getLongArray("Pipes")) data.pipes.add(p);
        for (long p : tag.getLongArray("Terminals")) data.terminals.add(p);
        if (kind == LongDistanceKind.INTEGRATED) {
            long[] links = tag.getLongArray("Pairs");
            for (int i = 0; i + 1 < links.length; i += 2) {
                long a = links[i], b = links[i + 1];
                if (a == b || !data.terminals.contains(a) || !data.terminals.contains(b)
                        || data.pairs.containsKey(a) || data.pairs.containsKey(b)) continue;
                data.pairs.put(a, b);
                data.pairs.put(b, a);
            }
            long[] tokens = tag.getLongArray("Selections");
            for (int i = 0; i + 2 < tokens.length; i += 3)
                if (data.terminals.contains(tokens[i]) && !data.pairs.containsKey(tokens[i]))
                    data.selections.put(tokens[i], new UUID(tokens[i+1], tokens[i+2]));
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putLongArray("Pipes", pipes.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("Terminals", terminals.stream().mapToLong(Long::longValue).toArray());
        if (kind == LongDistanceKind.INTEGRATED) {
            long[] links = new long[pairs.size()];
            int i = 0;
            for (var entry : pairs.entrySet()) {
                if (entry.getKey() > entry.getValue()) continue;
                links[i++] = entry.getKey();
                links[i++] = entry.getValue();
            }
            tag.putLongArray("Pairs", links);
            long[] tokens = new long[selections.size() * 3];
            i = 0;
            for (var entry : selections.entrySet()) {
                tokens[i++] = entry.getKey();
                tokens[i++] = entry.getValue().getMostSignificantBits();
                tokens[i++] = entry.getValue().getLeastSignificantBits();
            }
            tag.putLongArray("Selections", tokens);
        }
        return tag;
    }

    boolean hasPipe(BlockPos pos) { return pipes.contains(pos.asLong()); }

    private int lineMask(BlockPos terminal) {
        int mask = 0;
        for (Direction side : Direction.values()) if (hasPipe(terminal.relative(side))) mask |= 1 << side.ordinal();
        return mask;
    }

    boolean overloaded(ServerLevel level, BlockPos terminal) {
        return portConflicts.computeIfAbsent(terminal.asLong(), ignored ->
                Integer.bitCount(lineMask(terminal)) > 1 || TerminalPorts.multipleLocal(level, terminal, kind));
    }

    // 일반 파이프만 바뀌어도 반대편에서 만든 경로와 통합형의 다른 자원 경로를 함께 갱신한다.
    void portsChanged(ServerLevel level, BlockPos terminal) {
        long key = terminal.asLong();
        portConflicts.remove(key);
        invalidatePipes(level, terminal);
        if (kind == LongDistanceKind.INTEGRATED) {
            BlockPos peer = partner(terminal);
            if (peer != null) invalidatePipes(level, peer);
        } else {
            var cached = componentCache.get(key);
            if (cached == null || cached.terminals().size() != 2) return;
            var ends = cached.terminals();
            invalidatePipes(level, ends.get(0).equals(terminal) ? ends.get(1) : ends.get(0));
        }
    }

    public void set(BlockPos pos, boolean terminal, boolean present) {
        long key = pos.asLong();
        Set<Long> target = terminal ? terminals : pipes;
        Set<Network> affectedNetworks = Collections.newSetFromMap(new IdentityHashMap<>());
        Network at = networkAt(pos);
        if (at.nodeCount() > 0) affectedNetworks.add(at);
        recentlyAffectedTerminals.clear();
        collectTerminals(at, recentlyAffectedTerminals);
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            Network adjacent = networkAt(neighbor);
            if (adjacent.nodeCount() > 0) affectedNetworks.add(adjacent);
            collectTerminals(adjacent, recentlyAffectedTerminals);
            // 중복 수송선을 제거하면 남은 한 면의 망에 터미널이 다시 합류한다.
            if (!terminal && terminals.contains(neighbor.asLong())) {
                portConflicts.remove(neighbor.asLong());
                for (Direction side : Direction.values()) {
                    Network other = componentCache.get(neighbor.relative(side).asLong());
                    if (other != null && affectedNetworks.add(other)) collectTerminals(other, recentlyAffectedTerminals);
                }
            }
        }
        boolean changed = present ? target.add(key) : target.remove(key);
        if (!changed) return;
        if (terminal && !present) {
            selections.remove(key);
            Long partner = pairs.remove(key);
            if (partner != null) {
                pairs.remove(partner);
                recentlyAffectedTerminals.add(partner);
            }
        }
        for (Network network : affectedNetworks)
            for (long member : network.nodes()) componentCache.remove(member, network);
        if (terminal) { portConflicts.remove(key); terminalsByChunk.clear(); terminalChunkIndexBuilt = false; }
        if (terminal && present) recentlyAffectedTerminals.add(key);
        collectTerminals(networkAt(pos), recentlyAffectedTerminals);
        setDirty();
    }

    private static void collectTerminals(Network network, Set<Long> into) {
        for (BlockPos terminal : network.terminals()) into.add(terminal.asLong());
    }

    public Network networkAt(BlockPos pos) {
        long key = pos.asLong();
        Network cached = componentCache.get(key);
        if (cached != null) return cached;
        if (!pipes.contains(key) && !terminals.contains(key)) return new Network(List.of(), 0, List.of());
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        ArrayList<BlockPos> ends = new ArrayList<>();
        queue.add(key); seen.add(key);
        while (!queue.isEmpty()) {
            long current = queue.removeFirst();
            BlockPos at = BlockPos.of(current);
            boolean terminal = terminals.contains(current);
            if (terminal) ends.add(at);
            int ports = terminal ? lineMask(at) : 0;
            if (Integer.bitCount(ports) > 1) continue;
            for (Direction direction : Direction.values()) {
                BlockPos next = at.relative(direction);
                long adjacent = next.asLong();
                if (pipes.contains(adjacent)) {
                    if (terminal && ports != (1 << direction.ordinal())) continue;
                } else if (terminals.contains(adjacent)) {
                    int nextPorts = lineMask(next);
                    if (terminal ? Integer.bitCount(nextPorts) > 1 : nextPorts != (1 << direction.getOpposite().ordinal())) continue;
                } else continue;
                if (seen.add(adjacent)) queue.addLast(adjacent);
            }
        }
        Network result = new Network(List.copyOf(ends), seen.size(), List.copyOf(seen));
        for (long member : seen) componentCache.put(member, result);
        return result;
    }

    UUID select(BlockPos terminal) {
        long pos = terminal.asLong();
        if (kind != LongDistanceKind.INTEGRATED || !terminals.contains(pos) || pairs.containsKey(pos)) return null;
        return selections.computeIfAbsent(pos, ignored -> {
            setDirty();
            return UUID.randomUUID();
        });
    }

    public BlockPos partner(BlockPos terminal) {
        Long peer = pairs.get(terminal.asLong());
        return peer == null ? null : BlockPos.of(peer);
    }

    public boolean connected(BlockPos a, BlockPos b) {
        return terminals.contains(a.asLong()) && terminals.contains(b.asLong()) && networkAt(a) == networkAt(b);
    }

    enum LinkResult { LINKED, SAME, STALE, SEPARATE }

    LinkResult link(ServerLevel level, BlockPos first, UUID token, BlockPos second) {
        long a = first.asLong(), b = second.asLong();
        if (a == b) return LinkResult.SAME;
        if (kind != LongDistanceKind.INTEGRATED || token == null || !token.equals(selections.get(a))
                || pairs.containsKey(a) || pairs.containsKey(b) || !terminals.contains(b)) return LinkResult.STALE;
        if (!connected(first, second)) return LinkResult.SEPARATE;
        selections.remove(a);
        selections.remove(b);
        pairs.put(a, b);
        pairs.put(b, a);
        setDirty();
        refresh(level, first);
        refresh(level, second);
        return LinkResult.LINKED;
    }

    public boolean unlink(ServerLevel level, BlockPos terminal) {
        Long partner = pairs.remove(terminal.asLong());
        if (partner == null) return false;
        pairs.remove(partner);
        setDirty();
        refresh(level, terminal);
        refresh(level, BlockPos.of(partner));
        return true;
    }

    public BlockPos loadedPeer(ServerLevel level, BlockPos terminal) {
        BlockPos peer;
        if (kind == LongDistanceKind.INTEGRATED) {
            peer = partner(terminal);
            if (peer == null || !connected(terminal, peer)) return null;
        } else {
            var ends = networkAt(terminal).terminals();
            if (ends.size() != 2) return null;
            peer = ends.get(0).equals(terminal) ? ends.get(1) : ends.get(0);
        }
        if (!level.hasChunkAt(terminal) || !level.hasChunkAt(peer)
                || !LongDistanceTerminalBlock.isTerminal(level.getBlockState(peer), kind)
                || overloaded(level, terminal) || overloaded(level, peer)) return null;
        return peer;
    }

    // Both graph invalidators include the six neighbors and never query the world.
    private void invalidatePipes(ServerLevel level, BlockPos terminal) {
        if (kind.items()) ItemPipeNetworks.changed(level, terminal);
        if (kind.fluids()) PipeNetworks.changed(level, terminal);
    }

    private void refresh(ServerLevel level, BlockPos terminal) {
        invalidatePipes(level, terminal);
        if (level.hasChunkAt(terminal)) level.invalidateCapabilities(terminal);
    }

    public void topologyChanged(ServerLevel level, BlockPos changed) {
        // 해당 연결 성분에 닿은 일반 파이프만 캐시를 비운다. 다른 장거리 네트워크는 훑지 않는다.
        Set<Long> affected = new HashSet<>(recentlyAffectedTerminals);
        collectTerminals(networkAt(changed), affected);
        for (long encoded : affected) refresh(level, BlockPos.of(encoded));
        recentlyAffectedTerminals.clear();
    }

    private void refreshTerminalsInChunk(ServerLevel level, int chunkX, int chunkZ) {
        if (!terminalChunkIndexBuilt) {
            terminalsByChunk.clear();
            for (long encoded : terminals) {
                BlockPos terminal = BlockPos.of(encoded);
                // 청크 경계 너머의 일반 파이프도 중복 판정에 영향을 준다.
                indexTerminal(terminal, encoded);
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos adjacent = terminal.relative(side);
                    if ((adjacent.getX() >> 4) != (terminal.getX() >> 4) || (adjacent.getZ() >> 4) != (terminal.getZ() >> 4))
                        indexTerminal(adjacent, encoded);
                }
            }
            terminalChunkIndexBuilt = true;
        }
        long chunk = net.minecraft.world.level.ChunkPos.asLong(chunkX, chunkZ);
        for (long encoded : terminalsByChunk.getOrDefault(chunk, Set.of())) {
            portsChanged(level, BlockPos.of(encoded));
        }
    }

    private void indexTerminal(BlockPos pos, long encoded) {
        long chunk = net.minecraft.world.level.ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        terminalsByChunk.computeIfAbsent(chunk, ignored -> new HashSet<>()).add(encoded);
    }

    private static void chunkChanged(ChunkEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var chunk = event.getChunk().getPos();
        // 언로드와 로드는 구조 변경이 아니다. 해당 터미널에 닿는 OT 파이프 그래프만 재구성한다.
        get(level, true).refreshTerminalsInChunk(level, chunk.x, chunk.z);
        get(level, false).refreshTerminalsInChunk(level, chunk.x, chunk.z);
        get(level, LongDistanceKind.INTEGRATED).refreshTerminalsInChunk(level, chunk.x, chunk.z);
    }
    public static void chunkLoad(ChunkEvent.Load event) { chunkChanged(event); }
    public static void chunkUnload(ChunkEvent.Unload event) { chunkChanged(event); }

    public boolean isItems() { return kind.items(); }
}
