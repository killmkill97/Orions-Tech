package dev.oriontech.neoforge.mixin;
import dev.oriontech.neoforge.transformer.WireSourceView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(targets="dev.gridengineering.energy.WireEnergyTransfer$SourceProfile",remap=false)
public abstract class TransformerWireSourceMixin implements WireSourceView {
 @Unique private boolean orionstech$demandLimitedSource;
 @Accessor("voltage") public abstract long orionstech$voltage();
 @Accessor("amps") public abstract long orionstech$amps();
 @Override public boolean orionstech$demandLimited(){return orionstech$demandLimitedSource;}
 @Override public void orionstech$demandLimited(boolean value){orionstech$demandLimitedSource=value;}
}
