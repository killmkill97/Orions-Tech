package dev.spacedcore.space;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.util.RandomSource;

/** Built-in stellar classifications and their prototype discovery weights. */
public enum StarType {
    MAIN_SEQUENCE("main_sequence", 55, 55.0D, 255.0D, 0.30D, 2.20D,
            0xFFEDB0, 0xFFF8E7, 0xDCEBFF),
    BROWN_DWARF("brown_dwarf", 14, 8.0D, 15.0D, 0.01D, 0.08D,
            0x9A5A3A, 0xB66B45),
    RED_GIANT("red_giant", 9, 500.0D, 2_000.0D, 0.80D, 8.0D,
            0xFF694A, 0xE84A3A),
    BLUE_SUPERGIANT("blue_supergiant", 4, 1_000.0D, 4_000.0D, 10.0D, 50.0D,
            0x83B8FF, 0xB8D8FF),
    WHITE_DWARF("white_dwarf", 2, 0.80D, 2.0D, 0.50D, 1.40D,
            0xF4FAFF, 0xCFE8FF),
    BLACK_DWARF("black_dwarf", 1, 0.80D, 2.0D, 0.50D, 1.40D,
            0x181A20, 0x252936),
    BLACK_HOLE("black_hole", 4, 0.002D, 0.20D, 3.0D, 30.0D,
            0x05060A, 0x10131D),
    NEUTRON_STAR("neutron_star", 3, 0.0015D, 0.0035D, 1.10D, 2.50D,
            0xB8E8FF, 0xE8FAFF),
    MAGNETAR("magnetar", 2, 0.0015D, 0.0035D, 1.20D, 2.60D,
            0x7FFBFF, 0xD1FFFF),
    SUPERNOVA("supernova", 1, 300.0D, 1_500.0D, 2.0D, 30.0D,
            0xFFF7C2, 0xB9E7FF, 0xFFB46A),
    NEBULA("nebula", 5, 3_000.0D, 25_000.0D, 0.10D, 20.0D,
            0x8D6BFF, 0x52C7D9, 0xD86BCC, 0x5A78C9),
    /** Fixed real-catalog entry. It is not selected by procedural discovery. */
    STAR_CLUSTER("star_cluster", 0, 2_000.0D, 18_000.0D, 100.0D, 4_000_000.0D,
            0xDDEBFF, 0xFFF0C9, 0xB8D8FF);

    private final String id;
    private final int weight;
    private final double minimumRadiusEarths;
    private final double maximumRadiusEarths;
    private final double minimumMassSolar;
    private final double maximumMassSolar;
    private final int[] colors;

    StarType(
            String id,
            int weight,
            double minimumRadiusEarths,
            double maximumRadiusEarths,
            double minimumMassSolar,
            double maximumMassSolar,
            int... colors
    ) {
        this.id = id;
        this.weight = weight;
        this.minimumRadiusEarths = minimumRadiusEarths;
        this.maximumRadiusEarths = maximumRadiusEarths;
        this.minimumMassSolar = minimumMassSolar;
        this.maximumMassSolar = maximumMassSolar;
        this.colors = colors.clone();
    }

    public String id() {
        return this.id;
    }

    /** Compact stellar remnants and diffuse/singular objects do not receive orbiting planets. */
    public boolean supportsPlanets() {
        return switch (this) {
            case BLACK_HOLE, NEUTRON_STAR, MAGNETAR, SUPERNOVA, NEBULA, STAR_CLUSTER -> false;
            default -> true;
        };
    }

    public double randomRadiusEarths(RandomSource random) {
        return randomRange(random, this.minimumRadiusEarths, this.maximumRadiusEarths);
    }

    public double randomMassSolar(RandomSource random) {
        return randomRange(random, this.minimumMassSolar, this.maximumMassSolar);
    }

    public int randomColor(RandomSource random) {
        return this.colors[random.nextInt(this.colors.length)];
    }

    /** Returns percentages that always total exactly 100. */
    public Map<String, Integer> randomComposition(RandomSource random) {
        Map<String, Integer> composition = new LinkedHashMap<>();
        switch (this) {
            case MAIN_SEQUENCE -> hydrogenHelium(composition, random, 70, 82, 2);
            case BROWN_DWARF -> hydrogenHelium(composition, random, 76, 86, 1);
            case RED_GIANT -> hydrogenHelium(composition, random, 56, 69, 2);
            case BLUE_SUPERGIANT -> hydrogenHelium(composition, random, 66, 76, 3);
            case WHITE_DWARF -> {
                int carbon = 42 + random.nextInt(15);
                composition.put("carbon", carbon);
                composition.put("oxygen", 98 - carbon);
                composition.put("helium", 2);
            }
            case BLACK_DWARF -> {
                int carbon = 38 + random.nextInt(14);
                composition.put("carbon", carbon);
                composition.put("oxygen", 94 - carbon);
                composition.put("iron", 6);
            }
            case BLACK_HOLE -> composition.put("singularity", 100);
            case NEUTRON_STAR -> {
                composition.put("neutron_matter", 96);
                composition.put("protons", 3);
                composition.put("electrons", 1);
            }
            case MAGNETAR -> {
                composition.put("neutron_matter", 97);
                composition.put("protons", 2);
                composition.put("electrons", 1);
            }
            case SUPERNOVA -> {
                composition.put("oxygen", 34);
                composition.put("silicon", 22);
                composition.put("iron", 20);
                composition.put("hydrogen", 14);
                composition.put("heavy_elements", 10);
            }
            case NEBULA -> hydrogenHelium(composition, random, 68, 78, 3);
            case STAR_CLUSTER -> hydrogenHelium(composition, random, 68, 76, 4);
        }
        return Map.copyOf(composition);
    }

    public Map<String, Integer> defaultComposition() {
        return switch (this) {
            case MAIN_SEQUENCE -> Map.of("hydrogen", 74, "helium", 24, "heavy_elements", 2);
            case BROWN_DWARF -> Map.of("hydrogen", 82, "helium", 17, "heavy_elements", 1);
            case RED_GIANT -> Map.of("hydrogen", 62, "helium", 36, "heavy_elements", 2);
            case BLUE_SUPERGIANT -> Map.of("hydrogen", 70, "helium", 27, "heavy_elements", 3);
            case WHITE_DWARF -> Map.of("carbon", 49, "oxygen", 49, "helium", 2);
            case BLACK_DWARF -> Map.of("carbon", 46, "oxygen", 48, "iron", 6);
            case BLACK_HOLE -> Map.of("singularity", 100);
            case NEUTRON_STAR -> Map.of("neutron_matter", 96, "protons", 3, "electrons", 1);
            case MAGNETAR -> Map.of("neutron_matter", 97, "protons", 2, "electrons", 1);
            case SUPERNOVA -> Map.of("oxygen", 34, "silicon", 22, "iron", 20, "hydrogen", 14, "heavy_elements", 10);
            case NEBULA -> Map.of("hydrogen", 72, "helium", 25, "heavy_elements", 3);
            case STAR_CLUSTER -> Map.of("hydrogen", 72, "helium", 24, "heavy_elements", 4);
        };
    }

    public static StarType random(RandomSource random) {
        int totalWeight = 0;
        for (StarType type : values()) {
            totalWeight += type.weight;
        }
        int value = random.nextInt(totalWeight);
        for (StarType type : values()) {
            value -= type.weight;
            if (value < 0) {
                return type;
            }
        }
        return MAIN_SEQUENCE;
    }

    public static StarType byId(String id) {
        if (id != null) {
            for (StarType type : values()) {
                if (type.id.equalsIgnoreCase(id)) {
                    return type;
                }
            }
        }
        return MAIN_SEQUENCE;
    }

    private static void hydrogenHelium(
            Map<String, Integer> composition,
            RandomSource random,
            int minimumHydrogen,
            int maximumHydrogen,
            int heavyElements
    ) {
        int hydrogen = minimumHydrogen + random.nextInt(maximumHydrogen - minimumHydrogen + 1);
        composition.put("hydrogen", hydrogen);
        composition.put("helium", 100 - hydrogen - heavyElements);
        composition.put("heavy_elements", heavyElements);
    }

    private static double randomRange(RandomSource random, double minimum, double maximum) {
        return minimum + random.nextDouble() * (maximum - minimum);
    }
}
