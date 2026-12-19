package dev.oriontech.neoforge.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** 전압 등급이 붙은 아이템 이름에 사용할 표시색. 외부 툴팁 모드도 표준 Component 색으로 읽을 수 있다. */
public final class TierItemNameColors {
    private TierItemNameColors() {}

    public static Integer color(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (id == null || !"orionstech".equals(id.getNamespace())) return null;
        String path = id.getPath();

        if (path.startsWith("lv_")) return 0xAAAAAA;
        if (path.startsWith("mv_")) return 0x55FFFF;
        if (path.startsWith("hv_")) return 0xFFAA00;
        if (path.startsWith("ev_")) return 0xAA00AA;
        if (path.startsWith("iv_")) return 0x5555FF;
        if (path.startsWith("luv_")) return 0xFF55FF;

        // 회로 등록 ID는 기존 저장 데이터 호환성 때문에 전압 접두사 대신 세대 이름을 쓴다.
        return switch (path) {
            case "advanced1" -> 0xAAAAAA; // LV
            case "advanced2", "nano1" -> 0x55FFFF; // MV
            case "advanced3", "nano2", "pico1" -> 0xFFAA00; // HV
            case "advanced4", "nano3", "pico2" -> 0xAA00AA; // EV
            case "nano4", "pico3" -> 0x5555FF; // IV
            case "pico4" -> 0xFF55FF; // LuV
            default -> null;
        };
    }
}
