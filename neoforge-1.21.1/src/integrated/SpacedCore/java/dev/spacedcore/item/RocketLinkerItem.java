package dev.spacedcore.item;

import dev.spacedcore.registry.NFContent;
import dev.spacedcore.rocket.RocketFacilityBlockEntity;
import dev.spacedcore.rocket.RocketStructure;
import dev.spacedcore.rocket.OrbitalStations;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.PlanetaryTravelRoute;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;

/** Stores either a direct destination or a live rocket-station reference. */
public final class RocketLinkerItem extends Item {
    private static final String ASTEROID = "AsteroidId";
    private static final String PENDING_ASTEROID = "PendingAsteroid";
    private static final String STATION_DIMENSION = "StationDimension";
    private static final String STATION_POS = "StationPos";
    private static final String STATION_NAME = "StationName";
    private static final String TARGET_DIMENSION = "TargetDimension";
    private static final String TARGET_POS = "TargetPos";
    private static final String ORBIT_SYSTEM = "OrbitSystem";
    private static final String ORBIT_PLANET = "OrbitPlanet";
    private static final String SATELLITE_UUID = "SatelliteUuid";
    private static final String SATELLITE_NAME = "SatelliteName";
    private static final String PENDING_DIMENSION = "PendingAssignmentDimension";
    private static final String PENDING_POS = "PendingAssignmentPos";
    private static final String PENDING_STATION = "PendingAssignmentStation";

    public RocketLinkerItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static Optional<UUID> asteroid(ItemStack stack) {
        if (!(stack.getItem() instanceof RocketLinkerItem)) return Optional.empty();
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID(ASTEROID) ? Optional.of(tag.getUUID(ASTEROID)) : Optional.empty();
    }

    public static boolean unassigned(ItemStack stack) {
        if (!(stack.getItem() instanceof RocketLinkerItem)) return false;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return !tag.contains(ASTEROID) && !tag.contains(PENDING_ASTEROID) && !tag.contains(PENDING_DIMENSION)
                && !tag.contains(STATION_DIMENSION) && !tag.contains(TARGET_DIMENSION)
                && !tag.contains(ORBIT_SYSTEM) && !tag.contains(SATELLITE_UUID);
    }

    public static boolean assignMission(ItemStack stack, UUID target) {
        if (!unassigned(stack)) return false;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID(ASTEROID, target));
        return true;
    }

    public static void finishMission(ItemStack stack, UUID target) {
        if (asteroid(stack).filter(target::equals).isPresent()) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(ASTEROID));
        }
    }

    public static boolean setAsteroid(ItemStack stack, UUID id, Player player) {
        if (asteroid(stack).filter(id::equals).isPresent()) return true;
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if ((hasSatelliteOrOrbitData(stack) || station(stack).isPresent() || target(stack).isPresent())
                && !(data.hasUUID(PENDING_ASTEROID) && id.equals(data.getUUID(PENDING_ASTEROID)))) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                clearPendingAssignment(tag);
                tag.putUUID(PENDING_ASTEROID, id);
            });
            player.displayClientMessage(Component.translatable("message.orionstech.asteroid.confirm"), true);
            return false;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            clearPendingAssignment(tag);
            tag.remove(STATION_DIMENSION);
            tag.remove(STATION_POS);
            tag.remove(STATION_NAME);
            tag.remove(TARGET_DIMENSION);
            tag.remove(TARGET_POS);
            tag.remove(ORBIT_SYSTEM);
            tag.remove(ORBIT_PLANET);
            tag.remove(SATELLITE_UUID);
            tag.remove(SATELLITE_NAME);
            tag.putUUID(ASTEROID, id);
        });
        return true;
    }

    public static Optional<GlobalPos> target(ItemStack stack) {
        CompoundData data = readData(stack);
        if (data.dimension().isEmpty() || !data.hasPosition()) {
            return Optional.empty();
        }
        ResourceLocation dimension = ResourceLocation.tryParse(data.dimension());
        if (dimension == null) {
            return Optional.empty();
        }
        return Optional.of(GlobalPos.of(
                ResourceKey.create(Registries.DIMENSION, dimension),
                BlockPos.of(data.position())
        ));
    }

    /** Returns the persistent station reference stored by clicking an assembler. */
    public static Optional<GlobalPos> station(ItemStack stack) {
        CompoundData data = readData(stack);
        if (data.stationDimension().isEmpty() || !data.hasStationPosition()) {
            return Optional.empty();
        }
        ResourceLocation dimension = ResourceLocation.tryParse(data.stationDimension());
        if (dimension == null) {
            return Optional.empty();
        }
        return Optional.of(GlobalPos.of(
                ResourceKey.create(Registries.DIMENSION, dimension),
                BlockPos.of(data.stationPosition())
        ));
    }

    /** Stores a station reference (the assembler), not a precomputed landing coordinate. */
    public static void setStation(
            ItemStack stack,
            ResourceKey<Level> dimension,
            BlockPos assembler,
            String name
    ) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(ASTEROID);
            tag.remove(PENDING_ASTEROID);
            tag.putString(STATION_DIMENSION, dimension.location().toString());
            tag.putLong(STATION_POS, assembler.asLong());
            tag.putString(STATION_NAME, name == null ? "" : name);
            tag.remove(TARGET_DIMENSION);
            tag.remove(TARGET_POS);
            tag.remove(ORBIT_SYSTEM);
            tag.remove(ORBIT_PLANET);
            tag.remove(SATELLITE_UUID);
            tag.remove(SATELLITE_NAME);
            clearPendingAssignment(tag);
        });
    }

    public static boolean setStationWithConfirmation(ItemStack stack, ResourceKey<Level> dimension,
                                                     BlockPos assembler, String name, Player player) {
        if (!confirmCoordinateAssignment(stack, dimension, assembler, true, player)) return false;
        setStation(stack, dimension, assembler, name);
        return true;
    }

    public static String stationName(ItemStack stack) {
        return readData(stack).stationName();
    }

    /** Returns an independently engraved orbital destination, if present. */
    public static Optional<OrbitTarget> orbitTarget(ItemStack stack) {
        CompoundData data = readData(stack);
        return data.orbitSystem().isBlank() || data.orbitPlanet().isBlank()
                ? Optional.empty()
                : Optional.of(new OrbitTarget(data.orbitSystem(), data.orbitPlanet()));
    }

    /** An orbit engraving supersedes stale station and satellite links. */
    public static void setOrbitTarget(ItemStack stack, String systemName, String planetName) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(ASTEROID);
            tag.remove(PENDING_ASTEROID);
            tag.remove(TARGET_DIMENSION);
            tag.remove(TARGET_POS);
            tag.remove(STATION_DIMENSION);
            tag.remove(STATION_POS);
            tag.remove(STATION_NAME);
            tag.remove(SATELLITE_UUID);
            tag.remove(SATELLITE_NAME);
            clearPendingAssignment(tag);
            tag.putString(ORBIT_SYSTEM, systemName == null ? "" : systemName);
            tag.putString(ORBIT_PLANET, planetName == null ? "" : planetName);
        });
    }

    /** Returns the deployed satellite identity carried by this linker, if any. */
    public static Optional<UUID> satelliteUuid(ItemStack stack) {
        String value = readData(stack).satelliteUuid();
        if (value.isBlank()) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public static String satelliteName(ItemStack stack) {
        return readData(stack).satelliteName();
    }

    /** Stores the UUID of the satellite deployed by this linker's rocket. */
    public static void setSatelliteUuid(ItemStack stack, UUID uuid) {
        setSatelliteConnection(stack, uuid, "");
    }

    /** Stores a satellite UUID together with its current display name. */
    public static void setSatelliteConnection(ItemStack stack, UUID uuid, String name) {
        if (uuid == null) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(ASTEROID);
            tag.remove(PENDING_ASTEROID);
            tag.putString(SATELLITE_UUID, uuid.toString());
            if (name == null || name.isBlank()) {
                tag.remove(SATELLITE_NAME);
            } else {
                tag.putString(SATELLITE_NAME, name.trim());
            }
        });
    }

    public static void setTarget(ItemStack stack, ResourceKey<Level> dimension, BlockPos pos) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(ASTEROID);
            tag.remove(PENDING_ASTEROID);
            tag.putString(TARGET_DIMENSION, dimension.location().toString());
            tag.putLong(TARGET_POS, pos.asLong());
            tag.remove(STATION_DIMENSION);
            tag.remove(STATION_POS);
            tag.remove(STATION_NAME);
            tag.remove(ORBIT_SYSTEM);
            tag.remove(ORBIT_PLANET);
            tag.remove(SATELLITE_UUID);
            tag.remove(SATELLITE_NAME);
            clearPendingAssignment(tag);
        });
    }

    /**
     * Assigns a direct destination using the same two-click safety confirmation
     * as normal linker assignment.  This is used by observatory engraving.
     */
    public static boolean setTargetWithConfirmation(
            ItemStack stack,
            ResourceKey<Level> dimension,
            BlockPos pos,
            Player player
    ) {
        if (!confirmCoordinateAssignment(stack, dimension, pos, false, player)) {
            return false;
        }
        setTarget(stack, dimension, pos);
        return true;
    }

    /**
     * Resolves a station at flight start.  The pad can change after the linker
     * was configured, so its center is calculated from the live station rather
     * than copied into the item when it is linked.
     */
    public static Optional<GlobalPos> resolveTarget(ServerLevel source, ItemStack stack) {
        return Optional.ofNullable(resolveFlightTarget(source, stack).position());
    }

    /** Only a linker without a destination may have neither a position nor a failure. */
    public record FlightTarget(GlobalPos position, String failureKey) { }

    public static FlightTarget resolveFlightTarget(ServerLevel source, ItemStack stack) {
        Optional<GlobalPos> station = station(stack);
        if (station.isEmpty()) {
            var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (tag.contains(STATION_DIMENSION) || tag.contains(STATION_POS)) {
                return new FlightTarget(null, "message.orionstech.rocket.invalid_destination");
            }
            var direct = target(stack).orElse(null);
            if (direct == null && (tag.contains(TARGET_DIMENSION) || tag.contains(TARGET_POS))) {
                return new FlightTarget(null, "message.orionstech.rocket.invalid_destination");
            }
            if (direct != null && OrbitDimensions.isOrbit(direct.dimension())) {
                var level = OrbitDimensions.ensure(source.getServer(), direct.dimension());
                if (level == null || !OrbitalStations.validPlatform(level, direct.pos())) {
                    return new FlightTarget(null, "message.orionstech.orbit.missing");
                }
            }
            return new FlightTarget(direct, null);
        }
        GlobalPos stationPos = station.get();
        ServerLevel stationLevel = source.getServer().getLevel(stationPos.dimension());
        if (stationLevel == null && OrbitDimensions.isOrbit(stationPos.dimension())) {
            stationLevel = OrbitDimensions.ensure(source.getServer(), stationPos.dimension());
        }
        if (stationLevel == null) {
            // A station in another planet dimension may not currently have a
            // loaded level.  Use the same route bootstrap as guided travel so
            // resolving the station does not depend on a prior visit.
            stationLevel = PlanetaryTravelRoute.resolve(
                    source.getServer(), source.dimension(), stationPos.dimension())
                    .map(route -> route.ensureDestinationLevel(source.getServer()))
                    .orElse(null);
        }
        if (stationLevel == null) return new FlightTarget(null, "message.orionstech.rocket.no_route");
        var result = RocketStructure.findStationPad(stationLevel, stationPos.pos());
        if (result.pad() == null) {
            return new FlightTarget(null, switch (result.status()) {
                case NO_STATION -> "message.orionstech.rocket.station_missing";
                case UNLOADED -> "message.orionstech.rocket.station_unavailable";
                default -> "message.orionstech.rocket.invalid_pad";
            });
        }
        return new FlightTarget(GlobalPos.of(stationPos.dimension(), result.pad().center()), null);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        if (!context.getLevel().isClientSide) {
            BlockPos target = context.getClickedPos();

            // An assembler is the control block for a launch-pad station. Store a
            // station reference, so the pad center is resolved live at flight time
            // instead of copying the assembler or pad coordinate into the linker.
            if (context.getLevel().getBlockState(target).is(NFContent.ROCKET_ASSEMBLER.get())) {
                RocketStructure.PadResult padResult = RocketStructure.findPad(
                        context.getLevel(), target, false);
                if (padResult.pad() == null) {
                    player.displayClientMessage(Component.translatable(
                            "message.spaced_core.rocket_linker.no_pad"), true);
                    return InteractionResult.FAIL;
                }
                if (!(context.getLevel().getBlockEntity(target) instanceof RocketFacilityBlockEntity facility)) {
                    player.displayClientMessage(Component.translatable(
                            "message.spaced_core.rocket_linker.no_station"), true);
                    return InteractionResult.FAIL;
                }
                if (context.getLevel() instanceof ServerLevel level && OrbitDimensions.isOrbit(level.dimension())
                        && OrbitalStations.occupied(level, padResult.pad().center())) {
                    player.displayClientMessage(Component.translatable("message.orionstech.orbit.occupied"), true);
                    return InteractionResult.FAIL;
                }
                String stationName = facility.stationName();
                if (!setStationWithConfirmation(stack, context.getLevel().dimension(), target, stationName, player)) {
                    return InteractionResult.sidedSuccess(false);
                }
                Component displayName = stationName.isBlank()
                        ? Component.translatable("tooltip.spaced_core.rocket_linker.unnamed_station")
                        : Component.literal(stationName);
                player.displayClientMessage(Component.translatable(
                        "message.spaced_core.rocket_linker.station_set",
                        displayName,
                        context.getLevel().dimension().location().toString(),
                        padResult.pad().center().getX(),
                        padResult.pad().center().getY(),
                        padResult.pad().center().getZ()
                ), true);
                return InteractionResult.sidedSuccess(false);
            }
            if (context.getLevel() instanceof ServerLevel level && OrbitDimensions.isOrbit(level.dimension())) {
                if (!OrbitalStations.validPlatform(level, target)) {
                    player.displayClientMessage(Component.translatable("message.orionstech.orbit.missing"), true);
                    return InteractionResult.FAIL;
                }
                if (OrbitalStations.occupied(level, target)) {
                    player.displayClientMessage(Component.translatable("message.orionstech.orbit.occupied"), true);
                    return InteractionResult.FAIL;
                }
            }
            if (!confirmCoordinateAssignment(
                    stack, context.getLevel().dimension(), target, false, player)) {
                return InteractionResult.sidedSuccess(false);
            }
            setTarget(stack, context.getLevel().dimension(), target);
            player.displayClientMessage(Component.translatable(
                    "message.spaced_core.rocket_linker.target_set",
                    context.getLevel().dimension().location().toString(),
                    target.getX(),
                    target.getY(),
                    target.getZ()
            ), true);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        Optional<GlobalPos> station = station(stack);
        Optional<GlobalPos> target = target(stack);
        var asteroid = asteroid(stack);
        if (asteroid.isPresent()) {
            tooltip.add(Component.translatable("tooltip.orionstech.asteroid", asteroid.get().toString()
                    .substring(0, 8).toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.AQUA));
        } else if (station.isPresent()) {
            String name = stationName(stack);
            Component displayName = name.isBlank()
                    ? Component.translatable("tooltip.spaced_core.rocket_linker.unnamed_station")
                    : Component.literal(name);
            tooltip.add(Component.translatable(
                    "tooltip.spaced_core.rocket_linker.station",
                    displayName,
                    station.get().dimension().location().toString()
            ).withStyle(ChatFormatting.AQUA));
        } else if (target.isPresent()) {
            GlobalPos position = target.get();
            tooltip.add(Component.translatable(
                    "tooltip.spaced_core.rocket_linker.target",
                    position.dimension().location().toString(),
                    position.pos().getX(),
                    position.pos().getY(),
                    position.pos().getZ()
            ).withStyle(ChatFormatting.AQUA));
        } else if (satelliteUuid(stack).isPresent()) {
            String name = satelliteName(stack);
            MutableComponent satelliteTooltip = name.isBlank()
                    ? Component.translatable("tooltip.spaced_core.rocket_linker.satellite_connected")
                    : Component.translatable("tooltip.spaced_core.rocket_linker.satellite_name", name);
            tooltip.add(satelliteTooltip.withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.add(Component.translatable("tooltip.spaced_core.rocket_linker.unset")
                    .withStyle(ChatFormatting.GRAY));
        }
        orbitTarget(stack).ifPresent(orbit -> tooltip.add(Component.translatable(
                "tooltip.spaced_core.rocket_linker.orbit",
                orbit.systemName(), orbit.planetName()
        ).withStyle(ChatFormatting.LIGHT_PURPLE)));
        tooltip.add(Component.translatable("tooltip.spaced_core.rocket_linker.use")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static CompoundData readData(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return new CompoundData(
                tag.getString(STATION_DIMENSION),
                tag.getLong(STATION_POS),
                tag.contains(STATION_POS),
                tag.getString(STATION_NAME),
                tag.getString(TARGET_DIMENSION),
                tag.getLong(TARGET_POS),
                tag.contains(TARGET_POS),
                tag.getString(ORBIT_SYSTEM),
                tag.getString(ORBIT_PLANET),
                tag.getString(SATELLITE_UUID),
                tag.getString(SATELLITE_NAME),
                tag.getString(PENDING_DIMENSION),
                tag.getLong(PENDING_POS),
                tag.contains(PENDING_POS),
                tag.getBoolean(PENDING_STATION)
        );
    }

    /** Requires a second click on the exact same coordinate before old satellite/orbit data is cleared. */
    private static boolean confirmCoordinateAssignment(
            ItemStack stack,
            ResourceKey<Level> dimension,
            BlockPos pos,
            boolean station,
            Player player
    ) {
        if (!hasSatelliteOrOrbitData(stack)) return true;
        CompoundData data = readData(stack);
        boolean confirmed = data.pendingPositionSet()
                && data.pendingStation() == station
                && data.pendingDimension().equals(dimension.location().toString())
                && data.pendingPosition() == pos.asLong();
        if (confirmed) return true;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove(PENDING_ASTEROID);
            tag.putString(PENDING_DIMENSION, dimension.location().toString());
            tag.putLong(PENDING_POS, pos.asLong());
            tag.putBoolean(PENDING_STATION, station);
        });
        player.displayClientMessage(Component.translatable(
                "message.spaced_core.rocket_linker.assignment_confirm"
        ), true);
        return false;
    }

    private static boolean hasSatelliteOrOrbitData(ItemStack stack) {
        return satelliteUuid(stack).isPresent() || orbitTarget(stack).isPresent() || asteroid(stack).isPresent();
    }

    private static void clearPendingAssignment(CompoundTag tag) {
        tag.remove(PENDING_ASTEROID);
        tag.remove(PENDING_DIMENSION);
        tag.remove(PENDING_POS);
        tag.remove(PENDING_STATION);
    }

    private record CompoundData(
            String stationDimension,
            long stationPosition,
            boolean hasStationPosition,
            String stationName,
            String dimension,
            long position,
            boolean hasPosition,
            String orbitSystem,
            String orbitPlanet,
            String satelliteUuid,
            String satelliteName,
            String pendingDimension,
            long pendingPosition,
            boolean pendingPositionSet,
            boolean pendingStation
    ) {
    }

    public record OrbitTarget(String systemName, String planetName) {
    }
}
