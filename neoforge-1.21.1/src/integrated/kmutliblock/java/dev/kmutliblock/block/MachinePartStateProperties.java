package dev.kmutliblock.block;

import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

public final class MachinePartStateProperties {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final EnumProperty<MachinePartSkin> MACHINE_SKIN =
            EnumProperty.create("machine_skin", MachinePartSkin.class);

    private MachinePartStateProperties() {
    }
}
