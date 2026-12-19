package dev.oriontech.neoforge.grid;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.machine.MachineDestruction;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.wormhole.WormholePower;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.*;

import java.util.*;

/** The six directional properties mark inputs. Adjacent controllers share a passive, unbuffered bus. */
public final class GridController extends BaseEntityBlock {
    public static final String ID = "grid_controller";
    public static final BooleanProperty ACTIVE = BlockStateProperties.POWERED;
    public static final DeferredBlock<GridController> BLOCK = ModBlocks.BLOCKS.register(ID, () ->
            new GridController(Properties.of().strength(3, 6).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Node>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register(ID, () -> BlockEntityType.Builder.of(Node::new, BLOCK.get()).build(null));

    public static void initialize() { ModItems.ITEMS.registerSimpleBlockItem(ID, BLOCK); }

    private GridController(Properties properties) {
        super(properties);
        var state = defaultBlockState().setValue(ACTIVE, false);
        for (Direction face : Direction.values()) state = state.setValue(input(face), false);
        registerDefaultState(state);
    }

    public static BooleanProperty input(Direction face) { return PipeBlock.PROPERTY_BY_DIRECTION.get(face); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
        for (Direction face : Direction.values()) builder.add(input(face));
    }
    @Override protected MapCodec<GridController> codec() { return simpleCodec(GridController::new); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Node(pos, state); }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        var result = state;
        for (var face : Direction.values()) result = result.setValue(input(rotation.rotate(face)), state.getValue(input(face)));
        return result;
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        var result = state;
        for (var face : Direction.values()) result = result.setValue(input(mirror.mirror(face)), state.getValue(input(face)));
        return result;
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (level instanceof ServerLevel server && !old.is(this)) added(server, pos);
    }

    private static void added(ServerLevel level, BlockPos pos) {
        for (var face : Direction.values()) {
            var neighbor = pos.relative(face);
            if (level.hasChunkAt(neighbor) && level.getBlockEntity(neighbor) instanceof Node node) node.invalidate();
        }
        WormholePower.changed(level, pos);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof Node node) {
            if (node.group == null || node.group.voltage == 0) node.active(false);
            else node.group.checkSupply(level);
        }
    }

    public static final class Node extends BlockEntity {
        private Group group;
        public Node(BlockPos pos, BlockState state) { super(ENTITY.get(), pos, state); }

        public boolean inputFace(Direction face) { return getBlockState().getValue(input(face)); }
        public void toggle(Direction face) {
            if (!(level instanceof ServerLevel server) || isRemoved()) return;
            var next = worldPosition.relative(face);
            if (server.hasChunkAt(next) && server.getBlockState(next).is(BLOCK.get())) return;
            server.setBlock(worldPosition, getBlockState().cycle(input(face)), Block.UPDATE_ALL);
        }

        @Override public void setBlockState(BlockState state) {
            var old = getBlockState();
            super.setBlockState(state);
            // A face edit changes routes, but the powered group keeps its voltage.
            if (group != null && old != state && old.is(BLOCK.get()) && state.is(BLOCK.get())
                    && old.setValue(ACTIVE, state.getValue(ACTIVE)) != state && level instanceof ServerLevel server)
                WormholePower.changed(server, worldPosition);
        }

        @Override public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server) {
                added(server, worldPosition);
                if (getBlockState().getValue(ACTIVE)) server.scheduleTick(worldPosition, BLOCK.get(), 1);
            }
        }
        @Override public void setRemoved() { invalidate(); super.setRemoved(); }
        @Override public void onChunkUnloaded() { invalidate(); super.onChunkUnloaded(); }

        private void invalidate() {
            if (level instanceof ServerLevel server && group != null) {
                var old = group;
                for (Node node : old.members) {
                    node.group = null;
                    if (node.getBlockState().getValue(ACTIVE) && server.hasChunkAt(node.worldPosition))
                        server.scheduleTick(node.worldPosition, BLOCK.get(), 1);
                }
                WormholePower.controllersChanged(server, old.members);
            }
        }

        public Group group() {
            if (group == null) group = new Group((ServerLevel)level, this);
            return group;
        }

        private void active(boolean on) {
            if (isRemoved() || getBlockState().getValue(ACTIVE) == on || !level.hasChunkAt(worldPosition)
                    || level.getBlockEntity(worldPosition) != this) return;
            level.setBlock(worldPosition, getBlockState().setValue(ACTIVE, on), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    public static final class Group {
        private final List<Node> members = new ArrayList<>();
        private boolean valid = true;
        private long voltage, lastSupply = Long.MIN_VALUE;

        private Group(ServerLevel level, Node seed) {
            seed.group = this;
            members.add(seed);
            // Iterative flood fill. A straight line occupies one opposite pair, a cross occupies two.
            for (int i = 0; i < members.size(); i++) {
                Node current = members.get(i);
                int axes = 0, pairs = 0;
                for (Direction face : Direction.values()) {
                    var pos = current.getBlockPos().relative(face);
                    if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof Node other) || other.isRemoved()) continue;
                    int axis = 1 << face.getAxis().ordinal();
                    if ((axes & axis) != 0 && ++pairs >= 2) valid = false;
                    axes |= axis;
                    if (other.group != this) {
                        other.group = this;
                        members.add(other);
                    }
                }
            }
        }

        public List<Node> members() { return members; }
        public boolean valid() { return valid && members.getFirst().group == this; }

        public boolean supply(Node input, long incoming) {
            if (!valid() || input.group != this || input.isRemoved()) return false;
            var level = (ServerLevel)input.getLevel();
            long now = level.getGameTime();
            if (voltage != 0 && lastSupply >= now - 1 && voltage != incoming) {
                MachineDestruction.destroy(input);
                return false;
            }
            if (voltage == 0) {
                for (Node node : members) node.active(true);
                level.scheduleTick(members.getFirst().getBlockPos(), BLOCK.get(), 2);
            }
            voltage = incoming;
            lastSupply = now;
            return true;
        }

        private void checkSupply(ServerLevel level) {
            if (voltage == 0) return;
            if (lastSupply < level.getGameTime() - 1) {
                voltage = 0;
                for (Node node : members) node.active(false);
            } else {
                level.scheduleTick(members.getFirst().getBlockPos(), BLOCK.get(), 1);
            }
        }
    }
}
