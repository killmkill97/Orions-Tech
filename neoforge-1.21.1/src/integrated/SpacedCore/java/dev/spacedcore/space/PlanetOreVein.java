package dev.spacedcore.space;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** One grouped planetary vein and its share of the mineable reserve. */
public record PlanetOreVein(
        String id,
        Rarity rarity,
        List<String> materials,
        int shareBasisPoints,
        BigInteger massKilograms
) {
    public PlanetOreVein {
        id = id == null || id.isBlank() ? "unknown" : id;
        rarity = rarity == null ? Rarity.COMMON : rarity;
        materials = List.copyOf(materials == null ? List.of() : materials);
        shareBasisPoints = Math.max(0, Math.min(10_000, shareBasisPoints));
        massKilograms = CelestialMass.sanitize(massKilograms);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", this.id);
        tag.putString("Rarity", this.rarity.id());
        tag.putInt("ShareBasisPoints", this.shareBasisPoints);
        tag.putString("MassKilograms", this.massKilograms.toString());
        ListTag materialsTag = new ListTag();
        this.materials.stream().map(StringTag::valueOf).forEach(materialsTag::add);
        tag.put("Materials", materialsTag);
        return tag;
    }

    public static PlanetOreVein load(CompoundTag tag) {
        List<String> materials = new ArrayList<>();
        ListTag materialsTag = tag.getList("Materials", Tag.TAG_STRING);
        for (int index = 0; index < materialsTag.size(); index++) {
            materials.add(materialsTag.getString(index));
        }
        return new PlanetOreVein(
                tag.getString("Id"),
                Rarity.byId(tag.getString("Rarity")),
                materials,
                tag.getInt("ShareBasisPoints"),
                CelestialMass.parseKilograms(tag.getString("MassKilograms"))
        );
    }

    public enum Rarity {
        COMMON("common"),
        UNCOMMON("uncommon"),
        RARE("rare"),
        VERY_RARE("very_rare");

        private final String id;

        Rarity(String id) {
            this.id = id;
        }

        public String id() {
            return this.id;
        }

        public static Rarity byId(String id) {
            for (Rarity value : values()) {
                if (value.id.equals(id)) {
                    return value;
                }
            }
            return COMMON;
        }
    }
}
