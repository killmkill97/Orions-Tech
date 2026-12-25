package dev.oriontech.neoforge.itempipe;

import dev.oriontech.neoforge.pipe.PipePort;
import dev.oriontech.neoforge.pipe.PrecisionValve;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import java.util.*;
import dev.oriontech.neoforge.wormhole.*;
import net.minecraft.server.MinecraftServer;

/** 차원별 토폴로지/접점/거리 캐시. 경로 블록은 틱을 실행하지 않는다. */
public final class ItemPipeNetworks {
    private static final Map<MinecraftServer,Runtime> LEVELS=new WeakHashMap<>();
    private static Runtime runtime(ServerLevel level){return LEVELS.computeIfAbsent(level.getServer(),server->new Runtime(server.overworld()));}
    public static void activate(ServerLevel level,ItemPipeBlockEntity be){refresh(level,be);changed(level,be.getBlockPos());}
    public static void refresh(ServerLevel level,ItemPipeBlockEntity be){var r=runtime(level);
        be.extracting = ItemPipeBlock.extracting(level,be.getBlockPos(),be.getBlockState());
        if(be.extracting){if(r.sources.put(r.space.id(level,be.getBlockPos()),be)!=be)r.sourcesDirty=true;}else if(r.sources.remove(r.space.id(level,be.getBlockPos()),be))r.sourcesDirty=true;}
    public static void deactivate(ServerLevel level,ItemPipeBlockEntity be){var r=LEVELS.get(level.getServer());if(r!=null&&r.sources.remove(r.space.id(level,be.getBlockPos()),be))r.sourcesDirty=true;}
    public static void changed(ServerLevel level,BlockPos pos){var r=LEVELS.get(level.getServer());if(r==null)return;r.invalidate(r.byPosition.get(r.space.known(level,pos)));for(var d:Direction.values())r.invalidate(r.byPosition.get(r.space.known(level,pos.relative(d))));}
    public static void valveChanged(ServerLevel level,BlockPos pos){
        var runtime=LEVELS.get(level.getServer());
        if(runtime==null)return;
        var network=runtime.byPosition.get(runtime.space.known(level,pos));
        if(network!=null){
            network.routes.clear();
            network.filteredRoutes.clear();
        }
    }
    public static void tick(LevelTickEvent.Post event){if(event.getLevel() instanceof ServerLevel level&&level==level.getServer().overworld()){var r=LEVELS.get(level.getServer());if(r!=null)r.tick();}}
    public static void chunkLoad(ChunkEvent.Load event){chunkChanged(event);}
    public static void chunkUnload(ChunkEvent.Unload event){chunkChanged(event);}
    private static void chunkChanged(ChunkEvent event){if(!(event.getLevel() instanceof ServerLevel level))return;var r=LEVELS.get(level.getServer());if(r==null)return;var pos=event.getChunk().getPos();for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){var networks=r.byChunk.get(r.space.knownChunk(level,pos.x+x,pos.z+z));if(networks!=null)for(var n:List.copyOf(networks))r.invalidate(n);}}
    public static void unload(LevelEvent.Unload event){if(event.getLevel() instanceof ServerLevel level){var r=LEVELS.get(level.getServer());if(r!=null){for(var n:List.copyOf(r.byPosition.values()))r.invalidate(n);r.sources.values().removeIf(be->be.getLevel()==level);r.sourcesDirty=true;}if(level==level.getServer().overworld())LEVELS.remove(level.getServer());}}
    private record Endpoint(ServerLevel level,BlockPos pipe,BlockPos machine,Direction direction,PipePort mode,BlockCapabilityCache<IItemHandler,Direction> capability){}
    private record Destination(Endpoint endpoint,int priority,int distance) implements ItemPipeRouting.Target {}
    private record Route(Endpoint source,Set<Long> closed) {}
    private static final class Network {
        boolean valid=true;ItemPipeGraph graph;
        final Set<Long> chunks=new HashSet<>();
        final List<Endpoint> sinks=new ArrayList<>();
        final Map<Long,List<Endpoint>> exports=new HashMap<>();
        final Map<Endpoint,List<Destination>> routes=new HashMap<>();
        final Map<Long,PrecisionValve.ValveEntity> valves=new HashMap<>();
        // Cache by passable paths, never by potentially large stack components.
        final Map<Route,List<Destination>> filteredRoutes=new LinkedHashMap<>(16,.75f,true){
            @Override protected boolean removeEldestEntry(Map.Entry<Route,List<Destination>> entry){return size()>64;}
        };
    }
    private static final class Runtime {
        final ServerLevel level;
        final NetworkSpace space=new NetworkSpace();
        final Map<Long,ItemPipeBlockEntity> sources=new LinkedHashMap<>();
        ItemPipeBlockEntity[] active=new ItemPipeBlockEntity[0];boolean sourcesDirty;
        final Map<Long,Network> byPosition=new HashMap<>();
        final Map<Long,Set<Network>> byChunk=new HashMap<>();
        final Set<WormholeLinks.Node> refreshConnections=new HashSet<>();
        Runtime(ServerLevel level){this.level=level;}
        void invalidate(Network n){if(n==null||!n.valid)return;n.valid=false;if(n.graph!=null)for(long p:n.graph.positions())byPosition.remove(p,n);for(long chunk:n.chunks){var set=byChunk.get(chunk);if(set!=null){set.remove(n);if(set.isEmpty())byChunk.remove(chunk);}}}
        Network network(BlockPos start){return network(level,start);}
        Network network(ServerLevel sourceLevel,BlockPos start){
            long first=space.id(sourceLevel,start);var existing=byPosition.get(first);if(existing!=null&&existing.valid)return existing;
            var n=new Network();var edges=new HashMap<Long,List<Long>>();var queue=new ArrayDeque<WormholeLinks.Node>();var seen=new HashSet<Long>();queue.add(new WormholeLinks.Node(sourceLevel,start));seen.add(first);
            while(!queue.isEmpty()){
                var node=queue.remove();var level=node.level();var pos=node.pos();long key=space.id(node);
                if(!level.hasChunkAt(pos))continue;
                boolean valve=level.getBlockState(pos).getBlock() instanceof PrecisionValve;
                if(valve){
                    if(!(level.getBlockEntity(pos) instanceof PrecisionValve.ValveEntity entity)||!entity.items())continue;
                    entity.sample();
                    n.valves.put(key,entity);
                }else if(!(level.getBlockState(pos).getBlock() instanceof ItemPipeBlock))continue;
                invalidate(byPosition.get(key));n.chunks.add(space.chunk(level,pos.getX()>>4,pos.getZ()>>4));var neighbors=new ArrayList<Long>();var state=level.getBlockState(pos);
                for(var d:Direction.values()){
                    if(valve&&!PrecisionValve.itemPort(state,d))continue;
                    var next=pos.relative(d);if(!level.hasChunkAt(next))continue;
                    if(level.getBlockState(next).getBlock() instanceof ItemPipeBlock || level.getBlockState(next).getBlock() instanceof PrecisionValve){if(ItemPipeConnections.linked(state,level.getBlockState(next),d)){long id=space.id(level,next);neighbors.add(id);if(seen.add(id))queue.add(new WormholeLinks.Node(level,next));}continue;}
                    if(valve){
                        if(d!=state.getValue(FACING))continue;
                        var cache=BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK,level,next,d.getOpposite(),()->n.valid,()->invalidate(n));
                        if(cache.getCapability()!=null)n.sinks.add(new Endpoint(level,pos,next,d,PipePort.OUTPUT,cache));
                        continue;
                    }
                    if(dev.oriontech.neoforge.logistics.LongDistanceTerminalBlock.isTerminal(level.getBlockState(next),true)){
                        if(ItemPipeBlock.port(state,d)!=PipePort.NONE){
                            var face=d.getOpposite();
                            var cache=BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK,level,next,face,()->n.valid,()->{invalidate(n);refreshConnections.add(new WormholeLinks.Node(level,pos));});
                            if(cache.getCapability()!=null){var endpoint=new Endpoint(level,pos,next,d,ItemPipeConnections.mode(level,pos,state,d),cache);if(endpoint.mode==PipePort.INPUT)n.exports.computeIfAbsent(key,p->new ArrayList<>()).add(endpoint);else n.sinks.add(endpoint);}
                            var peer=dev.oriontech.neoforge.logistics.LongDistanceTerminalBlock.loadedPeer(level,next);
                            if(peer!=null)for(var remoteFace:Direction.values()){
                                var remotePipe=peer.relative(remoteFace);
                                if(!level.hasChunkAt(remotePipe)||!(level.getBlockState(remotePipe).getBlock() instanceof ItemPipeBlock))continue;
                                var remoteState=level.getBlockState(remotePipe);
                                if(ItemPipeBlock.port(remoteState,remoteFace.getOpposite())==PipePort.NONE)continue;
                                long id=space.id(level,remotePipe);neighbors.add(id);if(seen.add(id))queue.add(new WormholeLinks.Node(level,remotePipe));
                            }
                        }
                        continue;
                    }
                    if(WormholeLinks.surface(level,next,d.getOpposite())){
                        if(ItemPipeBlock.port(state,d)==PipePort.NONE)continue;
                        var link=WormholeLinks.remote(level,pos,d);
                        if(link!=null&&link.target().level().getBlockState(link.target().pos()).getBlock() instanceof ItemPipeBlock&&ItemPipeBlock.port(link.target().level().getBlockState(link.target().pos()),link.face())!=PipePort.NONE){long id=space.id(link.target());neighbors.add(id);if(seen.add(id))queue.add(link.target());}
                        continue;
                    }
                    var cache=BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK,level,next,d.getOpposite(),()->n.valid,()->{invalidate(n);refreshConnections.add(new WormholeLinks.Node(level,pos));});
                    var handler=cache.getCapability();var mode=ItemPipeConnections.mode(level,pos,state,d);
                    if(handler!=null&&mode!=PipePort.NONE){var endpoint=new Endpoint(level,pos,next,d,mode,cache);if(mode==PipePort.INPUT)n.exports.computeIfAbsent(key,p->new ArrayList<>()).add(endpoint);else n.sinks.add(endpoint);}
                }edges.put(key,neighbors);
            }
            n.graph=new ItemPipeGraph(edges);for(long p:n.graph.positions())byPosition.put(p,n);for(long chunk:n.chunks)byChunk.computeIfAbsent(chunk,c->new HashSet<>()).add(n);return n;
        }
        RobotArmSettings arm(Endpoint e){
            var entity=e.level.getBlockEntity(e.pipe);
            if(entity instanceof PrecisionValve.ValveEntity valve)return valve.selected();
            return entity instanceof ItemPipeBlockEntity be?be.arm(e.direction):null;
        }
        List<Destination> destinations(Network n,Endpoint source,ItemStack stack){
            if(n.valves.isEmpty())return n.routes.computeIfAbsent(source,s->route(n,s,Set.of()));
            Set<Long> closed=null;
            for(var entry:n.valves.entrySet()){
                if(entry.getValue().allows(stack))continue;
                if(closed==null)closed=new HashSet<>();
                closed.add(entry.getKey());
            }
            if(closed==null)return n.routes.computeIfAbsent(source,s->route(n,s,Set.of()));
            return n.filteredRoutes.computeIfAbsent(new Route(source,closed),r->route(n,r.source,r.closed));
        }
        private List<Destination> route(Network n,Endpoint source,Set<Long> closed){
            var list=new ArrayList<Destination>();
            var distances=n.graph.distances(space.id(source.level,source.pipe),closed);
            for(var sink:n.sinks){
                if(sink.level==source.level && sink.machine.equals(source.machine))continue;
                var distance=distances.get(space.id(sink.level,sink.pipe));
                if(distance==null)continue;
                var arm=arm(sink);
                list.add(new Destination(sink,arm==null?0:arm.priority,distance+2));
            }
            list.sort(Comparator.comparingInt(Destination::priority).reversed().thenComparingInt(Destination::distance)
                    .thenComparingLong(d->d.endpoint.pipe.asLong()).thenComparingInt(d->d.endpoint.direction.ordinal()));
            return List.copyOf(list);
        }
        void tick(){
            long time=level.getGameTime();
            if(!refreshConnections.isEmpty()){var pending=List.copyOf(refreshConnections);refreshConnections.clear();for(var node:pending)if(node.level().hasChunkAt(node.pos()))ItemPipeConnections.apply(node.level(),node.pos());}
            // 변경된 경우에만 배출 목록 스냅샷을 다시 만든다.
            if(sourcesDirty){active=sources.values().toArray(ItemPipeBlockEntity[]::new);sourcesDirty=false;}
            for(var be:active){
                var level=(ServerLevel)be.getLevel();if(level==null)continue;var pos=be.getBlockPos();if(be.isRemoved()||!level.hasChunkAt(pos)||!level.shouldTickBlocksAt(pos)||!(level.getBlockState(pos).getBlock() instanceof ItemPipeBlock pipe)||!be.extracting)continue;
                var n=network(level,pos);if(!n.valid)continue;
                for(var source:n.exports.getOrDefault(space.id(level,pos),List.of())){
                    int face=source.direction.ordinal();var arm=be.arm(source.direction);int tier=arm==null?-1:arm.tier;
                    if(time<be.nextTransfer[face])continue;
                    boolean periodic=arm!=null && arm.transfer.ticks>0;
                    be.nextTransfer[face]=time+(periodic?arm.transfer.ticks:ItemPipeMaterial.interval(tier));be.setChanged();
                    var handler=source.capability.getCapability();if(handler==null||!n.valid)continue;
                    // 외부 API의 예외적 미수용 잔량은 신규 추출보다 먼저 복구한다.
                    if(be.hasRecovery()){for(var iterator=be.recovery().iterator();iterator.hasNext();){var stack=iterator.next();var rest=ItemPipeTransfer.insert(handler,stack.copy(),false);stack.setCount(rest.getCount());if(stack.isEmpty())iterator.remove();}be.setChanged();if(be.hasRecovery())continue;}
                    int limit=periodic?arm.transfer.batch(pipe.rate(),tier,false):ItemPipeMaterial.amount(pipe.rate(),tier);
                    if(limit<=0||n.sinks.isEmpty())continue;
                    transfer(n,source,be,handler,arm,limit,periodic);
                    if(!n.valid||be.isRemoved())break;
                }
            }
        }
        private void transfer(Network n,Endpoint source,ItemPipeBlockEntity be,IItemHandler handler,RobotArmSettings arm,int limit,boolean periodic){
            int face=source.direction.ordinal();
            var algorithm=arm==null?RobotArmSettings.Distribution.NEAREST:arm.distribution;
            Set<Endpoint> visited=periodic?new HashSet<>():Set.of();
            ItemStack first=ItemStack.EMPTY;
            Set<ItemStack> others=null;
            Object2IntMap<ItemStack> counts=null;
            for(int slot=0,slots=handler.getSlots();slot<slots&&n.valid&&!be.isRemoved();slot++){
                var type=handler.extractItem(slot,limit,true);
                if(type.isEmpty()||(arm!=null&&!arm.allows(type)))continue;
                // Equal stacks share a route and batch. Avoid allocating a set on the usual single-type path.
                if(first.isEmpty())first=type;
                else{
                    if(ItemStack.isSameItemSameComponents(first,type))continue;
                    if(others==null)others=ItemStackLinkedSet.createTypeAndComponentsSet();
                    if(!others.add(type))continue;
                }
                int remaining=limit;
                if(periodic&&type.getCount()<limit){
                    if(counts==null)counts=ItemPipeTransfer.batchCounts(handler,slot,limit);
                    remaining=counts.getInt(type);
                    if(remaining<=0||(arm.transfer.exact&&remaining<limit))continue;
                }
                var targets=destinations(n,source,type);
                if(targets.isEmpty()){
                    if(n.valves.isEmpty())return;
                    continue;
                }
                do {
                    final int offered=remaining;
                    var selection=ItemPipeRouting.select(targets,algorithm,be.cursors[face],source.level.random,d->{
                        if(!n.valid||visited.contains(d.endpoint))return false;
                        var filter=arm(d.endpoint);
                        var target=d.endpoint.capability.getCapability();
                        return n.valid&&target!=null&&target!=handler&&ItemPipeTransfer.insertLimited(target,type,offered,true,filter)>0;
                    },d->{var target=d.endpoint.capability.getCapability();return target==null?1:ItemPipeTransfer.occupancy(target,type);});
                    if(!n.valid||be.isRemoved())return;
                    // Only skip to another type before any extraction has been attempted this cycle.
                    if(selection.target()==null){
                        if(!visited.isEmpty())return;
                        break;
                    }
                    var destination=selection.target().endpoint;
                    var target=destination.capability.getCapability();
                    if(target==null||!n.valid)return;
                    be.cursors[face]=selection.nextCursor();
                    remaining-=ItemPipeTransfer.move(handler,target,type,remaining,be::recover,arm(destination));
                    be.setChanged();
                    if(!periodic||remaining<=0||be.hasRecovery()||!n.valid||be.isRemoved())return;
                    visited.add(destination);
                }while(true);
            }
        }
    }
    public static void wormholesChanged(ServerLevel level,Collection<WormholeLinks.Node> ports){for(var node:ports)changed(node.level(),node.pos());}
    private ItemPipeNetworks(){}
}
