package dev.spacedcore.fluid;

import java.util.function.Consumer;
import dev.oriontech.neoforge.registry.ModFluids;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

/** Client-colored gas type used by SpacedCore's registry-only gases. */
public final class NFGasFluidType extends FluidType {

    private final int tintColor;

    public NFGasFluidType(Properties properties, int tintColor) {
        super(properties);
        this.tintColor = tintColor;
    }

    public int tintColor() {
        return this.tintColor;
    }

    @Override
    public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
        consumer.accept(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return ModFluids.STORED_FLUID_TEXTURE;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return ModFluids.STORED_FLUID_TEXTURE;
            }

            @Override
            public int getTintColor() {
                return NFGasFluidType.this.tintColor;
            }

            @Override
            public int getTintColor(FluidStack stack) {
                return NFGasFluidType.this.tintColor;
            }
        });
    }
}
