package dev.oriontech.neoforge.validation;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Optional base for a new controller. Existing machines do not extend this class.
 * Implementations must provide a stable version including definition, tags, orientation and parameters. */
public abstract class ValidationControllerBlockEntity extends BlockEntity {
    private UUID installation=UUID.randomUUID();
    private ShadowValidation.Handle handle;
    private CompoundTag checkpoint;

    protected ValidationControllerBlockEntity(BlockEntityType<?> type,BlockPos pos,BlockState state) {
        super(type,pos,state);
    }
    protected abstract ValidationPlan validationPlan();
    protected ShadowValidation.EntityProjection entityProjection() { return null; }
    public final ShadowValidation.Handle shadow() { return handle; }

    @Override public void onLoad() {
        super.onLoad();
        rebuildSubscription();
    }
    /** Call after changing orientation, definition, or the maximum candidate footprint. */
    public final void rebuildSubscription() {
        if(!(level instanceof ServerLevel server) || isRemoved()) return;
        if(handle!=null) handle.close();
        handle=ShadowValidation.install(server,worldPosition,installation,validationPlan(),entityProjection());
        handle.onDefinitionReload(this::rebuildSubscription);
        if(checkpoint!=null) { handle.restore(checkpoint); checkpoint=null; }
    }
    private void detach() {
        if(handle!=null) {
            checkpoint=handle.checkpoint();
            handle.close();
            handle=null;
        }
    }
    @Override public void onChunkUnloaded() { detach(); super.onChunkUnloaded(); }
    @Override public void setRemoved() { detach(); super.setRemoved(); }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);
        tag.putUUID("OTValidationInstallation",installation);
        CompoundTag saved=handle==null ? checkpoint : handle.checkpoint();
        if(saved!=null) tag.put("OTValidationCheckpoint",saved);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);
        if(tag.hasUUID("OTValidationInstallation")) installation=tag.getUUID("OTValidationInstallation");
        checkpoint=tag.contains("OTValidationCheckpoint",10) ? tag.getCompound("OTValidationCheckpoint") : null;
    }
}
