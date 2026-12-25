package dev.spacedcore.space;

import net.minecraft.world.level.Level;

/**
 * Solar geometry in metres. Periods and obliquities follow NASA's Planetary Fact Sheet.
 * Retrograde spin is encoded once, by the axis tilt above 90 degrees.
 */
public enum PlanetModel {
    SUN("sun", 696340, 696340, 609.12, 7.25, 0, 0),
    MERCURY("mercury", 2439.7, 2439.7, 1407.6, 0.034, 0, 0),
    VENUS("venus", 6051.8, 6051.8, 5832.5, 177.4, 0xFFE8B9, 110),
    EARTH("earth", 6371, 6371, 23.9345, 23.44, 0x579FFF, 85),
    MOON("moon", 1737.4, 1737.4, 655.728, 6.7, 0, 0),
    MARS("mars", 3396.2, 3376.2, 24.623, 25.19, 0xF2A47E, 47),
    JUPITER("jupiter", 71492, 66854, 9.925, 3.13, 0xEAC4AA, 330),
    SATURN("saturn", 60268, 54364, 10.7, 26.73, 0xFFDF9F, 430),
    URANUS("uranus", 25559, 24973, 17.24, 97.77, 0x8CE6F2, 270),
    NEPTUNE("neptune", 24764, 24341, 16.11, 28.32, 0x71ACFF, 240),
    OTHER("", 0, 0, 24, 0, 0, 0);

    public final String id;
    public final double radius, periodSeconds;
    public final float polarRatio, tilt, atmosphere;
    public final int haze;

    PlanetModel(String id, double equatorKm, double poleKm, double hours, double tilt, int haze, int heightKm) {
        this.id = id;
        this.radius = equatorKm * 1000.0;
        this.periodSeconds = hours * 3600.0;
        this.polarRatio = equatorKm == 0 ? 1 : (float)(poleKm / equatorKm);
        this.tilt = (float)Math.toRadians(tilt);
        this.haze = haze;
        this.atmosphere = equatorKm == 0 ? 0 : (float)(heightKm / equatorKm);
    }

    private static final PlanetModel[] MODELS = values();

    public static PlanetModel named(String name) {
        for (var model : MODELS) if (model.id.equals(name)) return model;
        return OTHER;
    }

    public static PlanetModel forBody(PlanetaryTravelRoute.Body body) {
        if (body.kind() == PlanetaryTravelRoute.Kind.EARTH || Level.OVERWORLD.equals(body.dimension())) return EARTH;
        if (OrbitDimensions.isOrbit(body.dimension())) {
            var solar = OrbitDimensions.solar(body.dimension());
            return solar == null ? OTHER : named(solar.name());
        }
        if (body.kind() == PlanetaryTravelRoute.Kind.MOON) return MOON;
        String path = body.dimension().location().getPath();
        PlanetModel model = named(path.substring(path.lastIndexOf('/') + 1));
        return model != OTHER && model != SUN && DynamicPlanetDimensionManager.isSolarPlanetDimension(model.id, body.dimension())
                ? model : OTHER;
    }

    public double radiusOr(double radiusEarths) {
        return this == OTHER ? radiusEarths * EARTH.radius : radius;
    }
}
