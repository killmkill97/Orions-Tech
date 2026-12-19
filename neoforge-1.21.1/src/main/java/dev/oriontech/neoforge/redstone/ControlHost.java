package dev.oriontech.neoforge.redstone;

import net.minecraft.core.Direction;

public interface ControlHost {
    Control control(Direction side);
    void setControl(Direction side,Control control);
}
