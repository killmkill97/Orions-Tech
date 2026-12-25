package dev.oriontech.neoforge.mixin;

import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "dev.gridengineering.energy.WireEnergyTransfer$NetworkScan", remap = false)
public interface WireScanAccess {
    @Accessor("sinks") List<TransformerWireSinkMixin> orionstech$sinks();
}
