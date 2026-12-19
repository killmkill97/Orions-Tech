package dev.spacedcore.room;

import net.minecraft.core.BlockPos;

/** Inclusive outer bounds of one formed room. */
public record RoomBounds(BlockPos min, BlockPos max) {
    public RoomBounds {
        if (min.getX() > max.getX() || min.getY() > max.getY() || min.getZ() > max.getZ()) {
            throw new IllegalArgumentException("Invalid room bounds");
        }
        min = min.immutable();
        max = max.immutable();
    }

    public int width() {
        return this.max.getX() - this.min.getX() + 1;
    }

    public int height() {
        return this.max.getY() - this.min.getY() + 1;
    }

    public int depth() {
        return this.max.getZ() - this.min.getZ() + 1;
    }

    public long totalVolume() {
        return (long) this.width() * this.height() * this.depth();
    }

    /** Machines must be strictly inside the shell, not embedded in it. */
    public boolean containsInterior(BlockPos pos) {
        return pos.getX() > this.min.getX() && pos.getX() < this.max.getX()
                && pos.getY() > this.min.getY() && pos.getY() < this.max.getY()
                && pos.getZ() > this.min.getZ() && pos.getZ() < this.max.getZ();
    }

    /** Includes the shell itself, useful for environmental protection at walls and doors. */
    public boolean containsShell(BlockPos pos) {
        return pos.getX() >= this.min.getX() && pos.getX() <= this.max.getX()
                && pos.getY() >= this.min.getY() && pos.getY() <= this.max.getY()
                && pos.getZ() >= this.min.getZ() && pos.getZ() <= this.max.getZ();
    }
}
