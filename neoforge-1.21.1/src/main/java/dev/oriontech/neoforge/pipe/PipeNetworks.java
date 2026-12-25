package dev.oriontech.neoforge.pipe;

import dev.oriontech.neoforge.itempipe.*;
import dev.oriontech.neoforge.pipe.PrecisionValve.ValveEntity;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import java.util.*;
import dev.oriontech.neoforge.wormhole.*;
import net.minecraft.server.MinecraftServer;

/** 서버 차원별 캐시. 일반 파이프는 틱/BE 없이 토폴로지 안에서만 존재한다. */
public final class PipeNetworks {
    private static final Map<MinecraftServer, Runtime> LEVELS = new WeakHashMap<>();
    private PipeNetworks() {}
    private static Runtime runtime(ServerLevel level) { return LEVELS.computeIfAbsent(level.getServer(), server -> new Runtime(server.overworld())); }
    public static void activate(ServerLevel level, PipeBlockEntity pipe) {
        Runtime r = runtime(level);
        pipe.extracting = PipeBlock.extracting(level,pipe.getBlockPos(),pipe.getBlockState());
        if (r.sources.put(r.space.id(level, pipe.getBlockPos()), pipe) != pipe) r.sourcesChanged = true;
        changed(level, pipe.getBlockPos());
    }
    public static void deactivate(ServerLevel level, PipeBlockEntity pipe) {
        Runtime r = LEVELS.get(level.getServer());
        if (r != null && r.sources.remove(r.space.id(level, pipe.getBlockPos()), pipe)) r.sourcesChanged = true;
    }
    public static void changed(ServerLevel level, BlockPos pos) {
        Runtime r = LEVELS.get(level.getServer());
        if (r != null) {
            r.invalidate(r.byPosition.get(r.space.known(level,pos)));
            for (Direction d : Direction.values()) r.invalidate(r.byPosition.get(r.space.known(level,pos.relative(d))));
        }
    }
    public static void valveChanged(ServerLevel level,BlockPos pos) {
        var runtime=LEVELS.get(level.getServer());
        if(runtime==null)return;
        var network=runtime.byPosition.get(runtime.space.known(level,pos));
        if(network==null)return;
        network.graph.clearRoutes();
        network.refreshSinks=true;
    }
    public static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel server && server==server.getServer().overworld()) {
            Runtime r = LEVELS.get(server.getServer()); if (r != null) r.tick();
        }
    }
    public static void chunkLoad(ChunkEvent.Load event) { chunkChanged(event); }
    public static void chunkUnload(ChunkEvent.Unload event) { chunkChanged(event); }
    private static void chunkChanged(ChunkEvent event) {
        if (!(event.getLevel() instanceof ServerLevel server)) return;
        Runtime r = LEVELS.get(server.getServer()); if (r == null) return;
        ChunkPos pos = event.getChunk().getPos();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            Set<Network> networks = r.byChunk.get(r.space.knownChunk(server,pos.x + dx,pos.z + dz));
            if (networks != null) for (Network network : List.copyOf(networks)) r.invalidate(network);
        }
    }
    public static void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel server)) return;
        Runtime r = LEVELS.get(server.getServer());
        if (r != null) {
            for (Network network : new LinkedHashSet<>(r.byPosition.values())) r.invalidate(network);
            if (r.sources.values().removeIf(be -> be.getLevel() == server)) r.sourcesChanged = true;
        }
        if (server == server.getServer().overworld()) LEVELS.remove(server.getServer());
    }
    public static int celsius(FluidStack fluid) {
        return PipeThermal.celsius(fluid.getFluidType().getTemperature(fluid));
    }
    public static float damage(int celsius) {
        return PipeThermal.damage(celsius);
    }

    private record Endpoint(ServerLevel level,BlockPos pipe, BlockPos tank, Direction face, PipePort mode,
                            BlockCapabilityCache<IFluidHandler, Direction> capability) {}
    private record FluidKey(net.minecraft.world.level.material.Fluid fluid,net.minecraft.core.component.DataComponentPatch data) {}
    private static final class Network {
        PipeGraph graph;
        final Map<Integer,ValveEntity> valves=new HashMap<>();
        boolean refreshSinks;
        PipeGraph.Filter filter(FluidStack stack) {
            if(valves.isEmpty())return null;
            return new PipeGraph.Filter(new FluidKey(stack.getFluid(),stack.getComponents().asPatch()),segment->{
                var valve=valves.get(segment);
                return valve==null||valve.allows(stack);
            });
        }
        final List<Endpoint> endpoints = new ArrayList<>();
        final List<Endpoint> outputs = new ArrayList<>();
        final Map<Long, List<Endpoint>> inputs = new HashMap<>();
        final Set<Long> chunks = new HashSet<>();
        final Map<Long, Integer> received = new HashMap<>();
        final List<Destination> sinks=new ArrayList<>();
        final Map<Long,List<Destination>> ordered=new HashMap<>();
        ItemPipeGraph distances;
        final List<SinkPool> pools = new ArrayList<>();
        long receivedTick = Long.MIN_VALUE;
        boolean valid = true;
    }
    private record Destination(Endpoint endpoint,int priority,int distance) implements ItemPipeRouting.Target {}
    private static final class SinkPool {
        final FluidStack fluid;
        final Set<Endpoint> rejected=new HashSet<>();
        SinkPool(FluidStack fluid) { this.fluid=fluid.copyWithAmount(1); }
    }
    private record Candidate(Endpoint endpoint, IFluidHandler handler, PipeGraph.Route route,
                             int amount, boolean overheating) {}
    private record Leak(ServerLevel level,BlockPos pos, long start, int temperature) {}

    private static final class Runtime {
        final ServerLevel level;
        final NetworkSpace space=new NetworkSpace();
        final Map<Long, PipeBlockEntity> sources = new LinkedHashMap<>();
        PipeBlockEntity[] activeSources = new PipeBlockEntity[0];
        boolean sourcesChanged;
        final Map<Long, Network> byPosition = new HashMap<>();
        final Map<Long, Set<Network>> byChunk = new HashMap<>();
        final List<Leak> leaks = new ArrayList<>();
        final Set<WormholeLinks.Node> pendingRefresh=new HashSet<>();
        final Map<Long, Integer> changedUsage = new HashMap<>();
        long changedUsageTick = Long.MIN_VALUE;
        Runtime(ServerLevel level) { this.level = level; }

        void invalidate(Network network) {
            if (network == null || !network.valid) return;
            network.valid = false;
            long tick = level.getGameTime();
            if (changedUsageTick != tick) { changedUsage.clear(); changedUsageTick = tick; }
            if (network.graph != null) for (PipeGraph.Segment segment : network.graph.segments) {
                int used = segment.used(tick);
                if (used > 0) for (long pos : segment.positions) changedUsage.merge(pos, used, Math::max);
            }
            if (network.graph == null) return;
            for (long pos : network.graph.membership.keySet()) byPosition.remove(pos, network);
            for (long chunk : network.chunks) {
                Set<Network> set = byChunk.get(chunk);
                if (set != null) { set.remove(network); if (set.isEmpty()) byChunk.remove(chunk); }
            }
        }

        Network network(BlockPos start){return network(level,start);}
        Network network(ServerLevel sourceLevel,BlockPos start) {
            long first=space.id(sourceLevel,start);Network existing=byPosition.get(first);
            if(existing!=null&&existing.valid)return existing;
            Network network=new Network();Map<Long,PipeGraph.Node> nodes=new LinkedHashMap<>();Set<Long> seen=new HashSet<>();
            var valves=new HashMap<Long,ValveEntity>();
            var queue=new ArrayDeque<WormholeLinks.Node>();queue.add(new WormholeLinks.Node(sourceLevel,start));seen.add(first);
            while(!queue.isEmpty()){
                var node=queue.removeFirst();var level=node.level();var pos=node.pos();long key=space.id(node);
                if(!level.hasChunkAt(pos))continue;
                var state=level.getBlockState(pos);
                var pipe=state.getBlock() instanceof PipeBlock p?p:null;
                if(pipe==null) {
                    if(!(level.getBlockEntity(pos) instanceof ValveEntity valve)||valve.items())continue;
                    valve.sample();
                    valves.put(key,valve);
                }
                invalidate(byPosition.get(key));network.chunks.add(space.chunk(level,pos.getX()>>4,pos.getZ()>>4));
                var neighbors=new ArrayList<Long>();boolean terminal=pipe==null||pipe.needsBlockEntity(state);
                for(var d:Direction.values()){
                    if(pipe==null && !PrecisionValve.port(state,d))continue;
                    var next=pos.relative(d);if(!level.hasChunkAt(next))continue;
                    var adjacent=level.getBlockState(next);
                    if(adjacent.getBlock() instanceof PipeBlock || adjacent.getBlock() instanceof PrecisionValve){
                        if(!PipeConnections.linked(state,adjacent,d))continue;
                        long id=space.id(level,next);neighbors.add(id);if(seen.add(id))queue.add(new WormholeLinks.Node(level,next));
                    }else if(pipe==null){
                        if(d!=state.getValue(FACING))continue;
                        var face=d.getOpposite();
                        var cache=BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK,level,next,face,()->network.valid,()->invalidate(network));
                        if(cache.getCapability()!=null){
                            var endpoint=new Endpoint(level,pos,next,face,PipePort.OUTPUT,cache);
                            network.endpoints.add(endpoint);
                            network.outputs.add(endpoint);
                        }
                    }else if(dev.oriontech.neoforge.logistics.LongDistanceTerminalBlock.isTerminal(level.getBlockState(next),false)){
                        terminal=true;
                        if(PipeBlock.port(state,d)!=PipePort.NONE){
                            var face=d.getOpposite();
                            var cache=BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK,level,next,face,()->network.valid,()->{invalidate(network);pendingRefresh.add(new WormholeLinks.Node(level,pos));});
                            if(cache.getCapability()!=null){
                                var endpoint=new Endpoint(level,pos,next,face,PipeConnections.mode(level,pos,state,d),cache);network.endpoints.add(endpoint);
                                if(endpoint.mode==PipePort.INPUT)network.inputs.computeIfAbsent(key,ignored->new ArrayList<>()).add(endpoint);else network.outputs.add(endpoint);
                            }
                            var peer=dev.oriontech.neoforge.logistics.LongDistanceTerminalBlock.loadedPeer(level,next);
                            if(peer!=null)for(var remoteFace:Direction.values()){
                                var remotePipe=peer.relative(remoteFace);
                                if(!level.hasChunkAt(remotePipe)||!(level.getBlockState(remotePipe).getBlock() instanceof PipeBlock))continue;
                                var remoteState=level.getBlockState(remotePipe);
                                if(PipeBlock.port(remoteState,remoteFace.getOpposite())==PipePort.NONE)continue;
                                long id=space.id(level,remotePipe);neighbors.add(id);if(seen.add(id))queue.add(new WormholeLinks.Node(level,remotePipe));
                            }
                        }
                    }else if(WormholeLinks.surface(level,next,d.getOpposite())){
                        terminal=true;if(PipeBlock.port(state,d)==PipePort.NONE)continue;var link=WormholeLinks.remote(level,pos,d);
                        if(link!=null&&link.target().level().getBlockState(link.target().pos()).getBlock() instanceof PipeBlock&&PipeBlock.port(link.target().level().getBlockState(link.target().pos()),link.face())!=PipePort.NONE){long id=space.id(link.target());neighbors.add(id);if(seen.add(id))queue.add(link.target());}
                    }else{
                        var face=d.getOpposite();var cache=BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK,level,next,face,()->network.valid,()->{invalidate(network);pendingRefresh.add(new WormholeLinks.Node(level,pos));});
                        var handler=cache.getCapability();if(handler!=null&&PipeBlock.port(state,d)!=PipePort.NONE){
                            terminal=true;var endpoint=new Endpoint(level,pos,next,face,PipeConnections.mode(level,pos,state,d),cache);network.endpoints.add(endpoint);
                            if(endpoint.mode==PipePort.INPUT)network.inputs.computeIfAbsent(key,ignored->new ArrayList<>()).add(endpoint);else network.outputs.add(endpoint);
                        }
                    }
                }
                nodes.put(key,pipe==null
                        ?new PipeGraph.Node(key,"valve",Integer.MAX_VALUE,Integer.MAX_VALUE,true,neighbors)
                        :new PipeGraph.Node(key,pipe.id(),pipe.rate(),pipe.material.maximumCelsius(),terminal,neighbors));
            }
            network.graph=PipeGraph.build(nodes);
            valves.forEach((key,valve)->network.valves.put(network.graph.membership.get(key),valve));
            refreshSinks(network);
            if(network.endpoints.stream().anyMatch(e -> e.mode==PipePort.INPUT && pump(e)!=null
                    && pump(e).distribution!=RobotArmSettings.Distribution.P2C)) {
                var edges=new HashMap<Long,List<Long>>();
                nodes.forEach((id,node)->edges.put(id,node.neighbors()));
                network.distances=new ItemPipeGraph(edges);
            }
            if(changedUsageTick==level.getGameTime())network.graph.restoreUsage(changedUsage,changedUsageTick);
            for(long pos:nodes.keySet())byPosition.put(pos,network);
            for(long chunk:network.chunks)byChunk.computeIfAbsent(chunk,ignored->new HashSet<>()).add(network);
            return network;
        }

        void refreshSinks(Network network) {
            network.sinks.clear();
            network.ordered.clear();
            network.pools.clear();
            for(var endpoint:network.outputs) {
                var pump=pump(endpoint);
                network.sinks.add(new Destination(endpoint,pump==null?0:pump.priority,0));
            }
            network.sinks.sort(Comparator.comparingInt(Destination::priority).reversed());
            network.refreshSinks=false;
        }

        void tick() {
            long tick = level.getGameTime();
            if(!pendingRefresh.isEmpty()){var pending=List.copyOf(pendingRefresh);pendingRefresh.clear();for(var n:pending)if(n.level().hasChunkAt(n.pos()))n.level().scheduleTick(n.pos(),n.level().getBlockState(n.pos()).getBlock(),1);}
            // 시작 순서를 회전하여 하나의 추출기가 공유 구간 전체를 독점하지 않게 한다.
            if (sourcesChanged) {
                activeSources = sources.values().toArray(PipeBlockEntity[]::new);
                sourcesChanged = false;
            }
            PipeBlockEntity[] active = activeSources;
            int index = active.length == 0 ? 0 : Math.floorMod(tick, active.length);
            for (int visited = 0; visited < active.length; visited++) {
                PipeBlockEntity source = active[index];
                if (++index == active.length) index = 0;
                var level=(ServerLevel)source.getLevel();if(level==null)continue;
                BlockPos pos = source.getBlockPos();
                if (source.isRemoved() || !level.hasChunkAt(pos) || !level.shouldTickBlocksAt(pos)) continue;
                if (!(level.getBlockState(pos).getBlock() instanceof PipeBlock pipe)) continue;
                boolean extracting = source.extracting;
                if (source.fluid().isEmpty() && !extracting && source.hasPumps()) continue;
                Network network = network(level,pos);
                if(network.refreshSinks)refreshSinks(network);
                if (network.receivedTick != tick) { network.receivedTick = tick; network.received.clear(); network.pools.clear(); }
                if (extracting) intake(network, source, pipe);
                if (source.isRemoved()) continue;
                if (!source.fluid().isEmpty()) transfer(network, source, tick);
                if (!source.isRemoved() && !source.hasPumps() && source.fluid().isEmpty()
                        && !extracting && level.getBlockState(pos).getValue(PipeBlock.BUFFERED)) {
                    level.setBlock(pos, level.getBlockState(pos).setValue(PipeBlock.BUFFERED, false), 3);
                    level.removeBlockEntity(pos);
                    changed(level, pos);
                }
            }
            for (Iterator<Leak> iterator = leaks.iterator(); iterator.hasNext();) {
                Leak leak = iterator.next();var level=leak.level;
                long age = tick - leak.start;
                if (age >= 100) { iterator.remove(); continue; }
                if (!level.hasChunkAt(leak.pos)) continue;
                if (age % 5 == 0) level.sendParticles(ParticleTypes.CLOUD, leak.pos.getX() + .5,
                        leak.pos.getY() + .5, leak.pos.getZ() + .5, 12, 1.6, 1.6, 1.6, .025);
                if (age % 20 == 0) {
                    AABB box = new AABB(leak.pos).inflate(2); // 중심 블록을 포함한 정확한 5×5×5 영역
                    for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box)) {
                        entity.hurt(level.damageSources().hotFloor(), damage(leak.temperature));
                    }
                }
            }
        }

        RobotArmSettings pump(Endpoint e) {
            var entity=e.level.getBlockEntity(e.pipe);
            if(entity instanceof ValveEntity valve)return valve.selected();
            return entity instanceof PipeBlockEntity be ? be.pump(e.face.getOpposite()) : null;
        }
        List<Destination> ordered(Network n,long key) {
            if(n.distances==null)return n.sinks;
            return n.ordered.computeIfAbsent(key,id->{
                var distance=n.distances.distances(id);
                var list=new ArrayList<Destination>();
                for(var d:n.sinks)list.add(new Destination(d.endpoint,d.priority,
                        distance.getOrDefault(space.id(d.endpoint.level,d.endpoint.pipe),Integer.MAX_VALUE)));
                n.distances.releaseDistances(id);
                list.sort(Comparator.comparingInt(Destination::priority).reversed().thenComparingInt(Destination::distance));
                return list;
            });
        }

        // Do not fill the extraction buffer with a blocked fluid ahead of a usable tank.
        FluidStack preview(Network network,Endpoint source,IFluidHandler tank,RobotArmSettings pump,int limit) {
            if(pump==null && network.valves.isEmpty())return tank.drain(limit,IFluidHandler.FluidAction.SIMULATE);
            for(int i=0;i<tank.getTanks();i++) {
                var fluid=tank.getFluidInTank(i);
                if(fluid.isEmpty() || pump!=null&&!pump.allows(fluid))continue;
                var available=tank.drain(fluid.copyWithAmount(limit),IFluidHandler.FluidAction.SIMULATE);
                if(available.isEmpty())continue;
                if(!network.valves.isEmpty()) {
                    var graph=network.graph;
                    long id=space.id(source.level,source.pipe);
                    int from=graph.membership.get(id);
                    var filter=network.filter(available);
                    int remaining=available.getAmount();
                    sinks: for(var sink:network.sinks) {
                        var endpoint=sink.endpoint;
                        for(var input:network.inputs.get(id))
                            if(input.level==endpoint.level && input.tank.equals(endpoint.tank))continue sinks;
                        int to=graph.membership.get(space.id(endpoint.level,endpoint.pipe));
                        if(!graph.hasThermalRoute(from,to,Integer.MIN_VALUE,level.getGameTime(),filter))continue;
                        var target=endpoint.capability.getCapability();
                        if(target!=null)remaining-=fill(sink,target,available.copyWithAmount(remaining),IFluidHandler.FluidAction.SIMULATE);
                        if(remaining<=0)break;
                    }
                    if(remaining>0)available=available.copyWithAmount(available.getAmount()-remaining);
                }
                if(!available.isEmpty() && (pump==null||pump.transfer.ticks==0 || !pump.transfer.exact || available.getAmount()>=limit))return available;
            }
            return FluidStack.EMPTY;
        }
        void intakePump(Network network, PipeBlockEntity source, PipeBlock pipe, ServerLevel level) {
            // 한 배치가 전부 빠질 때까지 그 면의 필터와 분배 설정을 유지한다.
            if(!source.fluid().isEmpty())return;
            var inputs=network.inputs.getOrDefault(space.id(level,source.getBlockPos()),List.of());
            long tick=this.level.getGameTime();
            for(int offset=0;offset<inputs.size() && network.valid;offset++) {
                var endpoint=inputs.get((offset+source.nextFace)%inputs.size());
                var face=endpoint.face.getOpposite();
                int index=face.ordinal();
                var pump=source.pump(face);
                if(tick<source.nextTransfer[index])continue;
                if(pump!=null && pump.transfer.ticks>0) {
                    source.nextTransfer[index]=tick+pump.transfer.ticks;
                    source.setChanged();
                }
                var tank=endpoint.capability.getCapability();
                if(tank==null)continue;
                int limit=pump==null?pipe.rate():pump.transfer.batch(pipe.rate(),pump.tier,true);
                var simulated=preview(network,endpoint,tank,pump,limit);
                if(simulated.isEmpty()||!network.valid)continue;
                var actual=tank.drain(simulated.copyWithAmount(Math.min(limit,simulated.getAmount())),IFluidHandler.FluidAction.EXECUTE);
                if(actual.isEmpty())continue;
                source.sourceFace=face;
                source.nextFace=(source.nextFace+offset+1)%inputs.size();
                source.store(actual);
                int temperature=celsius(actual);
                if(temperature>pipe.material.maximumCelsius())burst(level,source.getBlockPos(),temperature);
                return;
            }
        }
        void intake(Network network, PipeBlockEntity source, PipeBlock pipe) {
            if(source.hasPumps() || !network.valves.isEmpty()) {
                intakePump(network,source,pipe,(ServerLevel)source.getLevel());
                return;
            }
            source.sourceFace=null;
            var level=(ServerLevel)source.getLevel();
            int remaining = Math.min(pipe.rate(), Math.max(PipeBlockEntity.CAPACITY,pipe.rate()) - source.fluid().getAmount());
            if (remaining <= 0) return;
            for (Endpoint endpoint : network.inputs.getOrDefault(space.id(level,source.getBlockPos()), List.of())) {
                IFluidHandler tank = endpoint.capability.getCapability();
                if (tank == null) continue;
                FluidStack simulated = source.fluid().isEmpty() ? tank.drain(remaining, IFluidHandler.FluidAction.SIMULATE)
                        : tank.drain(source.fluid().copyWithAmount(remaining), IFluidHandler.FluidAction.SIMULATE);
                if (simulated.isEmpty()) continue;
                FluidStack actual = tank.drain(simulated.copyWithAmount(Math.min(remaining, simulated.getAmount())), IFluidHandler.FluidAction.EXECUTE);
                if (actual.isEmpty()) continue;
                source.store(actual);
                remaining -= actual.getAmount();
                int temperature = celsius(actual);
                if (temperature > pipe.material.maximumCelsius()) {
                    burst(level,source.getBlockPos(), temperature); return;
                }
                if (remaining <= 0) return;
            }
        }

        void transfer(Network network, PipeBlockEntity source, long tick) {
            var level=(ServerLevel)source.getLevel();
            PipeGraph graph = network.graph;
            Integer from = graph.membership.get(space.id(level,source.getBlockPos()));
            if (from == null || !network.valid) return;
            Set<Endpoint> failed = new HashSet<>();
            Set<WormholeLinks.Node> ownTanks = new HashSet<>();
            for (Endpoint e : network.inputs.getOrDefault(space.id(level,source.getBlockPos()), List.of())) ownTanks.add(new WormholeLinks.Node(e.level,e.tank));
            SinkPool pool = network.pools.stream().filter(p -> FluidStack.isSameFluidSameComponents(p.fluid, source.fluid()))
                    .findFirst().orElse(null);
            if (pool == null) { pool=new SinkPool(source.fluid());network.pools.add(pool); }
            var rejected=pool.rejected;
            var pump=source.pump(source.sourceFace);
            int face=source.sourceFace==null?0:source.sourceFace.ordinal();
            var algorithm=pump==null?RobotArmSettings.Distribution.P2C:pump.distribution;
            int rate=graph.segments.get(from).rate;
            int boost=pump==null?0:TransferSettings.rate(rate,pump.tier,true)-rate;
            var destinations=algorithm==RobotArmSettings.Distribution.P2C ? network.sinks : ordered(network,space.id(level,source.getBlockPos()));
            var filter=network.filter(source.fluid());
            while(!source.fluid().isEmpty() && network.valid && graph.segments.get(from).remaining(tick)+boost>0) {
                int temperature=celsius(source.fluid());
                var candidates=new IdentityHashMap<Destination,Candidate>(2);
                var selected=ItemPipeRouting.select(destinations,algorithm,source.cursors[face],level.random,d->{
                    Endpoint endpoint=d.endpoint;
                    if(!network.valid||failed.contains(endpoint)||rejected.contains(endpoint)
                            ||ownTanks.contains(new WormholeLinks.Node(endpoint.level,endpoint.tank)))return false;
                    var tank=endpoint.capability.getCapability();
                    if(tank==null||!network.valid)return false;
                    int to=graph.membership.get(space.id(endpoint.level,endpoint.pipe));
                    boolean safe=graph.hasThermalRoute(from,to,temperature,tick,filter);
                    var path=graph.route(from,to,safe?temperature:Integer.MIN_VALUE,tick,boost,filter);
                    if(path==null)return false;
                    int max=Math.min(source.fluid().getAmount(),graph.remaining(path,tick,boost));
                    int accepted=fill(d,tank,source.fluid().copyWithAmount(max),IFluidHandler.FluidAction.SIMULATE);
                    if(accepted<=0){rejected.add(endpoint);return false;}
                    candidates.put(d,new Candidate(endpoint,tank,path,Math.min(max,accepted),!safe));
                    return true;
                },d->{
                    var c=candidates.get(d);
                    return c.overheating ? Double.POSITIVE_INFINITY : load(c.handler,source.fluid(),
                            network.received.getOrDefault(space.id(c.endpoint.level,c.endpoint.tank),0));
                });
                if(selected.target()==null || !network.valid)break;
                var destination=selected.target();
                var candidate=candidates.get(destination);
                source.cursors[face]=selected.nextCursor();
                if (candidate.overheating) {
                    long failedPos = graph.firstOverheated(candidate.route, temperature, space.id(level,source.getBlockPos()));
                    // 파괴점까지 실제로 통과한 경로에만 대역폭을 계상한다.
                    int end = candidate.route.segments().indexOf(graph.membership.get(failedPos));
                    PipeGraph.Route prefix = new PipeGraph.Route(candidate.route.segments().subList(0, end + 1));
                    graph.consume(prefix, tick, candidate.amount,boost);
                    source.consume(candidate.amount);
                    burst(space.node(failedPos).level(),space.node(failedPos).pos(), temperature); break;
                }
                int delivered = PipeDelivery.transfer(source.fluid().getAmount(), candidate.amount,
                        offered -> fill(destination,candidate.handler,source.fluid().copyWithAmount(offered), IFluidHandler.FluidAction.SIMULATE),
                        offered -> fill(destination,candidate.handler,source.fluid().copyWithAmount(offered), IFluidHandler.FluidAction.EXECUTE),
                        actual -> {
                            source.consume(actual);
                            graph.consume(candidate.route, tick, actual,boost);
                        });
                if (delivered <= 0) { failed.add(candidate.endpoint); continue; }
                network.received.merge(space.id(candidate.endpoint.level,candidate.endpoint.tank), delivered, Integer::sum);
            }
        }

        int fill(Destination destination,IFluidHandler handler,FluidStack offered,IFluidHandler.FluidAction action) {
            // 배출 펌프와 무관하게 실제 도착 면의 현재 규칙으로 시뮬레이션과 주입을 모두 제한한다.
            var input=pump(destination.endpoint);
            if(input==null)return handler.fill(offered,action);
            return input.allows(offered)?input.transfer.fill(handler,offered,action):0;
        }

        long load(IFluidHandler tank, FluidStack fluid, int received) {
            long stored = 0, capacity = 0;
            for (int i = 0; i < tank.getTanks(); i++) {
                FluidStack content = tank.getFluidInTank(i);
                if (!tank.isFluidValid(i, fluid) || !content.isEmpty() && !FluidStack.isSameFluidSameComponents(content, fluid)) continue;
                capacity += tank.getTankCapacity(i); stored += content.getAmount();
            }
            long ratio = capacity <= 0 ? 1_000_000 : stored * 1_000_000 / capacity;
            return ratio * 1_000_000_000L + Math.min(999_999_999, received);
        }

        void burst(ServerLevel level,BlockPos pos, int temperature) {
            if (!(level.getBlockState(pos).getBlock() instanceof PipeBlock)) return;
            if (level.getBlockEntity(pos) instanceof PipeBlockEntity be) be.discard();
            changed(level, pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            leaks.add(new Leak(level,pos.immutable(), level.getGameTime(), temperature));
        }
    }
    public static void wormholesChanged(ServerLevel level,Collection<WormholeLinks.Node> ports){for(var node:ports)changed(node.level(),node.pos());}
}
