package dev.spacedcore.material;
public enum MaterialForm {
    INGOT("ingot"), DUST("dust"), PLATE("plate"), ROD("rod"), FINE_WIRE("fine_wire"), FOIL("foil"),
    GREEN_BODY("green_body"), RAW_ORE("raw_ore"), CRUSHED_ORE("crushed_ore"), WASHED_ORE("washed_ore"),
    ENRICHED_ORE("enriched_ore"), ULTRA_ENRICHED_ORE("ultra_enriched_ore");
    private final String id;
    MaterialForm(String id) { this.id = id; }
    public String id() { return id; }
    public String translationKey() { return "item.spaced_core.material_form." + id; }
}
