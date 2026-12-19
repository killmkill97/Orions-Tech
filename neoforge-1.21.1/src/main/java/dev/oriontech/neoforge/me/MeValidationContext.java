package dev.oriontech.neoforge.me;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
/** Mixin callbacks use a normal application class, never an inner class in the mixin package. */
public record MeValidationContext(BlockPos controller,ResourceLocation machine){}
