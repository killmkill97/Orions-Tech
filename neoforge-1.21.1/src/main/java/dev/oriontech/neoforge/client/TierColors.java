package dev.oriontech.neoforge.client;

/** GUI와 레시피 뷰어가 공유하는 불투명 전압 글자색. */
public final class TierColors {
    public static int color(String tier) {
        return switch(tier) {
            case "ST" -> 0xFF555555;
            case "LV" -> 0xFFAAAAAA;
            case "MV" -> 0xFF55FFFF;
            case "HV" -> 0xFFFFAA00;
            case "EV" -> 0xFFAA00AA;
            case "IV" -> 0xFF5555FF;
            case "LuV" -> 0xFFFF55FF;
            default -> 0xFF404040;
        };
    }
    private TierColors() {}
}
