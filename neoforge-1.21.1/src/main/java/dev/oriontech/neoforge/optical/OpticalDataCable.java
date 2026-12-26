package dev.oriontech.neoforge.optical;

import dev.gridengineering.registry.ModContent;
import dev.gridengineering.registry.ModTags;
import dev.gridengineering.wire.WireConnectionGrid;
import dev.oriontech.neoforge.databank.DataAccessHatch;
import dev.oriontech.neoforge.pipe.NetworkPipe;
import dev.oriontech.neoforge.pipe.PipeBlock;
import dev.oriontech.neoforge.pipe.PipeConnectionData;
import dev.oriontech.neoforge.pipe.PipeConnections;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.pipe.PipePort;
import dev.oriontech.neoforge.pipe.PipePortSync;
import net.minecraft.world.level.Level;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

public final class OpticalDataCable extends NetworkPipe {
    public static final DeferredBlock<OpticalDataCable> BLOCK =
            ModBlocks.BLOCKS.register("optical_data_cable", OpticalDataCable::new);

    public static void initialize() {
        ModItems.ITEMS.registerSimpleBlockItem("optical_data_cable", BLOCK);
    }

    private static final VoxelShape[] SHAPES = new VoxelShape[64];
    static {
        for (int mask = 0; mask < 64; mask++) {
            var shape = box(6, 6, 6, 10, 10, 10);
            for (var d : FACES) {
                if ((mask & (1 << d.ordinal())) == 0) continue;
                int x = 6 * d.getStepX(), y = 6 * d.getStepY(), z = 6 * d.getStepZ();
                shape = Shapes.or(shape, box(6 + Math.min(0,x), 6 + Math.min(0,y), 6 + Math.min(0,z),
                        10 + Math.max(0,x), 10 + Math.max(0,y), 10 + Math.max(0,z)));
            }
            SHAPES[mask] = shape.optimize();
        }
    }

    @Override protected PipeConnectionData connections(ServerLevel level) {
        return PipeConnectionData.forOptical(level);
    }

    @Override protected boolean terminal(BlockState state, Direction face) {
        return isTerminal(state);
    }

    public static boolean isTerminal(BlockState state) {
        return state.is(NFContent.DATA_HATCH.get()) || state.getBlock() instanceof DataAccessHatch;
    }

    // Optical ports are named from the attached device: red sends, green receives.
    static PipePort effectivePort(BlockState state, PipePort configured) {
        var explicit = explicitPort(state, configured);
        if (explicit != PipePort.NONE) return explicit;
        if (state.getBlock() instanceof DataAccessHatch hatch)
            return hatch.output ? PipePort.OUTPUT : PipePort.INPUT;
        return state.is(NFContent.DATA_HATCH.get()) ? PipePort.INPUT : PipePort.NONE;
    }

    public static PipePort explicitPort(BlockState state, PipePort configured) {
        if (configured != PipePort.INPUT && configured != PipePort.OUTPUT) return PipePort.NONE;
        return isTerminal(state) ? configured : PipePort.NONE;
    }

    private static PipePort nextPort(PipePort current) {
        return switch (current) {
            case INPUT -> PipePort.OUTPUT;
            case OUTPUT -> PipePort.NONE;
            default -> PipePort.INPUT;
        };
    }

    @Override protected void changed(ServerLevel level, BlockPos pos) {
        OpticalNetworks.changed(level, pos);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !next.is(this) && PipePort.marked(connections(server).at(pos).modes()))
            PipePortSync.changed(server, pos, 0);
        super.onRemove(state, level, pos, next, moving);
    }

    public static boolean showGrid(Player player) {
        return !player.isSecondaryUseActive() && (player.getMainHandItem().is(ModTags.WIRE_CUTTERS)
                || player.getOffhandItem().is(ModTags.WIRE_CUTTERS));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (ctx instanceof EntityCollisionContext e && e.getEntity() instanceof Player p && showGrid(p))
            return Shapes.block();
        return getCollisionShape(state, level, pos, ctx);
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int mask = 0;
        for (var d : FACES) if (connected(state, d)) mask |= 1 << d.ordinal();
        return SHAPES[mask];
    }

    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        var tool = event.getItemStack();
        var pos = event.getPos();
        if (!tool.is(ModTags.WIRE_CUTTERS) || !event.getLevel().getBlockState(pos).is(BLOCK.get())
                || player.isSpectator() || !player.mayBuild() || event.getUseBlock() == TriState.FALSE
                || event.getUseItem() == TriState.FALSE || !player.mayUseItemAt(pos, event.getFace(), tool)) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!(event.getLevel() instanceof ServerLevel server)) return;
        var hit = event.getHitVec();
        if (player.isSecondaryUseActive()) {
            var side = WireConnectionGrid.directionForWireShapeHit(pos, hit.getLocation(), hit.getDirection());
            var next = pos.relative(side);
            var connections = PipeConnectionData.forOptical(server);
            if (!BLOCK.get().linked(server, pos, side, connections)) return;
            var neighbor = server.getBlockState(next);
            if (!isTerminal(neighbor)) return;
            var settings = connections.at(pos);
            var mode = nextPort(PipePort.decode(settings.modes(), side));
            var updated = settings.withMode(side, mode);
            connections.put(pos, updated);
            PipePortSync.changed(server, pos, updated.modes());
            OpticalNetworks.changed(server, pos);
            PipeBlock.showMode(player, side, "gui.orionstech.optical." + mode.getSerializedName());
            return;
        }
        var side = PipeBlock.gridDirection(pos, hit, player);
        var next = pos.relative(side);
        if (!server.hasChunkAt(next)) return;
        var neighbor = server.getBlockState(next);
        if (!neighbor.is(BLOCK.get()) && !isTerminal(neighbor)) return;
        boolean cut = BLOCK.get().toggle(server, pos, side) == PipeConnections.Action.CUT;
        if (cut && !tool.is(ModContent.NBB_WIRE_CUTTER.get()) && tool.isDamageableItem())
            tool.hurtAndBreak(1, player, event.getHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        PipeBlock.showMode(player, side, cut ? "mode.orionstech.pipe.cut" : "mode.orionstech.pipe.restored");
    }
}
