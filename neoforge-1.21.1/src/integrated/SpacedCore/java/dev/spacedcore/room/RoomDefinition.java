package dev.spacedcore.room;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Extensible room type definition: structure validation and operating profile are independent. */
public record RoomDefinition(
        ResourceLocation id,
        StructureValidator validator,
        RoomPowerProfile powerProfile,
        RoomEnvironment environment
) {
    public RoomDefinition(
            ResourceLocation id,
            StructureValidator validator,
            RoomPowerProfile powerProfile
    ) {
        this(id, validator, powerProfile, RoomEnvironment.ALWAYS_READY);
    }

    @FunctionalInterface
    public interface StructureValidator {
        RoomValidationResult validate(ServerLevel level, BlockPos controllerPos);
    }
}
