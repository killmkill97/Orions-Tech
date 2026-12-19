package dev.oriontech.neoforge.laser;

import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Client display only. An unverified route is never restored from disk. */
public final class BeamDisplay {
    public interface Owner { BeamDisplay beams(); }
    private static final int CENTER = 1 << 16;
    private final int[] directions = new int[6];
    private int[] contacts;

    public void set(BlockEntity owner, Direction face, int distance, NFVoltageTier tier) {
        set(owner, face, distance, tier, false);
    }

    // Crossing beams can share the same short collector segment.
    void contact(BlockEntity owner, Direction face, NFVoltageTier tier, boolean connected) {
        if (contacts == null) contacts = new int[6];
        int count = contacts[face.ordinal()] += connected ? 1 : -1;
        set(owner, face, count > 0 ? 1 : 0, tier, true);
    }

    void set(BlockEntity owner, Direction face, int distance, NFVoltageTier tier, boolean center) {
        int value = distance == 0 ? 0 : distance | (tier.ordinal() << 9) | (center ? CENTER : 0);
        if (directions[face.ordinal()] == value) return;
        directions[face.ordinal()] = value;
        if (!owner.isRemoved() && owner.getLevel() != null)
            owner.getLevel().sendBlockUpdated(owner.getBlockPos(), owner.getBlockState(), owner.getBlockState(), Block.UPDATE_CLIENTS);
    }

    public int distance(Direction face) { return directions[face.ordinal()] & 511; }
    public int tier(Direction face) { return (directions[face.ordinal()] & (CENTER - 1)) >>> 9; }
    public boolean endsAtCenter(Direction face) { return (directions[face.ordinal()] & CENTER) != 0; }
    public CompoundTag write(CompoundTag tag) { tag.putIntArray("OpticalBeams", directions); return tag; }
    public void read(CompoundTag tag) {
        int[] values = tag.getIntArray("OpticalBeams");
        if (values.length == 6) System.arraycopy(values, 0, directions, 0, 6);
    }
}
