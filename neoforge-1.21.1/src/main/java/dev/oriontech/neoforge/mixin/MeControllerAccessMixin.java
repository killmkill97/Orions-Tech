package dev.oriontech.neoforge.mixin;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.me.MeControllerAccess;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.List;
@Mixin(ApiMachineControllerBlockEntity.class)
public interface MeControllerAccessMixin extends MeControllerAccess {
    @Accessor(value="partPositions",remap=false) List<BlockPos> orionstech$parts();
    @Accessor(value="activeRecipe",remap=false) net.minecraft.resources.ResourceLocation orionstech$activeRecipe();
}
