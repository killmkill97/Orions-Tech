package dev.spacedcore.room;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.block.EnergyInputHatchBlock;
import dev.spacedcore.block.FluidHatchBlock;
import dev.spacedcore.block.RoomBridgeBlock;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.SpaceBaseEnvironment;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

/** Built-in room types. Additional room systems register through {@link RoomRegistry}. */
public final class RoomDefinitions {
    public static final ResourceLocation SPACE_BASE_ID =
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "space_base");
    private static final AtomicBoolean BOOTSTRAPPED = new AtomicBoolean();

    private RoomDefinitions() {
    }

    public static void bootstrap() {
        if (!BOOTSTRAPPED.compareAndSet(false, true)) {
            return;
        }

        CuboidRoomValidator.ShellRules spaceBaseShell = new CuboidRoomValidator.ShellRules() {
            @Override
            public boolean isCeilingScanBlock(net.minecraft.world.level.block.state.BlockState state) {
                return state.is(RoomTags.SPACE_CASING) || state.is(RoomTags.SPACE_GLASS);
            }

            @Override
            public boolean matches(
                    net.minecraft.server.level.ServerLevel level,
                    net.minecraft.core.BlockPos pos,
                    net.minecraft.world.level.block.state.BlockState state,
                    CuboidRoomValidator.ShellRole role
            ) {
                return switch (role) {
                    case CONTROLLER -> state.is(NFContent.SPACE_BASE_CONTROLLER.get());
                    case EDGE -> state.is(RoomTags.SPACE_CASING);
                    case FLOOR -> state.is(RoomTags.SPACE_CASING)
                            || isFluidHatch(state)
                            || isEnergyHatch(state);
                    case CEILING -> state.is(RoomTags.SPACE_CASING) || state.is(RoomTags.SPACE_GLASS);
                    case WALL -> state.is(RoomTags.SPACE_CASING)
                            || state.is(RoomTags.SPACE_GLASS)
                            || this.isDoor(state)
                            || isFluidHatch(state)
                            || isEnergyHatch(state);
                };
            }

            @Override
            public boolean isDoor(net.minecraft.world.level.block.state.BlockState state) {
                return state.is(Blocks.IRON_DOOR);
            }
        };

        RoomRegistry.register(new RoomDefinition(
                SPACE_BASE_ID,
                (level, controller) -> CuboidRoomValidator.validate(
                        level,
                        controller,
                        5,
                        25,
                        true,
                        spaceBaseShell
                ),
                new RoomPowerProfile(
                        SpaceBaseEnvironment.POWER_PER_TICK,
                        SpaceBaseEnvironment.POWER_PER_TICK,
                        1,
                        1,
                        1L,
                        1,
                        SpaceBaseEnvironment.MAX_SATURATION
                ),
                SpaceBaseEnvironment.ENVIRONMENT
        ));
    }

    private static boolean isEnergyHatch(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock() instanceof dev.oriontech.neoforge.laser.LaserPorts.Input
                || state.getBlock() instanceof EnergyInputHatchBlock
                || state.getBlock() instanceof RoomBridgeBlock bridge
                && bridge.kind() == RoomBridgeBlock.Kind.ENERGY;
    }

    private static boolean isFluidHatch(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock() instanceof FluidHatchBlock block
                && block.role() == dev.spacedcore.multiblock.PartRole.FLUID_INPUT;
    }
}
