package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.battery.EnergyBatteryItem;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = OrionTech.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BatteryRendering {
    private BatteryRendering() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var stage = ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "battery_stage");
            ItemPropertyFunction property = (stack, level, entity, seed) ->
                    ((EnergyBatteryItem) stack.getItem()).textureStage(stack) / 4F;
            ItemProperties.register(ModItems.ENERGY_BATTERY.get(), stage, property);
            ItemProperties.register(ModItems.LARGE_ENERGY_BATTERY.get(), stage, property);
        });
    }

    @SubscribeEvent
    public static void extensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private OrbRenderer renderer;

            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new OrbRenderer(Minecraft.getInstance());
                return renderer;
            }
        }, ModItems.ENERGY_ORB.get());
    }

    // Sample the original strip per stack. An atlas animation would give every orb the same speed.
    private static final class OrbRenderer extends BlockEntityWithoutLevelRenderer {
        private static final int FRAMES = 8;
        private static final RenderType BASE = RenderType.entityCutout(
                ResourceLocation.parse("orionstech:textures/item/battery/energy_orb.png"));
        private static final RenderType MASK = RenderType.entityTranslucentCull(
                ResourceLocation.parse("orionstech:textures/item/battery/energy_orb_overay.png"));

        OrbRenderer(Minecraft client) {
            super(client.getBlockEntityRenderDispatcher(), client.getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
            double charge = ModItems.ENERGY_ORB.get().charge(stack);
            int frameTicks = 100 - (int) Math.round(98 * charge);
            var level = Minecraft.getInstance().level;
            int frame = level == null ? 0 : (int) (level.getGameTime() / frameTicks % FRAMES);
            layer(buffers.getBuffer(BASE), pose.last(), frame / (float) FRAMES, (frame + 1F) / FRAMES,
                    0.03125F, 255, light, overlay);
            int alpha = (int) Math.round(255 * charge);
            if (alpha > 0) layer(buffers.getBuffer(MASK), pose.last(), 0, 1, 0.032F, alpha, light, overlay);
        }

        private static void layer(VertexConsumer out, PoseStack.Pose pose, float top, float bottom,
                                  float offset, int alpha, int light, int overlay) {
            for (int side = -1; side <= 1; side += 2) {
                float z = 0.5F + side * offset;
                int left = side == 1 ? 0 : 1;
                vertex(out, pose, left, 0, z, 0, bottom, side, alpha, light, overlay);
                vertex(out, pose, 1 - left, 0, z, 1, bottom, side, alpha, light, overlay);
                vertex(out, pose, 1 - left, 1, z, 1, top, side, alpha, light, overlay);
                vertex(out, pose, left, 1, z, 0, top, side, alpha, light, overlay);
            }
        }

        private static void vertex(VertexConsumer out, PoseStack.Pose pose, int x, int y, float z,
                                   int u, float v, int side, int alpha, int light, int overlay) {
            out.addVertex(pose.pose(), x, y, z).setColor(255, 255, 255, alpha)
                    .setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, side);
        }
    }
}
