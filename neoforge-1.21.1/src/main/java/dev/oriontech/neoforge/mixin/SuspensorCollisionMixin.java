package dev.oriontech.neoforge.mixin;
import dev.oriontech.neoforge.suspensor.SuspensorMovement;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;

@Mixin(Entity.class)
public abstract class SuspensorCollisionMixin {
    @Inject(method="collectColliders",at=@At("RETURN"),cancellable=true)
    private static void orionstech$support(Entity entity,Level level,List<VoxelShape> entities,AABB query,CallbackInfoReturnable<List<VoxelShape>> result){
        var floor=SuspensorMovement.floor(entity,query);if(floor.isEmpty())return;
        var shapes=new java.util.ArrayList<>(result.getReturnValue());shapes.add(floor);result.setReturnValue(shapes);
    }
}
