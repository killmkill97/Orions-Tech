package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.pipe.PipeBlock;
import dev.oriontech.neoforge.tool.MachineRotation;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/** Consume the entire attack gesture, including a held click after the player releases sneak. */
public final class WrenchRotationInput {
    private static boolean consumed;

    private WrenchRotationInput() {}

    public static boolean intercept(boolean down, boolean press) {
        if (!down || press) consumed = false;
        if (!down || consumed) return consumed;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || !MachineRotation.showing(mc.player)
                || !(mc.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) return false;
        var pos = hit.getBlockPos();
        var state = mc.level.getBlockState(pos);
        var property = MachineRotation.facing(state);
        if (property == null) return false;
        consumed = true;
        if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
        if (press && mc.player.mayBuild()) {
            var target = PipeBlock.gridDirection(pos, hit, mc.player);
            if (property.getPossibleValues().contains(target) && state.getValue(property) != target) {
                PacketDistributor.sendToServer(new MachineRotation.Turn(pos, BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                        state.getValue(property), target));
                mc.player.swing(MachineRotation.hand(mc.player));
            }
        }
        return true;
    }
}
