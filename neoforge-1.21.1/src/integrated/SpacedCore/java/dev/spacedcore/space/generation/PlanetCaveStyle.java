package dev.spacedcore.space.generation;

/**
 * Broad subsurface shapes used by the built-in planet routers.
 *
 * <p>The style is deliberately separate from the immutable planet parameters:
 * the style chooses the cave topology, while {@code caveDensity} controls how
 * strongly that topology appears on an individual planet.</p>
 */
public enum PlanetCaveStyle {
    ROCKY,
    MARS_CHEESE,
    NOODLE,
    LARGE,
    VOLCANIC_CHEESE,
    OCEANIC,
    LAYERED_ICY,
    CRATERED_CHEESE,
    METALLIC,
    TOXIC,
    VOID
}
