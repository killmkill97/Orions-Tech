package dev.oriontech.common;

/** 두 플랫폼에서 사용하는 순수 Java 진입점. Minecraft 및 로더 API를 참조하지 않는다. */
public final class OrionTech {
    public static final String MOD_ID = "orionstech";
    public static final String MOD_NAME = "orion's tech";

    private OrionTech() {
    }

    public static String initializationMessage(String platform) {
        return MOD_NAME + " initialized on " + platform + "; common code connected.";
    }
}
