package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.boiler.*;
import dev.oriontech.neoforge.menu.MachineInteractionRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.*;

public final class ModBoilers {
    public static final DeferredBlock<BoilerBlock> BOILER = ModBlocks.BLOCKS.register("boiler", () -> new BoilerBlock(
            BlockBehaviour.Properties.of().strength(3.5F).sound(SoundType.METAL).lightLevel(state -> state.getValue(BoilerBlock.LIT) ? 10 : 0)));
    public static final DeferredItem<Item> ITEM = ModItems.ITEMS.register("boiler", () -> new BlockItem(BOILER.get(), new Item.Properties()));
    public static final DeferredBlock<BoilerBlock> STEEL_BOILER = ModBlocks.BLOCKS.register("steel_boiler", () -> new BoilerBlock(
            BlockBehaviour.Properties.of().strength(3.5F).sound(SoundType.METAL).lightLevel(state -> state.getValue(BoilerBlock.LIT) ? 10 : 0),BoilerCycle.RATE*2));
    public static final DeferredItem<Item> STEEL_ITEM = ModItems.ITEMS.register("steel_boiler", () -> new BlockItem(STEEL_BOILER.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BoilerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("boiler", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new BoilerBlockEntity(ModBoilers.ENTITY.get(), pos, state), BOILER.get(),STEEL_BOILER.get()).build(null));
    public static void initialize() {}
    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY.get(), (boiler, side) -> boiler.handler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(),
                (boiler, side) -> new net.neoforged.neoforge.items.wrapper.InvWrapper(boiler));
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof BoilerBlockEntity boiler)) return;
        if (!MachineInteractionRules.canOpenGui(event)) { event.setUseBlock(TriState.FALSE); return; }
        event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
        if (!event.getLevel().isClientSide && event.getEntity() instanceof ServerPlayer player)
            player.openMenu(boiler, buffer -> buffer.writeBlockPos(event.getPos()));
    }
    private ModBoilers() {}
}
