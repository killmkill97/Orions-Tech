package dev.oriontech.neoforge.wormhole;

import dev.gridengineering.energy.*;
import dev.oriontech.neoforge.grid.GridController;
import dev.oriontech.neoforge.grid.OvercurrentFuse;
import dev.gridengineering.block.entity.WireBlockEntity;
import dev.oriontech.neoforge.machine.MachineDestruction;
import dev.oriontech.neoforge.machine.MachineHazardConfig;
import dev.oriontech.neoforge.machine.WireHazards;
import net.minecraft.server.MinecraftServer;
import java.util.LinkedHashMap;

import dev.gridengineering.block.WireBlock;
import dev.gridengineering.block.WirePortMode;
import dev.gridengineering.block.entity.GridControllerBlockEntity;
import dev.gridengineering.block.entity.LaserTransformerBlockEntity;
import dev.gridengineering.laser.LaserLinkManager;
import dev.gridengineering.laser.LaserLinkNode;
import dev.gridengineering.laser.LaserRole;
import dev.gridengineering.registry.ModContent;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** GE1.4.3의 전력 분배/손실/과부하 규칙을 유지하며 좌표와 토폴로지 캐시만 확장한다. */
public final class WormholePower {
    public static final long MICRO_AMPS_PER_AMP = 1_000_000L;
    private static final long DEFAULT_FE_VOLTAGE = 65_536L;
    private static final int MAX_NETWORK_WIRES = 4_096;
    private static final Map<MinecraftServer, LevelRuntime> LEVEL_RUNTIMES = new WeakHashMap<>();

    private WormholePower() {
    }

    public static void tickFromWire(ServerLevel level, PowerNode wirePos, BlockState wireState) {
        for (Direction direction : Direction.values()) {
            if (!WireBlock.isConnected(wireState, direction)
                    || WireBlock.getPortMode(wirePos.level(), wirePos.pos(), direction) == WirePortMode.INPUT) {
                continue;
            }

            PowerNode endpointPos = wirePos.relative(direction);
            if(!endpointPos.loaded())continue;
            if (endpointPos.state().getBlock() instanceof WireBlock) {
                continue;
            }

            Direction sourceSide = direction.getOpposite();
            PowerEndpoint source = PowerEndpointAccess.find(endpointPos.level(), endpointPos.pos(), sourceSide);
            BlockEntity sourceBlockEntity = endpointPos.blockEntity();
            boolean canTransferFromMultipleFaces = sourceBlockEntity instanceof GridControllerBlockEntity;
            if (source == null
                    || !source.canExtract()
                    || (!canTransferFromMultipleFaces && alreadyTransferredThisTick(level,endpointPos))) {
                continue;
            }

            watch(endpointPos,sourceSide);
            SourceProfile profile = sourceProfile(level,endpointPos,sourceSide,source);
            if (profile.availablePower() > 0L) {
                transferFromSource(level, wirePos, endpointPos, source, profile);
            }
        }
    }

    public static NetworkSnapshot inspectNetwork(ServerLevel level, PowerNode wirePos) {
        NetworkScan network = scanNetwork(level, wirePos, null, false, 0L);
        NetworkTickState tickState = runtime(level).networkStates.get(network.networkId());
        long gameTime = level.getGameTime();
        long inspectedWireMaxAmps = inspectedWireMaxAmps(level, wirePos);

        if (tickState == null || tickState.tick < gameTime - 1L || tickState.tick > gameTime) {
            return new NetworkSnapshot(
                    network.networkId(),
                    network.wireCount(),
                    0L,
                    network.voltageTierName(),
                    network.maxVoltage(),
                    0L,
                    network.maxAmps(),
                    0L,
                    inspectedWireMaxAmps,
                    List.copyOf(network.gridControllers()),
                    0L,
                    0L,
                    0L,
                    List.of()
            );
        }

        return new NetworkSnapshot(
                network.networkId(),
                network.wireCount(),
                tickState.activeVoltage,
                network.voltageTierName(),
                network.maxVoltage(),
                tickState.current.microAmps(),
                network.maxAmps(),
                tickState.wireLoad(wirePos),
                inspectedWireMaxAmps,
                List.copyOf(network.gridControllers()),
                tickState.inputPower,
                tickState.outputPower,
                tickState.lossPower,
                List.copyOf(tickState.transfers)
        );
    }

    private static long inspectedWireMaxAmps(ServerLevel level, PowerNode wirePos) {
        return wirePos.state().getBlock() instanceof WireBlock wireBlock
                ? wireBlock.maxAmps(wirePos.level(), wirePos.pos())
                : 0L;
    }

    public static boolean isPowerFlowing(ServerLevel level, PowerNode wirePos) {
        NetworkScan network = scanNetwork(level, wirePos, null, false, 0L);
        NetworkTickState tickState = runtime(level).networkStates.get(network.networkId());
        if (tickState == null) {
            return false;
        }

        long gameTime = level.getGameTime();
        return tickState.tick >= gameTime - 1L
                && tickState.tick <= gameTime
                && tickState.inputPower > 0L
                && (!network.hasGridController() || tickState.wireLoad(wirePos) > 0L);
    }

    public static long simulateWireNetworkAccepted(
            ServerLevel level,
            PowerNode wirePos,
            PowerNode sourcePos,
            long offeredPower,
            long voltage
    ) {
        if (offeredPower <= 0L) {
            return 0L;
        }

        NetworkScan network = scanNetwork(level, wirePos, sourcePos, true, voltage);
        if (network.sinks().isEmpty()) {
            return 0L;
        }
        return simulateAccepted(network.sinks(), offeredPower, voltage);
    }

    private static void transferFromSource(
            ServerLevel level,
            PowerNode startWirePos,
            PowerNode sourcePos,
            PowerEndpoint source,
            SourceProfile profile
    ) {
        NetworkScan network = scanNetwork(level, startWirePos, sourcePos, true, profile.voltage());
        // Only an actual energized source latches voltage, even if all receivers are full.
        for (var input : network.feeds()) {
            if (input.isRemoved() || !input.group().supply(input, profile.voltage())) return;
        }
        if (network.sinks().isEmpty()) {
            return;
        }

        if (failOvervoltageSinkIfNeeded(network.sinks(), profile.voltage())) {
            return;
        }

        long potentialTransfer = simulateAccepted(
                network.sinks(),
                profile.availablePower(),
                profile.voltage()
        );
        if (potentialTransfer <= 0L) {
            return;
        }

        NetworkTickState tickState = networkTickState(level, network.networkId());
        if (tickState.tripped) return;

        long remaining = profile.availablePower();
        long[] capacities = new long[network.sinks().size()];
        long[] existingLoads = new long[network.sinks().size()];
        for (int index = 0; index < network.sinks().size(); index++) {
            EnergyEndpoint sink = network.sinks().get(index);
            if (sink.storage().canReceive()) capacities[index] = sink.storage().receive(remaining, profile.voltage(), true);
            existingLoads[index] = tickState.destinationLoad(sink.pos());
        }
        long[] allocations = PowerOfTwoChoices.distribute(
                remaining,
                capacities,
                existingLoads,
                level.random
        );
        if (failOvercurrentSinkIfNeeded(network.sinks(), allocations, remaining, profile, startWirePos, tickState)) {
            return;
        }

        boolean routeBasedLoads = network.hasGridController();
        if (routeBasedLoads) {
            Long2LongOpenHashMap plannedWirePower = new Long2LongOpenHashMap();
            plannedWirePower.defaultReturnValue(0L);
            for (int index = 0; index < allocations.length; index++) {
                EnergyEndpoint sink = network.sinks().get(index);
                long planned = Math.min(remaining, allocations[index]);
                if (planned <= 0L) {
                    continue;
                }

                PowerNode overloadedWire = firstOverloadedWire(
                        network,
                        tickState,
                        plannedWirePower,
                        sink,
                        profile.voltage(),
                        planned
                );
                if (overloadedWire != null) {
                    if (profile.voltage() <= network.wireMaxVoltages().get(overloadedWire.asLong())
                            && tripFuse(startWirePos, tickState)) return;
                    shortCircuit(level, sourcePos, network, tickState, allocations);
                    igniteWire(level, overloadedWire, tickState);
                    return;
                }
            }
        } else {
            if (profile.voltage() > network.maxVoltage()) {
                shortCircuit(level, sourcePos, network, tickState, allocations);
                igniteOverloadedWire(level, network, tickState);
                return;
            }

            long plannedPower = 0L;
            for (long allocation : allocations) {
                plannedPower += allocation;
            }
            if (tickState.current.exceeds(plannedPower, profile.voltage(), network.maxAmps())) {
                if (tripFuse(startWirePos, tickState)) return;
                shortCircuit(level, sourcePos, network, tickState, allocations);
                igniteOverloadedWire(level, network, tickState);
                return;
            }
        }

        for (int index = 0; index < allocations.length && remaining > 0L; index++) {
            EnergyEndpoint sink = network.sinks().get(index);
            long planned = Math.min(remaining, allocations[index]);
            if (planned <= 0L) {
                continue;
            }

            long extracted = source.extract(planned, false);
            if (extracted <= 0L) {
                break;
            }

            long calculatedLoss = LineLossCalculator.calculateLoss(
                    extracted,
                    profile.voltage(),
                    WireHazards.lossCoefficient(sink.routeLossPerAmpPpm())
            );
            long deliverable = extracted - calculatedLoss;
            long inserted = deliverable > 0L
                    ? sink.storage().receive(deliverable, profile.voltage(), false)
                    : 0L;
            long returned = 0L;
            if (inserted < deliverable && source.canReceive()) {
                returned = source.receive(deliverable - inserted, false);
            }
            long consumedInput = extracted - returned;
            if (consumedInput <= 0L) {
                continue;
            }

            long actualLoss = consumedInput - inserted;
            tickState.recordTransfer(
                    sourcePos,
                    sink.pos(),
                    profile.voltage(),
                    consumedInput,
                    inserted,
                    actualLoss,
                    sink.wireDistance(),
                    routeBasedLoads ? sink.routeWires() : network.wires()
            );
            remaining -= extracted;
        }
    }

    private static long simulateAccepted(
            List<EnergyEndpoint> sinks,
            long offeredPower,
            long voltage
    ) {
        long remaining = offeredPower;
        long acceptedTotal = 0L;

        for (EnergyEndpoint sink : sinks) {
            if (remaining <= 0L) {
                break;
            }
            if (!sink.storage().canReceive()) continue;
            long accepted = sink.storage().receive(remaining, voltage, true);
            if (accepted > 0L) {
                acceptedTotal = Math.addExact(acceptedTotal, accepted);
                remaining -= accepted;
            }
        }
        return acceptedTotal;
    }

    private static boolean failOvervoltageSinkIfNeeded(
            List<EnergyEndpoint> sinks,
            long voltage
    ) {
        for (EnergyEndpoint sink : sinks) {
            PowerEndpoint endpoint = sink.storage();
            if (endpoint.canReceive() && voltage > endpoint.maximumInputVoltage()) {
                if (sink.outputController() != null) MachineDestruction.destroy(sink.outputController());
                else endpoint.failFromInputOvervoltage(voltage);
                return true;
            }
        }
        return false;
    }

    private static boolean failOvercurrentSinkIfNeeded(
            List<EnergyEndpoint> sinks,
            long[] allocations,
            long remainingPower,
            SourceProfile profile,
            PowerNode startWire,
            NetworkTickState tickState
    ) {
        long sourceMicroAmps = maxMicroAmps(profile.amps());
        if (sourceMicroAmps <= 0L) {
            return false;
        }

        for (int index = 0; index < allocations.length; index++) {
            long planned = Math.min(remainingPower, allocations[index]);
            if (planned <= 0L) {
                continue;
            }

            PowerEndpoint sink = sinks.get(index).storage();
            long maximumMicroAmps = sink.maximumInputMicroAmps(profile.voltage());
            long checkedMicroAmps = profile.demandLimited() || sinks.get(index).outputController() != null
                    ? dev.gridengineering.energy.WireEnergyTransfer.toMicroAmps(planned, profile.voltage())
                    : dev.oriontech.neoforge.transformer.TransformerCurrentCompatibility.current(sink, planned, profile.voltage(), sourceMicroAmps);
            if (checkedMicroAmps > maximumMicroAmps) {
                if (!tripFuse(startWire, tickState)) sink.failFromInputOvercurrent(profile.voltage(), checkedMicroAmps);
                return true;
            }
        }
        return false;
    }

    // Search the undirected component, including unused branches and the other side of controllers.
    // Only an actual overload pays for enumerating supply contacts.
    private static boolean tripFuse(PowerNode startWire, NetworkTickState tickState) {
        if (tickState.tripped) return true;
        var component = runtime(startWire.level()).components.get(startWire);
        if (component == null || !component.shared()) return false;
        for (var pos : component.scan().fuses()) {
            if (!(pos.blockEntity() instanceof OvercurrentFuse.Box box) || !box.blow()) continue;
            tickState.tripped = true;
            for (var wire : component.wires()) disconnectSupplies(wire);
            return true;
        }
        return false;
    }

    private static void disconnectSupplies(PowerNode wire) {
        if (!(wire.blockEntity() instanceof WireBlockEntity entity)) return;
        for (var face : Direction.values()) {
            if (entity.isSideCut(face) || !WireBlock.isConnected(wire.state(), face)
                    || WireBlock.getPortMode(wire.level(), wire.pos(), face) == WirePortMode.INPUT) continue;
            var neighbor = wire.pos().relative(face);
            if (!wire.level().hasChunkAt(neighbor) || wire.level().getBlockState(neighbor).getBlock() instanceof WireBlock) continue;
            var endpoint = PowerEndpointAccess.find(wire.level(), neighbor, face.getOpposite());
            if (endpoint != null && endpoint.canExtract())
                WireBlock.toggleConnection(wire.level(), wire.pos(), face);
        }
    }

    private static void shortCircuit(ServerLevel level, PowerNode source, NetworkScan network, NetworkTickState tick, long[] allocations) {
        if (tick.burned || !MachineHazardConfig.enabled(MachineHazardConfig.VIOLENT_SHORT_CIRCUITS)) return;
        WireHazards.shortCircuit(level, source.blockEntity(), network.sinks(), allocations, sink -> sink.pos().blockEntity());
    }

    private static void igniteOverloadedWire(
            ServerLevel level,
            NetworkScan network,
            NetworkTickState tickState
    ) {
        if (tickState.burned || network.wires().isEmpty()) {
            return;
        }
        PowerNode burnedWire = network.wires().get(level.random.nextInt(network.wires().size()));
        igniteWire(level, burnedWire, tickState);
    }

    private static void igniteWire(
            ServerLevel level,
            PowerNode burnedWire,
            NetworkTickState tickState
    ) {
        if (tickState.burned) {
            return;
        }
        tickState.burned = true;
        burnedWire.level().setBlockAndUpdate(burnedWire.pos(), BaseFireBlock.getState(burnedWire.level(), burnedWire.pos()));
        burnedWire.level().playSound(
                null,
                burnedWire.pos(),
                ModContent.WIRE_IGNITION_SOUND.get(),
                SoundSource.BLOCKS,
                0.5F,
                0.7F + level.random.nextFloat() * 0.25F
        );
    }

    @Nullable
    private static PowerNode firstOverloadedWire(
            NetworkScan network,
            NetworkTickState tickState,
            Long2LongOpenHashMap plannedWirePower,
            EnergyEndpoint sink,
            long voltage,
            long plannedPower
    ) {
        for (PowerNode routeWire : sink.routeWires()) {
            long wireKey = routeWire.asLong();
            if (voltage > network.wireMaxVoltages().get(wireKey)) {
                return routeWire;
            }

            long wirePower = plannedWirePower.addTo(wireKey, plannedPower) + plannedPower;
            if (tickState.current.exceedsWire(wireKey, wirePower, voltage, network.wireMaxAmps().get(wireKey))) {
                return routeWire;
            }
        }
        return null;
    }

    private static SourceProfile sourceProfile(
            ServerLevel level,
            PowerNode sourcePos,
            Direction sourceSide,
            PowerEndpoint source
    ) {
        BlockEntity blockEntity = sourcePos.blockEntity();
        if (blockEntity instanceof ConfiguredPowerSource configured
                && configured.canOutputToGrid(sourceSide)) {
            return new SourceProfile(
                    Math.max(1L, configured.getOutputVoltage()),
                    Math.max(0L, configured.getOutputAmps()),
                    Math.max(0L, configured.getAvailableOutputPower()),
                    blockEntity instanceof dev.oriontech.neoforge.diode.DiodeBlockEntity
                            || blockEntity instanceof dev.oriontech.neoforge.grid.PrecisionEnergyRegulator.Unit
                            || blockEntity instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity
                            || blockEntity instanceof dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity
                            || blockEntity instanceof dev.oriontech.neoforge.generator.GeneratorBlockEntity generator && generator.usesFractionalOutput()
            );
        }

        long availablePower = Math.max(0L, source.extract(Long.MAX_VALUE, true));
        return new SourceProfile(
                DEFAULT_FE_VOLTAGE,
                wholeAmpsForPower(availablePower, DEFAULT_FE_VOLTAGE),
                availablePower, false
        );
    }

    private static long wholeAmpsForPower(long power, long voltage) {
        if (power <= 0L || voltage <= 0L) {
            return 0L;
        }
        long quotient = power / voltage;
        return power % voltage == 0L ? quotient : saturatedAdd(quotient, 1L);
    }

    private static NetworkScan scanNetwork(ServerLevel level,PowerNode start,PowerNode source,boolean sinks,long voltage){
        var r=runtime(level);
        if (!sinks) {
            var component = r.components.get(start);
            if (component != null && component.shared()) return component.scan();
        }
        var key=new ScanKey(start,source,sinks,voltage);var old=r.scans.get(key);if(old!=null)return old;
        var scan=scanUncached(level,start,source,sinks,voltage);r.scans.put(key,scan);return scan;
    }

    private static NetworkScan scanUncached(
            ServerLevel level,
            PowerNode startWirePos,
            @Nullable PowerNode sourcePos,
            boolean collectSinks,
            long activeVoltage
    ) {
        PriorityQueue<WireVisit> queue = new PriorityQueue<>(
                Comparator.comparingLong(WireVisit::pathLossPerAmpPpm)
                        .thenComparingInt(WireVisit::wireDistance)
                        .thenComparingLong(visit -> visit.pos().asLong())
        );
        Map<Long, PathCost> bestPaths = new HashMap<>();
        Map<Long, Long> previousWires = new HashMap<>();
        LongOpenHashSet visitedWires = new LongOpenHashSet();
        LongOpenHashSet visitedEndpoints = new LongOpenHashSet();
        LongOpenHashSet visitedGridControllers = new LongOpenHashSet();
        List<PowerNode> wires = new ArrayList<>();
        List<EnergyEndpoint> sinks = new ArrayList<>();
        List<PowerNode> gridControllers = new ArrayList<>();
        List<GridController.Node> feeds = new ArrayList<>();
        List<PowerNode> fuses = new ArrayList<>();
        var expanded = new java.util.HashSet<GridController.Group>();
        Map<Long, GridController.Node> outputs = new HashMap<>();
        Long2LongOpenHashMap wireMaxAmps = new Long2LongOpenHashMap();
        Long2LongOpenHashMap wireMaxVoltages = new Long2LongOpenHashMap();
        wireMaxAmps.defaultReturnValue(0L);
        wireMaxVoltages.defaultReturnValue(0L);
        long networkId = startWirePos.asLong();
        long maxVoltage = Long.MAX_VALUE;
        long maxAmps = Long.MAX_VALUE;
        String voltageTierName = "";

        BlockState startState = startWirePos.state();
        if (!(startState.getBlock() instanceof WireBlock startWire)) {
            return new NetworkScan(
                    networkId,
                    wires,
                    sinks,
                    gridControllers, feeds, fuses,
                    wireMaxAmps,
                    wireMaxVoltages,
                    "LV",
                    DEFAULT_FE_VOLTAGE,
                    1L
            );
        }

        long startingLoss = startWire.lossPerMeterPerAmpPpm(startWirePos.level(), startWirePos.pos());
        queue.add(new WireVisit(startWirePos.immutable(), startingLoss, 1));
        bestPaths.put(startWirePos.asLong(), new PathCost(startingLoss, 1));

        while (!queue.isEmpty() && visitedWires.size() < MAX_NETWORK_WIRES) {
            WireVisit visit = queue.remove();
            PowerNode wirePos = visit.pos();
            long wireKey = wirePos.asLong();
            PathCost bestPath = bestPaths.get(wireKey);
            if (bestPath == null
                    || bestPath.pathLossPerAmpPpm() != visit.pathLossPerAmpPpm()
                    || bestPath.wireDistance() != visit.wireDistance()) {
                continue;
            }
            if (!visitedWires.add(wireKey)) {
                continue;
            }

            BlockState wireState = wirePos.state();
            if (!(wireState.getBlock() instanceof WireBlock wireBlock)) {
                continue;
            }

            wires.add(wirePos.immutable());
            if (Long.compareUnsigned(wireKey, networkId) < 0) {
                networkId = wireKey;
            }
            if (wireBlock.ratedVoltage(wirePos.level(), wirePos.pos()) < maxVoltage) {
                maxVoltage = wireBlock.ratedVoltage(wirePos.level(), wirePos.pos());
                voltageTierName = wireBlock.voltageTierName(wirePos.level(), wirePos.pos());
            }
            long rating = wireBlock.maxAmps(wirePos.level(), wirePos.pos());
            maxAmps = Math.min(maxAmps, rating);
            wireMaxAmps.put(wireKey, rating);
            wireMaxVoltages.put(wireKey, wireBlock.ratedVoltage(wirePos.level(), wirePos.pos()));

            for (Direction direction : Direction.values()) {
                if (!WireBlock.isConnected(wireState, direction)) {
                    continue;
                }

                PowerNode neighborPos = wirePos.relative(direction);
                if(!neighborPos.loaded())continue;
                BlockState neighborState = neighborPos.state();
                if (neighborState.getBlock() instanceof WireBlock neighborWire) {
                    if (WireBlock.isConnected(neighborState, wirePos.opposite(direction))) {
                        long candidateLoss = saturatedAdd(
                                visit.pathLossPerAmpPpm(),
                                neighborWire.lossPerMeterPerAmpPpm(neighborPos.level(), neighborPos.pos())
                        );
                        int candidateDistance = visit.wireDistance() == Integer.MAX_VALUE
                                ? Integer.MAX_VALUE
                                : visit.wireDistance() + 1;
                        PathCost candidate = new PathCost(candidateLoss, candidateDistance);
                        long neighborKey = neighborPos.asLong();
                        PathCost previous = bestPaths.get(neighborKey);
                        if (previous == null || candidate.isBetterThan(previous)) {
                            bestPaths.put(neighborKey, candidate);
                            previousWires.put(neighborKey, wireKey);
                            if (!outputs.isEmpty()) outputs.put(neighborKey, outputs.get(wireKey));
                            queue.add(
                                    new WireVisit(
                                            neighborPos.immutable(),
                                            candidateLoss,
                                            candidateDistance
                                    )
                            );
                        }
                    }
                    continue;
                }

                long endpointKey = neighborPos.asLong();
                if (neighborState.getBlock() instanceof OvercurrentFuse) {
                    if (!collectSinks && visitedEndpoints.add(endpointKey)) fuses.add(neighborPos);
                    continue;
                }
                if (neighborPos.blockEntity() instanceof GridController.Node input) {
                    if (visitedGridControllers.add(endpointKey)) gridControllers.add(neighborPos);
                    // Inspection joins both sides. A source scan may only go from an input to outputs.
                    if (collectSinks && (!input.inputFace(direction.getOpposite())
                            || WireBlock.getPortMode(wirePos.level(), wirePos.pos(), direction) == WirePortMode.OUTPUT)) continue;
                    var group = input.group();
                    if (!group.valid() || !expanded.add(group)) continue;
                    if (collectSinks) feeds.add(input);
                    // All members are equipotential. Only the next real wire adds distance and loss.
                    for (var member : group.members()) {
                        for (var face : Direction.values()) {
                            if (collectSinks && member.inputFace(face)) continue;
                            var next = new PowerNode(neighborPos.level(), member.getBlockPos().relative(face));
                            var state = next.state();
                            if (!(state.getBlock() instanceof WireBlock wire)
                                    || !WireBlock.isConnected(state, face.getOpposite())
                                    || collectSinks && WireBlock.getPortMode(next.level(), next.pos(), face.getOpposite()) == WirePortMode.INPUT) continue;
                            long key = next.asLong();
                            if (visitedWires.contains(key)) continue;
                            long loss = saturatedAdd(visit.pathLossPerAmpPpm(), wire.lossPerMeterPerAmpPpm(next.level(), next.pos()));
                            int distance = saturatedDistance(visit.wireDistance(), 1);
                            PathCost candidate = new PathCost(loss, distance);
                            var old = bestPaths.get(key);
                            if (old != null && !candidate.isBetterThan(old)) continue;
                            bestPaths.put(key, candidate);
                            previousWires.put(key, wireKey);
                            if (collectSinks) outputs.put(key, member);
                            queue.add(new WireVisit(next, loss, distance));
                        }
                    }
                    continue;
                }
                if (neighborPos.blockEntity() instanceof LaserTransformerBlockEntity laser) {
                    if (collectSinks
                            && laser.role() == LaserRole.SENDER
                            && direction.getOpposite() == laser.gridSide()) {
                        LaserLinkManager.Link link = LaserLinkManager.linkFor(wirePos.level(), laser);
                        if (link != null
                                && wirePos.level().getBlockEntity(link.receiver())
                                instanceof LaserLinkNode receiver) {
                            if (activeVoltage > link.maximumVoltage()) {
                                failLaserBridge(wirePos.level(), link, activeVoltage);
                                continue;
                            }
                            if (receiver instanceof LaserTransformerBlockEntity) {
                                PowerNode remoteWirePos = new PowerNode(wirePos.level(),receiver.getBlockPos()).relative(receiver.gridSide());
                                BlockState remoteWireState = remoteWirePos.state();
                                if (remoteWireState.getBlock() instanceof WireBlock remoteWire
                                        && WireBlock.isConnected(
                                        remoteWireState,
                                        receiver.gridSide().getOpposite()
                                )) {
                                    long candidateLoss = saturatedAdd(
                                            visit.pathLossPerAmpPpm(),
                                            saturatedAdd(
                                                    link.routeLossPerAmpPpm(),
                                                    remoteWire.lossPerMeterPerAmpPpm(remoteWirePos.level(), remoteWirePos.pos())
                                            )
                                    );
                                    int candidateDistance = visit.wireDistance() == Integer.MAX_VALUE
                                            ? Integer.MAX_VALUE
                                            : saturatedDistance(visit.wireDistance(), link.distance() + 1);
                                    PathCost candidate = new PathCost(candidateLoss, candidateDistance);
                                    long remoteWireKey = remoteWirePos.asLong();
                                    PathCost previous = bestPaths.get(remoteWireKey);
                                    if (previous == null || candidate.isBetterThan(previous)) {
                                        bestPaths.put(remoteWireKey, candidate);
                                        previousWires.put(remoteWireKey, wireKey);
                                        if (!outputs.isEmpty()) outputs.put(remoteWireKey, outputs.get(wireKey));
                                        queue.add(
                                                new WireVisit(
                                                        remoteWirePos.immutable(),
                                                        candidateLoss,
                                                        candidateDistance
                                                )
                                        );
                                    }
                                }
                            } else {
                                PowerEndpoint laserSink = PowerEndpointAccess.find(
                                        neighborPos.level(), neighborPos.pos(),
                                        direction.getOpposite()
                                );
                                if (laserSink != null && laserSink.canReceive()) {
                                    sinks.add(
                                            new EnergyEndpoint(
                                                    neighborPos.immutable(),
                                                    laserSink, outputs.get(wireKey),
                                                    visit.pathLossPerAmpPpm(),
                                                    visit.wireDistance(),
                                                    routeTo(previousWires, visit.pos())
                                            )
                                    );
                                }
                            }
                        }
                    }
                    continue;
                }

                if (neighborPos.blockEntity() instanceof GridControllerBlockEntity
                        && visitedGridControllers.add(endpointKey)) {
                    gridControllers.add(neighborPos.immutable());
                }

                if (!collectSinks) {
                    continue;
                }

                if (neighborPos.equals(sourcePos)
                        || WireBlock.getPortMode(wirePos.level(), wirePos.pos(), direction) == WirePortMode.OUTPUT
                        || visitedEndpoints.contains(endpointKey)) {
                    continue;
                }

                PowerEndpoint sink = PowerEndpointAccess.find(
                        neighborPos.level(), neighborPos.pos(),
                        direction.getOpposite()
                );
                if(sink!=null)watch(neighborPos,wirePos.opposite(direction));
                if (sink != null && (sink.canReceive() || outputs.containsKey(wireKey) && sink.maximumInputVoltage() > 0)) {
                    visitedEndpoints.add(endpointKey);
                    sinks.add(
                            new EnergyEndpoint(
                                    neighborPos.immutable(),
                                    sink, outputs.get(wireKey),
                                    visit.pathLossPerAmpPpm(),
                                    visit.wireDistance(),
                                    routeTo(previousWires, visit.pos())
                            )
                    );
                }
            }
        }

        if (maxVoltage == Long.MAX_VALUE) {
            maxVoltage = DEFAULT_FE_VOLTAGE;
            voltageTierName = "LV";
        }
        if (maxAmps == Long.MAX_VALUE) {
            maxAmps = 1L;
        }

        // Directed scans can reach different subsets, but share one per-wire load ledger.
        var component = runtime(level).components.get(startWirePos);
        if (collectSinks && component != null && component.shared()) networkId = component.scan().networkId();
        return new NetworkScan(
                networkId,
                wires,
                sinks,
                gridControllers, feeds, fuses,
                wireMaxAmps,
                wireMaxVoltages,
                voltageTierName,
                maxVoltage,
                maxAmps
        );
    }

    private static int saturatedDistance(int base, int addition) {
        return base > Integer.MAX_VALUE - addition ? Integer.MAX_VALUE : base + addition;
    }

    private static void failLaserBridge(
            ServerLevel level,
            LaserLinkManager.Link link,
            long voltage
    ) {
        if (level.getBlockEntity(link.sender()) instanceof LaserLinkNode sender
                && voltage > sender.maximumLaserVoltage()) {
            sender.failFromLaserOvervoltage();
            return;
        }
        if (level.getBlockEntity(link.receiver()) instanceof LaserLinkNode receiver
                && voltage > receiver.maximumLaserVoltage()) {
            receiver.failFromLaserOvervoltage();
        }
    }

    private static List<PowerNode> routeTo(Map<Long, Long> previousWires, PowerNode endWirePos) {
        List<PowerNode> route = new ArrayList<>();
        long wireKey = endWirePos.asLong();
        int guard = 0;
        while (guard++ < MAX_NETWORK_WIRES) {
            route.add(PowerNode.of(endWirePos.level(),wireKey));
            Long previous = previousWires.get(wireKey);
            if (previous == null) {
                break;
            }
            wireKey = previous;
        }
        return route;
    }

    public static long toMicroAmps(long power, long voltage) {
        return WireEnergyTransfer.toMicroAmps(power, voltage);
    }

    private static long maxMicroAmps(long amps) {
        if (amps <= 0L) {
            return 0L;
        }
        return amps > Long.MAX_VALUE / MICRO_AMPS_PER_AMP
                ? Long.MAX_VALUE
                : amps * MICRO_AMPS_PER_AMP;
    }

    private static long saturatedAdd(long first, long second) {
        if (first < 0L || second < 0L || first > Long.MAX_VALUE - second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }

    private static boolean alreadyTransferredThisTick(ServerLevel level, PowerNode sourcePos) {
        LevelRuntime runtime = runtime(level);
        long sourceKey = sourcePos.asLong();
        long gameTime = level.getGameTime();
        if (runtime.sourceTransferTicks.get(sourceKey) == gameTime) {
            return true;
        }

        runtime.sourceTransferTicks.put(sourceKey, gameTime);
        return false;
    }

    private static NetworkTickState networkTickState(ServerLevel level, long networkId) {
        LevelRuntime runtime = runtime(level);
        NetworkTickState state = runtime.networkStates.computeIfAbsent(networkId, ignored -> new NetworkTickState());
        long gameTime = level.getGameTime();
        if (state.tick != gameTime) {
            state.reset(gameTime);
        }
        return state;
    }

    private static LevelRuntime runtime(ServerLevel level) {
        return LEVEL_RUNTIMES.computeIfAbsent(level.getServer(), ignored -> new LevelRuntime());
    }

    public record NetworkSnapshot(
            long networkId,
            int wireCount,
            long activeVoltage,
            String voltageTierName,
            long maxVoltage,
            long currentMicroAmps,
            long maxAmps,
            long inspectedWireMicroAmps,
            long inspectedWireMaxAmps,
            List<PowerNode> gridControllers,
            long inputPower,
            long outputPower,
            long lossPower,
            List<TransferRecord> transfers
    ) {
    }

    public record TransferRecord(
            PowerNode source,
            PowerNode destination,
            long voltage,
            long inputPower,
            long outputPower,
            long lossPower,
            int wireDistance
    ) {
    }

    private record SourceProfile(long voltage, long amps, long availablePower, boolean demandLimited) {
    }

    private record NetworkScan(
            long networkId,
            List<PowerNode> wires,
            List<EnergyEndpoint> sinks,
            List<PowerNode> gridControllers,
            List<GridController.Node> feeds,
            List<PowerNode> fuses,
            Long2LongOpenHashMap wireMaxAmps,
            Long2LongOpenHashMap wireMaxVoltages,
            String voltageTierName,
            long maxVoltage,
            long maxAmps
    ) {
        private int wireCount() {
            return this.wires.size();
        }

        private boolean hasGridController() {
            return !this.gridControllers.isEmpty();
        }
    }

    private record EnergyEndpoint(
            PowerNode pos,
            PowerEndpoint storage,
            @Nullable GridController.Node outputController,
            long routeLossPerAmpPpm,
            int wireDistance,
            List<PowerNode> routeWires
    ) {
    }

    private record WireVisit(PowerNode pos, long pathLossPerAmpPpm, int wireDistance) {
    }

    private record PathCost(long pathLossPerAmpPpm, int wireDistance) {
        private boolean isBetterThan(PathCost other) {
            return this.pathLossPerAmpPpm < other.pathLossPerAmpPpm
                    || this.pathLossPerAmpPpm == other.pathLossPerAmpPpm
                    && this.wireDistance < other.wireDistance;
        }
    }

    private record EndpointFace(PowerNode node,Direction face){}
    private static void watch(PowerNode node,Direction face){
        var r=runtime(node.level());var key=new EndpointFace(node,face);
        var cache=r.watchers.computeIfAbsent(key,k->net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,node.level(),node.pos(),face,()->!r.closed,()->r.pending.add(node)));
        cache.getCapability();
    }
    private static void flush(ServerLevel level){var r=runtime(level);if(!r.pending.isEmpty()){var pending=java.util.List.copyOf(r.pending);r.pending.clear();for(var n:pending)changed(n.level(),n.pos());}}
    public static void neighbor(net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent event){
        if(event.getLevel() instanceof ServerLevel level){var r=LEVEL_RUNTIMES.get(level.getServer());if(r==null)return;var pos=event.getPos();if(r.fingerprints.containsKey(new PowerNode(level,pos))){changed(level,pos);return;}for(var d:Direction.values())if(r.fingerprints.containsKey(new PowerNode(level,pos.relative(d)))){changed(level,pos);return;}}
    }
    public static void touch(ServerLevel level,net.minecraft.core.BlockPos pos){
        var r=runtime(level);var node=new PowerNode(level,pos);int hash=level.getBlockState(pos).hashCode();
        for(var d:Direction.values()){var next=pos.relative(d);hash=31*hash+WireBlock.getPortMode(level,pos,d).ordinal();if(level.hasChunkAt(next)){hash=31*hash+level.getBlockState(next).hashCode();hash=31*hash+System.identityHashCode(level.getBlockEntity(next));}}
        var old=r.fingerprints.put(node,hash);if(old==null||old!=hash){changed(level,pos);for(var d:Direction.values()){var next=pos.relative(d);if(WormholeLinks.surface(level,next,d.getOpposite()))WormholeRuntime.changed(level,WormholeBlock.center(level.getBlockState(next),next));}}
    }
    public static WireEnergyTransfer.NetworkSnapshot inspectNative(ServerLevel level,net.minecraft.core.BlockPos pos){
        var s=inspectNetwork(level,new PowerNode(level,pos));return new WireEnergyTransfer.NetworkSnapshot(s.networkId(),s.wireCount(),s.activeVoltage(),s.voltageTierName(),s.maxVoltage(),s.currentMicroAmps(),s.maxAmps(),s.inspectedWireMicroAmps(),s.inspectedWireMaxAmps(),s.gridControllers().stream().map(PowerNode::pos).toList(),s.inputPower(),s.outputPower(),s.lossPower(),s.transfers().stream().map(t->new WireEnergyTransfer.TransferRecord(t.source().pos(),t.destination().pos(),t.voltage(),t.inputPower(),t.outputPower(),t.lossPower(),t.wireDistance())).toList());
    }
    private record ScanKey(PowerNode start,PowerNode source,boolean sinks,long voltage) {}
    public static NetworkSpace space(ServerLevel level){return runtime(level).space;}
    public static void changed(ServerLevel level){var r=LEVEL_RUNTIMES.get(level.getServer());if(r!=null){r.scans.clear();r.handled.clear();r.components.clear();}}
    public static void changed(ServerLevel level, net.minecraft.core.BlockPos pos) {
        var r = LEVEL_RUNTIMES.get(level.getServer());
        if (r == null) return;
        var affected = new java.util.HashSet<PowerNode>();
        affected.add(new PowerNode(level, pos));
        for (var d : Direction.values()) affected.add(new PowerNode(level, pos.relative(d)));
        invalidate(r, affected);
    }
    public static void controllersChanged(ServerLevel level, List<GridController.Node> members) {
        var r = LEVEL_RUNTIMES.get(level.getServer());
        if (r == null) return;
        var affected = new java.util.HashSet<PowerNode>();
        for (var member : members) {
            for (var d : Direction.values()) affected.add(new PowerNode(level, member.getBlockPos().relative(d)));
        }
        invalidate(r, affected);
    }
    // A chunk in the middle of a route may contain only wires, with both endpoints still loaded.
    static void unloadGridWires(ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk) {
        var r = LEVEL_RUNTIMES.get(level.getServer());
        if (r == null || r.components.isEmpty()) return;
        var affected = new java.util.HashSet<PowerNode>();
        for (var be : chunk.getBlockEntities().values()) {
            if (!(be instanceof dev.gridengineering.block.entity.WireBlockEntity)) continue;
            var node = new PowerNode(level, be.getBlockPos());
            var component = r.components.get(node);
            if (component != null && component.shared()) affected.add(node);
        }
        if (!affected.isEmpty()) invalidate(r, affected);
    }
    private static void invalidate(LevelRuntime r, java.util.Set<PowerNode> affected) {
        var seen = new java.util.IdentityHashMap<Component, Boolean>();
        for (var n : List.copyOf(affected)) {
            var component = r.components.get(n);
            if (component != null && seen.put(component, true) == null) affected.addAll(component.wires());
        }
        for (var n : affected) {
            r.handled.remove(n);
            r.components.remove(n);
        }
        r.scans.entrySet().removeIf(e -> affected.contains(e.getKey().start())
                || e.getValue().wires().stream().anyMatch(affected::contains));
    }
    public static void clear(ServerLevel level){if(level==level.getServer().overworld()){var r=LEVEL_RUNTIMES.remove(level.getServer());if(r!=null){r.closed=true;r.watchers.clear();}}else changed(level);}
    private record Component(List<PowerNode> wires, @Nullable NetworkScan scan) {
        boolean shared() { return scan != null; }
    }
    public static boolean handles(ServerLevel level, net.minecraft.core.BlockPos pos) {
        flush(level);
        var r = runtime(level);
        var node = new PowerNode(level, pos);
        var known = r.handled.get(node);
        if (known != null) return known;
        var scan = scanNetwork(level, node, null, false, 0);
        boolean shared = !scan.fuses().isEmpty() ||
                scan.gridControllers().stream().anyMatch(n -> n.blockEntity() instanceof GridController.Node);
        boolean connected = shared || scan.wires().stream().anyMatch(w -> {
            for (var d : Direction.values())
                if (WormholeLinks.surface(w.level(), w.pos().relative(d), d.getOpposite())) return true;
            return false;
        });
        var component = new Component(scan.wires(), shared ? scan : null);
        for (var w : scan.wires()) {
            r.handled.put(w, connected);
            r.components.put(w, component);
        }
        return connected;
    }
    private static final class LevelRuntime {
        final NetworkSpace space=new NetworkSpace();
        boolean closed;
        final java.util.Set<PowerNode> pending=new java.util.HashSet<>();
        final Map<EndpointFace,net.neoforged.neoforge.capabilities.BlockCapabilityCache<net.neoforged.neoforge.energy.IEnergyStorage,Direction>> watchers=new HashMap<>();
        final Map<PowerNode,Integer> fingerprints=new HashMap<>();
        final Map<ScanKey,NetworkScan> scans=new LinkedHashMap<>(16,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<ScanKey,NetworkScan> e){return size()>4096;}};
        final Map<PowerNode,Boolean> handled=new HashMap<>();
        final Map<PowerNode, Component> components = new HashMap<>();
        private final Long2LongOpenHashMap sourceTransferTicks = new Long2LongOpenHashMap();
        private final Map<Long, NetworkTickState> networkStates = new HashMap<>();

        private LevelRuntime() {
            this.sourceTransferTicks.defaultReturnValue(Long.MIN_VALUE);
        }
    }

    private static final class NetworkTickState {
        private long tick = Long.MIN_VALUE;
        private long activeVoltage;
        private final WireCurrent current = new WireCurrent();
        private long inputPower;
        private long outputPower;
        private long lossPower;
        private boolean burned;
        private boolean tripped;
        private final Long2LongOpenHashMap destinationLoads = new Long2LongOpenHashMap();
        private final List<TransferRecord> transfers = new ArrayList<>();

        private NetworkTickState() {
            this.destinationLoads.defaultReturnValue(0L);
        }

        private void reset(long gameTime) {
            this.tick = gameTime;
            this.activeVoltage = 0L;
            this.current.reset();
            this.inputPower = 0L;
            this.outputPower = 0L;
            this.lossPower = 0L;
            this.burned = false;
            this.tripped = false;
            this.destinationLoads.clear();
            this.transfers.clear();
        }

        private long destinationLoad(PowerNode destination) {
            return this.destinationLoads.get(destination.asLong());
        }

        private long wireLoad(PowerNode wirePos) {
            return this.current.wireMicroAmps(wirePos.asLong());
        }

        private void recordTransfer(
                PowerNode source,
                PowerNode destination,
                long voltage,
                long inputAmount,
                long outputAmount,
                long lostAmount,
                int wireDistance,
                List<PowerNode> routeWires
        ) {
            this.activeVoltage = Math.max(this.activeVoltage, voltage);
            this.current.record(voltage, inputAmount, routeWires, PowerNode::asLong);
            this.inputPower = saturatedAdd(this.inputPower, inputAmount);
            this.outputPower = saturatedAdd(this.outputPower, outputAmount);
            this.lossPower = saturatedAdd(this.lossPower, lostAmount);
            this.destinationLoads.addTo(destination.asLong(), outputAmount);

            for (int index = 0; index < this.transfers.size(); index++) {
                TransferRecord transfer = this.transfers.get(index);
                if (transfer.source().equals(source)
                        && transfer.destination().equals(destination)
                        && transfer.voltage() == voltage
                        && transfer.wireDistance() == wireDistance) {
                    this.transfers.set(
                            index,
                            new TransferRecord(
                                    transfer.source(),
                                    transfer.destination(),
                                    voltage,
                                    saturatedAdd(transfer.inputPower(), inputAmount),
                                    saturatedAdd(transfer.outputPower(), outputAmount),
                                    saturatedAdd(transfer.lossPower(), lostAmount),
                                    wireDistance
                            )
                    );
                    return;
                }
            }

            this.transfers.add(
                    new TransferRecord(
                            source.immutable(),
                            destination.immutable(),
                            voltage,
                            inputAmount,
                            outputAmount,
                            lostAmount,
                            wireDistance
                    )
            );
        }
    }
}


