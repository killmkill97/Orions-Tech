package dev.spacedcore.material;

public enum NFMaterial {
    IRON("iron", "Fe", "Iron", 0xFFD8D8D8, "ingot1"),
    STEEL("steel", "CFe", "Steel", 0xFF8A8A8A, "ingot1"),
    COPPER("copper", "Cu", "Copper", 0xFFE47A3B, "ingot1"),
    TIN("tin", "Sn", "Tin", 0xFFC8CDD4, "ingot1"),
    ALUMINUM("aluminum", "Al", "Aluminum", 0xFFD9E4E8, "ingot3"),
    LEAD("lead", "Pb", "Lead", 0xFF2D2633, "ingot3"),
    URANIUM("uranium", "U", "Uranium", 0xFF62A84A, "ingot2", false),
    REDSTONE("redstone", "Rs", "Redstone", 0xFFD13B2F, "ingot1", false),
    LITHIUM("lithium", "Li", "Lithium", 0xFFDCE8EA, "ingot1", false),
    POSTIUM("postium", "Pos", "Postium", 0xFFC47BE8, "ingot3", false),
    TITANIUM("titanium", "Ti", "Titanium", 0xFF9BAED0, "ingot2"),
    TUNGSTEN("tungsten", "W", "Tungsten", 0xFF6F737A, "ingot2"),
    NICKEL("nickel", "Ni", "Nickel", 0xFFE2D59A, "ingot1"),
    NIOBIUM("niobium", "Nb", "Niobium", 0xFF9FA8B8, "ingot2"),
    BERYLLIUM("beryllium", "Be", "Beryllium", 0xFFC6D8C0, "ingot1"),
    MOLYBDENUM("molybdenum", "Mo", "Molybdenum", 0xFF7E858D, "ingot2"),
    TANTALUM("tantalum", "Ta", "Tantalum", 0xFF6F7185, "ingot2"),
    MANGANESE("manganese", "Mn", "Manganese", 0xFF9A8F91, "ingot1"),
    CHROMIUM("chromium", "Cr", "Chromium", 0xFFD0D6DD, "ingot3"),
    SILVER("silver", "Ag", "Silver", 0xFFE6EDF2, "ingot3"),
    LANTHANUM("lanthanum", "La", "Lanthanum", 0xFFD7DCE8, "ingot3"),
    SAMARIUM("samarium", "Sm", "Samarium", 0xFFC9CEB3, "ingot2"),
    EUROPIUM("europium", "Eu", "Europium", 0xFFFFC285, "ingot1"),
    YTTRIUM("yttrium", "Y", "Yttrium", 0xFFC8E6D4, "ingot3"),
    PROMETHIUM("promethium", "Pm", "Promethium", 0xFFA8D88F, "ingot2"),
        MONAZITE("monazite", "REE-PO4", "Monazite", 0xFFC59A54, "ingot2"),
    NEODYMIUM("neodymium", "Nd", "Neodymium", 0xFFB6A9C9, "ingot2", false),
    MAGMATTER("magmatter", "Mm", "Magmatter", 0xFFB14D78, "ingot3", false),
    MAGNEXIUM("magnexium", "Mgx", "Magnexium", 0xFF75D6C0, "ingot1", false),
    BRASS("brass", "CuZn", "Brass", 0xFFC9A54B, "ingot1"),
    PLATINUM("platinum", "Pt", "Platinum", 0xFFD9E2E8, "ingot2"),
    IRIDIUM("iridium", "Ir", "Iridium", 0xFFBCC4D8, "ingot3"),
    TIMASCUS("timascus", "TiM", "Timascus", 0xFF7E5BC4, "ingot1"),
    OSMIUM("osmium", "Os", "Osmium", 0xFF6D78A5, "ingot2"),
    HASSIUM("hassium", "Hs", "Hassium", 0xFF8A6D9F, "ingot3"),
    OGANESSON("oganesson", "Og", "Oganesson", 0xFFB06B83, "ingot1"),
    TELLURICONIUM("telluriconium", "Tlc", "Telluriconium", 0xFF4F8FA5, "ingot2"),
    CUPRONICKEL("cupronickel", "CuNi", "Cupronickel", 0xFFC89069, "ingot2"),
    ELECTRUM("electrum", "AuAg", "Electrum", 0xFFE4C260, "ingot3"),
    GOLD("gold", "Au", "Gold", 0xFFFFD34D, "ingot1"),
    COAL("coal", "Coal", "Coal", 0xFF2B2B2B, "ingot1"),
    CARBON("carbon", "C", "Carbon", 0xFF1C1C1C, "ingot1"),
    KANTHAL("kanthal", "FeCrAl", "Kanthal", 0xFFA88477, "ingot2"),
    NICHROME("nichrome", "NiCr", "Nichrome", 0xFFB59A9A, "ingot2"),
    DURALUMIN("duralumin", "Al7Cu4Mg4Mn", "Duralumin", 0xFFB8C8D8, "ingot2"),
    STAINLESS_STEEL("stainless_steel", "Fe7NiChMn", "Stainless Steel", 0xFFC8D0CE, "ingot2"),
    TITANIUM_STEEL("titanium_steel", "TiCH", "Titanium Steel", 0xFF96A8C8, "ingot2"),
    HSS_G("hss_g", "HSS-G", "HSS-G", 0xFF7F9385, "ingot2"),
    HSS_S("hss_s", "HSS-S", "HSS-S", 0xFF77899E, "ingot2"),
    HSS_E("hss_e", "HSS-E", "HSS-E", 0xFF987C86, "ingot2"),
    TUNGSTEN_STEEL("tungsten_steel", "WFe", "Tungsten Steel", 0xFF5F6670, "ingot2"),
    THERMIUM("thermium", "Thm", "Thermium", 0xFFF1D6D6, "ingot3"),
    POST_STEEL("post_steel", "/CFe/", "Post Steel", 0xFF9FA1A8, "ingot1"),
    POST_ALUMINUM("post_aluminum", "/Al/", "Post Aluminum", 0xFFE5F0F4, "ingot3"),
    POST_DURALUMIN("post_duralumin", "/Al7Cu4Mg4Mn/", "Post Duralumin", 0xFFC8DAF0, "ingot2"),
    NTT_ALLOY("ntt_alloy", "*NiTiW*", "NTT Alloy", 0xFF8D8B85, "ingot1"),
    NTT_A("ntt_a", "NTT-A", "NTT-A", 0xFFB09070, "ingot2"),
    NTT_C("ntt_c", "NTT-C", "NTT-C", 0xFF6F8F94, "ingot2"),
    NTT_E("ntt_e", "NTT-E", "NTT-E", 0xFFA5779F, "ingot2"),
    NBB_ALLOY("nbb_alloy", "*NbBeBd*", "NBB Alloy", 0xFF587374, "ingot3"),
    NBB_A("nbb_a", "NBB-A", "NBB-A", 0xFF6A8F83, "ingot3"),
    NBB_C("nbb_c", "NBB-C", "NBB-C", 0xFF587374, "ingot3"),
    NBB_E("nbb_e", "NBB-E", "NBB-E", 0xFF6A5B8D, "ingot3"),
    TETRIUM("tetrium", "Tt", "Tetrium", 0xFF78B6B0, "ingot3"),
    ARCHIELECTRUM("archielectrum", "ArcAuAg", "Archielectrum", 0xFFE7B85C, "ingot3"),
    TETRICONIUM("tetriconium", "Ttc", "Tetriconium", 0xFFB277C4, "ingot3"),
    SIX_PHASE_COPPER("six_phase_copper", "6Cu", "Six-Phase Copper", 0xFFE06D36, "ingot3"),
    AREMISIUM("aremisium", "Are", "Aremisium", 0xFF7CA7D8, "ingot3"),
    OHMSTRONIUM("ohmstronium", "Ohm", "Ohmstronium", 0xFFB6E6FF, "ingot3"),
    MEITNERIUM("meitnerium", "Mt", "Meitnerium", 0xFFD27CFF, "ingot3"),
    NEUTRONIUM("neutronium", "Nu", "Neutronium", 0xFFF1F1F1, "ingot1"),
    UNSEPTNILIUM("unseptnilium", "Usn", "Unseptnilium", 0xFFFF8AC8, "ingot1"),
    WORLDIUM("worldium", "Wo", "Worldium", 0xFF62E096, "ingot3"),
    UNIVERSUM("universum", "Un", "Universum", 0xFFFFE36A, "ingot1");

    private final String id;
    private final String symbol;
    private final String displayName;
    private final int color;
    private final String ingotTexture;
    private final boolean extendedForms;

    NFMaterial(String id, String symbol, String displayName, int color, String ingotTexture) {
        this(id, symbol, displayName, color, ingotTexture, true);
    }

    NFMaterial(
            String id,
            String symbol,
            String displayName,
            int color,
            String ingotTexture,
            boolean extendedForms
    ) {
        this.id = id;
        this.symbol = symbol;
        this.displayName = displayName;
        this.color = color;
        this.ingotTexture = ingotTexture;
        this.extendedForms = extendedForms;
    }

    public String id() {
        return this.id;
    }

    public String symbol() {
        return this.symbol;
    }

    public String displayName() {
        return this.displayName;
    }

    public int color() {
        return this.color;
    }

    public String ingotTexture() {
        return this.ingotTexture;
    }

    /**
     * Rare magnetic materials only expose ingot, dust, and rod forms. Core construction materials
     * additionally expose plates and blocks.
     */
    public boolean supportsForm(MaterialForm form) {
        if (this == STEEL || this == TITANIUM || this == BERYLLIUM) {
            return false;
        }
        if (form == MaterialForm.GREEN_BODY) {
            return false;
        }
        if (form == MaterialForm.RAW_ORE
                && (this == TITANIUM || this == BERYLLIUM || this == NIOBIUM)) {
            return true;
        }
        if (this == URANIUM || this == REDSTONE || this == LITHIUM || this == POSTIUM) {
            return false;
        }
        if (this == MONAZITE) {
            return isOreProcessingForm(form);
        }
        if (isRareEarthMetal()) {
            return switch (form) {
                case INGOT, DUST, ROD, FINE_WIRE, FOIL -> true;
                case PLATE, GREEN_BODY, RAW_ORE, CRUSHED_ORE, WASHED_ORE, ENRICHED_ORE,
                        ULTRA_ENRICHED_ORE -> false;
            };
        }
        if (isOreProcessingForm(form)) {
            return supportsOreProcessing() && (form != MaterialForm.RAW_ORE || hasNeoFactoryRawOre());
        }
        if (this == COAL || this == CARBON) {
            return form == MaterialForm.DUST;
        }
        if (this == COPPER) {
            return form == MaterialForm.FINE_WIRE;
        }
        if (this == IRON || this == GOLD) {
            return switch (form) {
                case INGOT, DUST, PLATE, ROD -> true;
                case FINE_WIRE, FOIL, GREEN_BODY, RAW_ORE, CRUSHED_ORE, WASHED_ORE, ENRICHED_ORE,
                        ULTRA_ENRICHED_ORE -> false;
            };
        }
        return switch (form) {
            case PLATE, FINE_WIRE, FOIL -> this.extendedForms;
            default -> true;
        };
    }

    public boolean hasNeoFactoryIngot() {
        return this != IRON
                && this != GOLD
                && this != COPPER
                && this != STEEL
                && this != TITANIUM
                && this != BERYLLIUM
                && this != URANIUM
                && this != REDSTONE
                && this != LITHIUM
                && this != POSTIUM
                && this != MONAZITE
                && this != COAL
                && this != CARBON;
    }

    public boolean hasBlock() {
        return this.extendedForms
                && !isRareEarthMetal()
                && this != IRON
                && this != GOLD
                && this != COPPER
                && this != STEEL
                && this != TITANIUM
                && this != BERYLLIUM
                && this != MONAZITE
                && this != COAL
                && this != CARBON;
    }

    public String translationKey() {
        return "material.spaced_core." + this.id;
    }

    private static boolean isOreProcessingForm(MaterialForm form) {
        return switch (form) {
            case RAW_ORE, CRUSHED_ORE, WASHED_ORE, ENRICHED_ORE, ULTRA_ENRICHED_ORE -> true;
            default -> false;
        };
    }

    private boolean hasNeoFactoryRawOre() {
        return this != IRON && this != GOLD && this != COPPER;
    }

    private boolean supportsOreProcessing() {
        return switch (this) {
            case IRON, GOLD, COPPER, TIN, ALUMINUM, TITANIUM, TUNGSTEN, NICKEL, MANGANESE, CHROMIUM, SILVER,
                    NEODYMIUM, PLATINUM, OHMSTRONIUM, MONAZITE,LEAD -> true;
            default -> false;
        };
    }

    private boolean isRareEarthMetal() {
        return switch (this) {
            case LANTHANUM, SAMARIUM, EUROPIUM, YTTRIUM, PROMETHIUM -> true;
            default -> false;
        };
    }

    public static NFMaterial byId(String id) {
        for (NFMaterial material : values()) {
            if (material.id.equals(id)) {
                return material;
            }
        }
        throw new IllegalArgumentException("Unknown SpacedCore material: " + id);
    }
}
