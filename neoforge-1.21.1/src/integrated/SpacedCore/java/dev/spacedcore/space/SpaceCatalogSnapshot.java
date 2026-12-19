package dev.spacedcore.space;

import java.util.ArrayList;
import java.util.List;

/** Complete catalog shown by the observatory, including Sol at index zero. */
public record SpaceCatalogSnapshot(
        List<StarSystemSnapshot> systems,
        SpaceIndustrySnapshot industry,
        int solarPlanetRevealMask,
        List<ArtificialSatelliteData> satellites
) {
    public SpaceCatalogSnapshot(List<StarSystemSnapshot> systems) {
        this(systems, SpaceIndustrySnapshot.EMPTY, SolarSystemCatalog.DEFAULT_REVEALED_PLANET_MASK, List.of());
    }

    public SpaceCatalogSnapshot(List<StarSystemSnapshot> systems, SpaceIndustrySnapshot industry) {
        this(systems, industry, SolarSystemCatalog.DEFAULT_REVEALED_PLANET_MASK, List.of());
    }

    public SpaceCatalogSnapshot(
            List<StarSystemSnapshot> systems,
            SpaceIndustrySnapshot industry,
            int solarPlanetRevealMask
    ) {
        this(systems, industry, solarPlanetRevealMask, List.of());
    }

    public SpaceCatalogSnapshot {
        systems = List.copyOf(systems);
        industry = industry == null ? SpaceIndustrySnapshot.EMPTY : industry;
        solarPlanetRevealMask = SolarSystemCatalog.sanitizeRevealMask(solarPlanetRevealMask);
        satellites = List.copyOf(satellites == null ? List.of() : satellites);
    }

    public boolean isSolarPlanetRevealed(int planetIndex) {
        return SolarSystemCatalog.isPlanetRevealed(this.solarPlanetRevealMask, planetIndex);
    }

    public static SpaceCatalogSnapshot from(SpaceSavedData data) {
        List<StarSystemSnapshot> result = new ArrayList<>();
        result.add(SolarSystemCatalog.snapshot());
        for (int index = 0; index < data.systems().size(); index++) {
            result.add(StarSystemSnapshot.from(index, data.systems().get(index)));
        }
        return new SpaceCatalogSnapshot(
                result,
                data.industry().snapshot(),
                data.solarPlanetRevealMask(),
                data.satellites()
        );
    }
}
