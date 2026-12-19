package dev.oriontech.neoforge.deprogrammer;

import dev.oriontech.common.OrionTech;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

/** 디프로그래머 효과를 받지 않는 지성체 유형 목록. */
public final class DeprogrammerTags {
    public static final TagKey<EntityType<?>> SOPHONTS = TagKey.create(
            Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "sophonts"));

    private DeprogrammerTags() {}
}
