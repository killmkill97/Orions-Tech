package dev.spacedcore.space;

import dev.spacedcore.space.PlanetOreVein.Rarity;
import dev.spacedcore.worldgen.OreVeinCatalog;
import dev.spacedcore.worldgen.OreVeinDefinition;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/** Stable, saveable grouped ore distribution for one planet. */
public record PlanetOreProfile(BigInteger totalReserveKilograms, List<PlanetOreVein> veins) {
    public PlanetOreProfile {
        totalReserveKilograms = CelestialMass.sanitize(totalReserveKilograms);
        veins = List.copyOf(veins == null ? List.of() : veins);
    }

    public static PlanetOreProfile generate(long seed, ResourceLocation planetType, BigInteger planetMassKilograms) {
        RandomSource random = RandomSource.create(seed ^ 0x4F52455F5645494EL);
        boolean metallic = planetType != null && planetType.getPath().equals("metallic");
        int count = metallic ? 8 + random.nextInt(5) : 5 + random.nextInt(3);
        List<OreVeinDefinition> available = new ArrayList<>(OreVeinCatalog.definitions());
        List<OreVeinDefinition> selected = new ArrayList<>(count);
        while (selected.size() < count && !available.isEmpty()) {
            int totalWeight = available.stream().mapToInt(definition -> selectionWeight(definition.rarity(), metallic)).sum();
            int roll = random.nextInt(Math.max(1, totalWeight));
            int selectedIndex = 0;
            for (int index = 0; index < available.size(); index++) {
                roll -= selectionWeight(available.get(index).rarity(), metallic);
                if (roll < 0) {
                    selectedIndex = index;
                    break;
                }
            }
            selected.add(available.remove(selectedIndex));
        }

        int[] rawShares = new int[selected.size()];
        int rawTotal = 0;
        for (int index = 0; index < selected.size(); index++) {
            int rarityScale = switch (selected.get(index).rarity()) {
                case COMMON -> 110;
                case UNCOMMON -> 75;
                case RARE -> 42;
                case VERY_RARE -> 18;
            };
            rawShares[index] = rarityScale * (70 + random.nextInt(61));
            rawTotal += rawShares[index];
        }

        // Mineable reserve is a tiny but gameplay-relevant fraction of total planetary mass.
        BigInteger divisor = BigInteger.valueOf(metallic ? 250_000L : 1_000_000L);
        BigInteger totalReserve = CelestialMass.sanitize(planetMassKilograms).divide(divisor);
        List<PlanetOreVein> veins = new ArrayList<>(selected.size());
        int assignedBasisPoints = 0;
        for (int index = 0; index < selected.size(); index++) {
            int basisPoints = index + 1 == selected.size()
                    ? 10_000 - assignedBasisPoints
                    : Math.max(1, rawShares[index] * 10_000 / Math.max(1, rawTotal));
            assignedBasisPoints += basisPoints;
            OreVeinDefinition definition = selected.get(index);
            BigInteger mass = totalReserve.multiply(BigInteger.valueOf(basisPoints)).divide(BigInteger.valueOf(10_000L));
            veins.add(new PlanetOreVein(definition.id(), definition.rarity(), definition.materials(), basisPoints, mass));
        }
        return new PlanetOreProfile(totalReserve, veins);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("TotalReserveKilograms", this.totalReserveKilograms.toString());
        ListTag veinsTag = new ListTag();
        this.veins.stream().map(PlanetOreVein::save).forEach(veinsTag::add);
        tag.put("Veins", veinsTag);
        return tag;
    }

    public Map<String, Integer> placementShares() {
        Map<String, Integer> shares = new LinkedHashMap<>();
        for (PlanetOreVein vein : this.veins) {
            if (vein.shareBasisPoints() > 0) {
                shares.put(vein.id(), vein.shareBasisPoints());
            }
        }
        return Map.copyOf(shares);
    }

    public static PlanetOreProfile load(CompoundTag tag, PlanetOreProfile fallback) {
        if (tag == null || tag.isEmpty()) {
            return fallback;
        }
        List<PlanetOreVein> veins = new ArrayList<>();
        ListTag veinsTag = tag.getList("Veins", Tag.TAG_COMPOUND);
        for (int index = 0; index < veinsTag.size(); index++) {
            veins.add(PlanetOreVein.load(veinsTag.getCompound(index)));
        }
        return veins.isEmpty()
                ? fallback
                : new PlanetOreProfile(
                        CelestialMass.parseKilograms(tag.getString("TotalReserveKilograms")),
                        veins
                );
    }

    private static int selectionWeight(Rarity rarity, boolean metallic) {
        if (metallic) {
            return switch (rarity) {
                case COMMON -> 24;
                case UNCOMMON -> 28;
                case RARE -> 34;
                case VERY_RARE -> 20;
            };
        }
        return switch (rarity) {
            case COMMON -> 60;
            case UNCOMMON -> 28;
            case RARE -> 9;
            case VERY_RARE -> 3;
        };
    }

}
