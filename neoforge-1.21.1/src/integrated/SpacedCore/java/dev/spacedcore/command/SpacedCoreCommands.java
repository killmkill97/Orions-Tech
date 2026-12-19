package dev.spacedcore.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestions;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.space.ArtificialSatelliteData;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import dev.spacedcore.space.PlanetSnapshot;
import dev.spacedcore.space.SpaceSavedData;
import dev.spacedcore.space.SolarSystemCatalog;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Spaced Core command surface for travel and lightweight space debugging. */
public final class SpacedCoreCommands {
    /** The command surface intentionally exposes only the eight real planets. */
    private static final List<String> DEFAULT_SOLAR_PLANETS = List.of(
            "mercury", "venus", "earth", "mars", "jupiter", "saturn", "uranus", "neptune"
    );

    private SpacedCoreCommands() { }
    public static void register() { NeoForge.EVENT_BUS.addListener(SpacedCoreCommands::onRegister); }
    private static void onRegister(RegisterCommandsEvent event) {
        var root = Commands.literal("orionstech");
        var space = Commands.literal("space");
        space.then(Commands.literal("travel").then(Commands.argument("planet", StringArgumentType.word())
                .suggests((context, builder) -> suggestDefaultSolarPlanets(builder))
                .executes(ctx -> travel((ServerPlayer) ctx.getSource().getEntity(), StringArgumentType.getString(ctx, "planet")))));
        space.then(Commands.literal("moon").executes(ctx -> moon((ServerPlayer) ctx.getSource().getEntity())));
        space.then(Commands.literal("satellite")
                .then(Commands.argument("planet", StringArgumentType.word())
                        .suggests((context, builder) -> suggestDefaultSolarPlanets(builder))
                        .executes(ctx -> satellite(
                                (ServerPlayer) ctx.getSource().getEntity(),
                                StringArgumentType.getString(ctx, "planet")
                        ))));
        root.then(space);
        // Shape is a root command, alongside the space command, not space shape.
        root.then(Commands.literal("shape").executes(ctx -> {
            ctx.getSource().sendSuccess(
                    () -> Component.translatable("commands.spaced_core.shape.info"), false
            );
            return 1;
        }));
        event.getDispatcher().register(root);
    }

    private static CompletableFuture<Suggestions> suggestDefaultSolarPlanets(
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder
    ) {
        return SharedSuggestionProvider.suggest(DEFAULT_SOLAR_PLANETS, builder);
    }

    private static int travel(ServerPlayer player, String name) {
        if (player == null) return 0;
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!(stack.getItem() instanceof RocketLinkerItem)) {
            player.sendSystemMessage(Component.translatable("commands.spaced_core.space.travel.no_linker"));
            return 0;
        }
        RocketLinkerItem.setTarget(stack, DynamicPlanetDimensionManager.solarPlanetDimensionKey(name.toLowerCase(Locale.ROOT)), net.minecraft.core.BlockPos.ZERO);
        player.sendSystemMessage(Component.translatable("commands.spaced_core.space.travel.success", name));
        return 1;
    }

    private static int satellite(ServerPlayer player, String requestedName) {
        if (player == null || !(player.level() instanceof ServerLevel level)) return 0;
        String planetName = requestedName.toLowerCase(Locale.ROOT);
        PlanetSnapshot planet = SolarSystemCatalog.snapshot().planets().stream()
                .filter(candidate -> candidate.name().equals(planetName)
                        && DEFAULT_SOLAR_PLANETS.contains(candidate.name()))
                .findFirst()
                .orElse(null);
        if (planet == null) {
            player.sendSystemMessage(Component.translatable(
                    "commands.spaced_core.space.satellite.unknown_body", "sol", requestedName
            ));
            return 0;
        }
        SpaceSavedData data = SpaceSavedData.get(level);
        ArtificialSatelliteData installed = data.installSatellite(
                "sol", planet.name(), planet.radiusEarths(), planet.massKilograms(), level.getRandom()
        );
        if (installed == null) {
            player.sendSystemMessage(Component.translatable(
                    "commands.spaced_core.space.satellite.limit",
                    SpaceSavedData.MAX_SATELLITES_PER_BODY, "sol", planet.name()
            ));
            return 0;
        }
        player.sendSystemMessage(Component.translatable(
                "commands.spaced_core.space.satellite.placed", "sol", planet.name()
        ));
        return 1;
    }

    private static int moon(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) return 0;
        ServerLevel moon = DynamicPlanetDimensionManager.ensureMoonLevel(level.getServer());
        if (moon == null) {
            player.sendSystemMessage(Component.translatable("commands.spaced_core.space.moon_unavailable"));
            return 0;
        }
        player.teleportTo(moon, 0.5D, 80D, 0.5D, player.getYRot(), player.getXRot());
        player.sendSystemMessage(Component.translatable("commands.spaced_core.space.moon_teleported"));
        return 1;
    }
}
