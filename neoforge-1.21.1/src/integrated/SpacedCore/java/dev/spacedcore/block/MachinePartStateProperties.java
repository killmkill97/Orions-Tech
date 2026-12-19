package dev.spacedcore.block;

import net.minecraft.world.level.block.state.properties.EnumProperty;

public final class MachinePartStateProperties {
    public static final EnumProperty<MachinePartSkin> MACHINE_SKIN =
            EnumProperty.create("machine_skin", MachinePartSkin.class);

    private MachinePartStateProperties() {
    }
}
