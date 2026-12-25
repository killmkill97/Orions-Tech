package dev.spacedcore.space;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * A physical, non-colliding celestial body in the space-travel dimension.
 *
 * The astronomical radius is kept in world units on the entity rather than
 * being represented by a sky billboard. This lets the normal world renderer
 * and future navigation code use the same positions.
 */
public final class CelestialBodyEntity extends Entity {
    private static final EntityDataAccessor<String> BODY_ID =
            SynchedEntityData.defineId(CelestialBodyEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> BODY_NAME =
            SynchedEntityData.defineId(CelestialBodyEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> RADIUS_BLOCKS =
            SynchedEntityData.defineId(CelestialBodyEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COLOR =
            SynchedEntityData.defineId(CelestialBodyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> STAR =
            SynchedEntityData.defineId(CelestialBodyEntity.class, EntityDataSerializers.BOOLEAN);

    public CelestialBodyEntity(EntityType<? extends CelestialBodyEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = false;
        this.noCulling = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BODY_ID, "");
        builder.define(BODY_NAME, "");
        builder.define(RADIUS_BLOCKS, 0.01F);
        builder.define(COLOR, 0xFFFFFF);
        builder.define(STAR, false);
    }

    public void initialize(String id, String name, double radiusBlocks, int color, boolean star) {
        this.entityData.set(BODY_ID, id == null ? "" : id);
        this.entityData.set(BODY_NAME, name == null ? "" : name);
        this.entityData.set(RADIUS_BLOCKS, (float) Math.max(0.0001D, radiusBlocks));
        this.entityData.set(COLOR, color & 0xFFFFFF);
        this.entityData.set(STAR, star);
    }

    public String bodyId() {
        return this.entityData.get(BODY_ID);
    }

    public String bodyName() {
        return this.entityData.get(BODY_NAME);
    }

    public float radiusBlocks() {
        return this.entityData.get(RADIUS_BLOCKS);
    }

    public int bodyColor() {
        return this.entityData.get(COLOR);
    }

    public boolean isStar() {
        return this.entityData.get(STAR);
    }

    @Override
    public void tick() {
        // Orbital updates are performed by SpaceTravelCelestialManager. The
        // body itself is deliberately inert so distant catalog entries remain
        // static and do not cost a tick per entity.
        super.tick();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("BodyId", bodyId());
        tag.putString("BodyName", bodyName());
        tag.putFloat("RadiusBlocks", radiusBlocks());
        tag.putInt("Color", bodyColor());
        tag.putBoolean("Star", isStar());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        initialize(
                tag.getString("BodyId"),
                tag.getString("BodyName"),
                tag.getFloat("RadiusBlocks"),
                tag.getInt("Color"),
                tag.getBoolean("Star")
        );
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        // The normal renderer still applies frustum culling, but does not
        // discard bodies solely because their astronomical orbit is distant.
        // Ignore old compressed solar models even before the first catalog update.
        return distance < 4.0E16D && !SpaceTravelCelestialManager.renderedInSky(bodyId());
    }
}
