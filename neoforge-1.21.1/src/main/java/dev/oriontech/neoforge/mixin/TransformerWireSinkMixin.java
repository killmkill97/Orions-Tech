package dev.oriontech.neoforge.mixin;
import dev.gridengineering.energy.PowerEndpoint;
import dev.oriontech.neoforge.transformer.WireSinkView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(targets="dev.gridengineering.energy.WireEnergyTransfer$EnergyEndpoint",remap=false)
public interface TransformerWireSinkMixin extends WireSinkView {
 @Accessor("storage") PowerEndpoint orionstech$endpoint();
 @Accessor("pos") net.minecraft.core.BlockPos orionstech$pos();
}
