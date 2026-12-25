package dev.oriontech.neoforge.tool;

import dev.oriontech.neoforge.pipe.PipeBlock;
import dev.oriontech.neoforge.pipe.PrecisionValve;
import dev.oriontech.neoforge.pipe.SignalPortBlock;
import dev.oriontech.neoforge.redstone.DirectionalGate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

/** The overlay and the server use the same front property. Secondary ports are never selected as fronts. */
public final class MachineRotation {
    private MachineRotation() {}

    @Nullable public static DirectionProperty facing(BlockState state) {
        if (!BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("orionstech")) return null;
        if (state.hasProperty(FACING)) return FACING;
        return state.hasProperty(HORIZONTAL_FACING) ? HORIZONTAL_FACING : null;
    }

    public static InteractionHand hand(Player player) {
        return PipeBlock.isWrench(player.getMainHandItem()) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    public static boolean showing(Player player) {
        return player.isShiftKeyDown() && !player.isSpectator()
                && (PipeBlock.isWrench(player.getMainHandItem()) || PipeBlock.isWrench(player.getOffhandItem()));
    }

    public record Turn(BlockPos pos, ResourceLocation source, Direction from, Direction target) implements CustomPacketPayload {
        private static final Type<Turn> TYPE = new Type<>(ResourceLocation.parse("orionstech:rotate_machine"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Turn> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeBlockPos(packet.pos);
            buf.writeResourceLocation(packet.source);
            buf.writeEnum(packet.from);
            buf.writeEnum(packet.target);
        }, buf -> new Turn(buf.readBlockPos(), buf.readResourceLocation(), buf.readEnum(Direction.class), buf.readEnum(Direction.class)));
        @Override public Type<?> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Turn.TYPE, Turn.CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) interact(player, packet);
        }));
    }

    private static void interact(ServerPlayer player, Turn packet) {
        var level = player.serverLevel();
        var pos = packet.pos();
        if (!showing(player) || !player.mayBuild() || !player.isAlive() || !level.hasChunkAt(pos)
                || !player.canInteractWithBlock(pos, 0) || !level.mayInteract(player, pos)) return;
        var state = level.getBlockState(pos);
        var property = facing(state);
        if (property == null || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(packet.source())
                || state.getValue(property) != packet.from() || packet.from() == packet.target()
                || !property.getPossibleValues().contains(packet.target())) return;
        if (!(player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !pos.equals(hit.getBlockPos())
                || !player.mayUseItemAt(pos, hit.getDirection(), player.getItemInHand(hand(player)))) return;
        var click = CommonHooks.onLeftClickBlock(player, pos, hit.getDirection(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        if (click.isCanceled() || click.getUseItem() == TriState.FALSE || click.getUseBlock() == TriState.FALSE
                || level.getBlockState(pos) != state) return;
        rotate(level, pos, state, packet.target());
    }

    static void rotate(ServerLevel level, BlockPos pos, BlockState state, Direction target) {
        var property = facing(state);
        if (property == null || !property.getPossibleValues().contains(target)) return;
        var current = state.getValue(property);
        if (current == target) return;
        BlockState next;
        if (state.getBlock() instanceof PrecisionValve valve && !valve.canConnect(level, pos, target)) return;
        if (current.getAxis().isHorizontal() && target.getAxis().isHorizontal()) {
            var turn = current.getOpposite() == target ? Rotation.CLOCKWISE_180
                    : current.getClockWise() == target ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90;
            // Generators and transformers rotate their output with the front.
            next = state.rotate(level, pos, turn).setValue(property, target);
        } else {
            next = state.setValue(property, target);
            if (state.getBlock() instanceof SignalPortBlock) {
                var signal = state.getValue(SignalPortBlock.SIGNAL);
                // A quarter turn in the plane of the two fronts also rotates the signal input.
                if (signal == target) signal = current.getOpposite();
                else if (signal == target.getOpposite()) signal = current;
                next = next.setValue(SignalPortBlock.SIGNAL, signal);
            }
        }
        if (!level.setBlock(pos, next, Block.UPDATE_ALL)) return;
        level.invalidateCapabilities(pos);
        if (level.getBlockEntity(pos) instanceof SignalPortBlock.Receiver receiver) receiver.sample();
        if (state.getBlock() instanceof DirectionalGate gate) gate.rotated(level, pos, current, target);
    }
}
