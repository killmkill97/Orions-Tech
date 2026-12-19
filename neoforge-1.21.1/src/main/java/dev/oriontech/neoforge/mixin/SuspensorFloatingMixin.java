package dev.oriontech.neoforge.mixin;
import dev.oriontech.neoforge.suspensor.SuspensorMovement;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 서버에서 소지 여부를 확인한 장치의 이동만 공중 부유 판정에서 제외한다. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class SuspensorFloatingMixin {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;
    @Inject(method="handleMovePlayer",at=@At("TAIL"))
    private void orionstech$movement(ServerboundMovePlayerPacket packet,CallbackInfo ci){if(SuspensorMovement.movementEnabled(player))clientIsFloating=false;}
}
