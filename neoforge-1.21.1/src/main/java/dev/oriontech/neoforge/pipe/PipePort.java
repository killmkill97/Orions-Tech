package dev.oriontech.neoforge.pipe;

import net.minecraft.util.StringRepresentable;

/** 직렬화 이름은 기존 월드 호환용이다. 사용자 용어는 탱크 기준으로 표시한다. */
public enum PipePort implements StringRepresentable {
    NONE("none"), AUTO("auto"), INPUT("input"), OUTPUT("output");
    private static final PipePort[] VALUES = values();
    public static PipePort decode(int modes, net.minecraft.core.Direction face) {
        return VALUES[(modes >> (2 * face.ordinal())) & 3];
    }
    public static boolean marked(int modes) { return (modes & 0xaaa) != 0; }
    private final String id;
    PipePort(String id) { this.id = id; }
    @Override public String getSerializedName() { return id; }
    public String translationKey() {
        return "mode.orionstech.pipe." + switch (this) {
            case INPUT -> "output"; // 기존 INPUT 저장값 = 탱크에서 추출
            case OUTPUT -> "input";
            default -> "auto";
        };
    }
    public PipePort next() {
        return switch (this) { case NONE, AUTO -> OUTPUT; case OUTPUT -> INPUT; case INPUT -> AUTO; };
    }
}
