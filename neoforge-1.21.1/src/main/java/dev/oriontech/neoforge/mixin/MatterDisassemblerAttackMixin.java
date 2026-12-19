package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.disassembler.MatterDisassemblerRuntime;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Player.class)
public abstract class MatterDisassemblerAttackMixin {
    // 공격 자체는 유지하고 치명타·인챈트가 계산된 최종 타격량과 휩쓸기 피해만 0으로 만든다.
    @ModifyArg(method="attack",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),index=1)
    private float orionstech$directDamage(float amount){
        return MatterDisassemblerRuntime.damageDisabled((Player)(Object)this)?0:amount;
    }
    @ModifyArg(method="attack",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),index=1)
    private float orionstech$sweepDamage(float amount){
        return MatterDisassemblerRuntime.damageDisabled((Player)(Object)this)?0:amount;
    }
    @WrapWithCondition(method="attack",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/enchantment/EnchantmentHelper;doPostAttackEffects(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private boolean orionstech$allowAttackEffects(ServerLevel level,Entity target,DamageSource source){
        return !MatterDisassemblerRuntime.damageDisabled((Player)(Object)this);
    }
    @Redirect(method="attack",at=@At(value="INVOKE",target="Lnet/minecraft/world/damagesource/DamageSources;playerAttack(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/damagesource/DamageSource;"))
    private DamageSource orionstech$disassemble(DamageSources sources,Player player,Entity target){return MatterDisassemblerRuntime.source(player,target,sources.playerAttack(player));}
}
