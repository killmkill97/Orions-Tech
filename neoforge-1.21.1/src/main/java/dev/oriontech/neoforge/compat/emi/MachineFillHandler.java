package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.oriontech.neoforge.boiler.BoilerMenu;
import dev.oriontech.neoforge.filter.FilterPackets;
import dev.oriontech.neoforge.generator.GeneratorBlock;
import dev.oriontech.neoforge.generator.GeneratorMenu;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.menu.SingleMachineMenu;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** EMI requests a layout. Only the server chooses stacks and changes inventories. */
final class MachineFillHandler<T extends AbstractContainerMenu> implements EmiRecipeHandler<T> {
    static void register(EmiRegistry registry) {
        registry.addRecipeHandler(ModMenus.SINGLE_MACHINE.get(), new MachineFillHandler<>());
        registry.addRecipeHandler(ModMenus.GENERATOR.get(), new MachineFillHandler<>());
        registry.addRecipeHandler(ModMenus.BOILER.get(), new MachineFillHandler<>());
    }

    private static String recipeId(AbstractContainerMenu menu, EmiRecipe recipe) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator()) return null;
        if (menu instanceof SingleMachineMenu m && m.kind() != MachineKind.ROCK_GENERATOR) {
            if (recipe instanceof OrionTechEmiPlugin.ProcessingDisplay d && d.inheritedRecipe() == null
                    && d.kind() == m.kind() && d.recipe().tier().ordinal() <= m.maximumTier())
                return d.recipe().id();
            if (recipe instanceof OrionTechEmiPlugin.PoweredRecipe d && d.machine() == m.kind()
                    && d.recipe().tier().ordinal() <= m.maximumTier())
                return BuiltInRegistries.ITEM.getKey(d.recipe().input()).getPath();
        }
        if (menu instanceof GeneratorMenu m && recipe instanceof GeneratorEmi d) {
            var tank = m.fluidClearTarget(0);
            if (tank != null && tank.owner() instanceof BlockEntity be
                    && be.getBlockState().getBlock() instanceof GeneratorBlock block
                    && block.kind().equals(d.holder().value().generator()) && d.tiers().contains(block.tier()))
                return d.holder().id().toString();
        }
        if (menu instanceof BoilerMenu m && recipe instanceof OrionTechEmiPlugin.BoilingRecipe d) {
            var tank = m.fluidClearTarget(0);
            if (tank != null && tank.owner() instanceof BlockEntity be
                    && BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath().equals(d.id()))
                return d.id();
        }
        return null;
    }

    @Override public EmiPlayerInventory getInventory(AbstractContainerScreen<T> screen) {
        return new EmiPlayerInventory(Minecraft.getInstance().player);
    }

    @Override public boolean alwaysDisplaySupport(EmiRecipe recipe) { return false; }

    @Override public boolean supportsRecipe(EmiRecipe recipe) {
        var player = Minecraft.getInstance().player;
        return player != null && recipeId(player.containerMenu, recipe) != null;
    }

    @Override public boolean canCraft(EmiRecipe recipe, EmiCraftContext<T> context) {
        // The fill button also saves filters when ingredients are missing.
        return context.getType() == EmiCraftContext.Type.FILL_BUTTON && recipeId(context.getScreenHandler(), recipe) != null;
    }

    @Override public boolean craft(EmiRecipe recipe, EmiCraftContext<T> context) {
        var menu = context.getScreenHandler();
        String id = recipeId(menu, recipe);
        if (id == null || id.length() > 512 || context.getType() != EmiCraftContext.Type.FILL_BUTTON) return false;
        PacketDistributor.sendToServer(new FilterPackets.Fill(menu.containerId, id, context.getAmount() > 1));
        return true;
    }

    @Override public List<ClientTooltipComponent> getTooltip(EmiRecipe recipe, EmiCraftContext<T> context) {
        return List.of(ClientTooltipComponent.create(Component.translatable("gui.orionstech.recipe_fill.help").getVisualOrderText()));
    }
}
