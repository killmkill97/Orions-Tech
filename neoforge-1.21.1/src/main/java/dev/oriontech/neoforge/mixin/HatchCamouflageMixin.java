package dev.oriontech.neoforge.mixin;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.multiblock.MultiblockCamouflage;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

/** 원본 구조 검사도 OT의 주기 갱신과 같은 카모 정책으로 해치를 동기화한다. */
@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class HatchCamouflageMixin {
 @Inject(method="updateHatchCasings",at=@At("HEAD"),cancellable=true,remap=false)
 private void orionstech$stableCasing(ServerLevel level,List<BlockPos> previous,List<BlockPos> current,ResourceLocation casing,CallbackInfo callback){
  if(MultiblockCamouflage.synchronize((ApiMachineControllerBlockEntity)(Object)this,level,previous,current,casing))callback.cancel();
 }
}
