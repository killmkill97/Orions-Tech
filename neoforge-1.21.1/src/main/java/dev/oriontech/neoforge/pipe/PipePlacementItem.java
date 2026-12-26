package dev.oriontech.neoforge.pipe;

import dev.gridengineering.wire.WireConnectionGrid;
import dev.oriontech.neoforge.itempipe.ItemPipeBlock;
import dev.oriontech.neoforge.itempipe.ItemPipeConnectionData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The clicked pipe is the only pipe that may join a new segment on placement. */
public final class PipePlacementItem extends BlockItem {
    public PipePlacementItem(Block block) {
        super(block, new Properties());
    }

    private static boolean peers(Block pipe, Block other) {
        return pipe == other || pipe instanceof PipeBlock && other instanceof PipeBlock
                || pipe instanceof ItemPipeBlock && other instanceof ItemPipeBlock;
    }

    public static boolean matches(Block pipe, ItemStack held) {
        return held.getItem() instanceof PipePlacementItem item && peers(pipe, item.getBlock());
    }

    public static boolean showsGrid(Block pipe, Player player) {
        return !player.isSpectator() && (matches(pipe, player.getMainHandItem()) || matches(pipe, player.getOffhandItem()));
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        if (player != null && !context.replacingClickedOnBlock()) {
            var face = context.getClickedFace();
            var origin = context.getClickedPos().relative(face.getOpposite());
            if (peers(getBlock(), level.getBlockState(origin).getBlock())) {
                var side = WireConnectionGrid.directionForHit(origin, context.getClickLocation(), face, player.getDirection());
                var target = origin.relative(side);
                if (!level.isInWorldBounds(target) || !level.hasChunkAt(target)
                        || !level.mayInteract(player, target) || !player.mayUseItemAt(target, side, context.getItemInHand()))
                    return InteractionResult.FAIL;
                // Redirect before vanilla checks replaceability, collision and placement permissions.
                context = BlockPlaceContext.at(context, origin, side);
            }
        }
        return super.place(context);
    }

    static Direction source(Block pipe, BlockPlaceContext context) {
        if (context.getPlayer() == null || context.replacingClickedOnBlock()) return null;
        var side = context.getClickedFace().getOpposite();
        var anchor = context.getClickedPos().relative(side);
        return peers(pipe, context.getLevel().getBlockState(anchor).getBlock()) ? side : null;
    }

    public static BlockState initialState(Block pipe, BlockPlaceContext context) {
        var state = pipe.defaultBlockState();
        var source = source(pipe, context);
        var level = context.getLevel();
        var pos = context.getClickedPos();
        for (var side : NetworkPipe.FACES) {
            var next = pos.relative(side);
            if (!level.hasChunkAt(next)) continue;
            boolean connect = peers(pipe, level.getBlockState(next).getBlock()) ? side == source
                    : pipe instanceof ItemPipeBlock ? ItemPipeBlock.connects(level, pos, side)
                    : PipeBlock.connects(level, pos, side);
            if (connect) state = state.setValue(PipeBlock.PORTS[side.ordinal()], PipePort.AUTO);
        }
        return state;
    }

    // The initial state carries the selected side through NeoForge's placement snapshot.
    // Persist cuts only on the new segment. Wrench cuts are stored on both ends.
    public static void placed(ServerLevel level, BlockPos pos, BlockState state) {
        Block pipe = state.getBlock();
        for (var side : NetworkPipe.FACES) {
            var next = pos.relative(side);
            if (!level.hasChunkAt(next) || !peers(pipe, level.getBlockState(next).getBlock())) continue;
            boolean selected = pipe instanceof NetworkPipe ? NetworkPipe.connected(state, side)
                    : PipeBlock.port(state, side) != PipePort.NONE;
            setCut(level, pipe, selected ? next : pos, selected ? side.getOpposite() : side, !selected);
        }
    }

    public static void removed(ServerLevel level, BlockPos pos, Block pipe) {
        for (var side : NetworkPipe.FACES) {
            var next = pos.relative(side);
            if (!level.hasChunkAt(next) || !peers(pipe, level.getBlockState(next).getBlock())) continue;
            // A placement-only cut expires with the adjacent pipe, so a machine can use its place.
            boolean manual = pipe instanceof ItemPipeBlock ? ItemPipeConnectionData.get(level).at(pos).cut(side)
                    : connections(level, pipe).at(pos).cut(side);
            if (!manual) setCut(level, pipe, next, side.getOpposite(), false);
        }
    }

    private static PipeConnectionData connections(ServerLevel level, Block pipe) {
        return pipe instanceof NetworkPipe network ? network.connections(level) : PipeConnectionData.get(level);
    }

    private static void setCut(ServerLevel level, Block pipe, BlockPos pos, Direction side, boolean cut) {
        if (pipe instanceof ItemPipeBlock) {
            var data = ItemPipeConnectionData.get(level);
            var settings = data.at(pos);
            if (settings.cut(side) != cut) data.put(pos, settings.cut(side, cut));
        } else {
            var data = connections(level, pipe);
            var settings = data.at(pos);
            if (settings.cut(side) != cut) data.put(pos, settings.cut(side, cut));
        }
    }
}
