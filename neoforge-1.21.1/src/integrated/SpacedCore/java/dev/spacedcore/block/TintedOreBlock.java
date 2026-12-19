package dev.spacedcore.block;

import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.material.TintedMaterialCarrier;
import net.minecraft.world.level.block.Block;

/** Ore block whose overlay tint is supplied by its material. */
public final class TintedOreBlock extends Block implements TintedMaterialCarrier {
    private final NFMaterial material;

    public TintedOreBlock(Properties properties, NFMaterial material) {
        super(properties);
        this.material = material;
    }

    @Override
    public NFMaterial material() {
        return this.material;
    }
}
