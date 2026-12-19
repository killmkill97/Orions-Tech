package dev.kmutliblock.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

/** Shared, transient casing visual assigned while this hatch belongs to a formed multiblock. */
public abstract class CasingCamouflagedHatchBlockEntity extends BlockEntity {
    private static final String UPDATE_CASING_TAG = "MultiblockCasing";

    private @Nullable ResourceLocation multiblockCasing;

    protected CasingCamouflagedHatchBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public final @Nullable BlockState multiblockCasingState() {
        if (this.multiblockCasing == null) return null;
        Block block = BuiltInRegistries.BLOCK.getOptional(this.multiblockCasing).orElse(null);
        return block == null ? null : block.defaultBlockState();
    }

    public final void setMultiblockCasing(@Nullable ResourceLocation casing) {
        if (java.util.Objects.equals(this.multiblockCasing, casing)) return;
        this.multiblockCasing = casing;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (this.multiblockCasing != null) tag.putString(UPDATE_CASING_TAG, this.multiblockCasing.toString());
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        this.applyCasingTag(tag);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet,
            HolderLookup.Provider registries) {
        // NeoForge's default packet handler calls loadWithComponents, not handleUpdateTag.
        // Only update this transient visual; loading the tag would clear hatch inventory.
        this.applyCasingTag(packet.getTag());
    }

    private void applyCasingTag(@Nullable CompoundTag tag) {
        ResourceLocation previous = this.multiblockCasing;
        this.multiblockCasing = tag != null && tag.contains(UPDATE_CASING_TAG)
                ? ResourceLocation.tryParse(tag.getString(UPDATE_CASING_TAG)) : null;
        if (!java.util.Objects.equals(previous, this.multiblockCasing)) {
            this.requestModelDataUpdate();
            if (this.level != null) {
                this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
                // Connected casing models at neighboring hatch positions must refresh as well.
                for (var direction : net.minecraft.core.Direction.values()) {
                    BlockPos neighbor = this.worldPosition.relative(direction);
                    if (this.level.getBlockEntity(neighbor) instanceof CasingCamouflagedHatchBlockEntity hatch) {
                        hatch.requestModelDataUpdate();
                        this.level.sendBlockUpdated(neighbor, hatch.getBlockState(), hatch.getBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }
}
