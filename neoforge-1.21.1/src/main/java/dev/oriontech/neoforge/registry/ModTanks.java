package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.tank.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.fluids.FluidUtil;
import java.util.List;

public final class ModTanks {
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents("orionstech");
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<net.neoforged.neoforge.fluids.SimpleFluidContent>> CONTENT = COMPONENTS.registerComponentType(
            "tank_fluid", builder -> builder.persistent(net.neoforged.neoforge.fluids.SimpleFluidContent.CODEC)
                    .networkSynchronized(net.neoforged.neoforge.fluids.SimpleFluidContent.STREAM_CODEC));
    public record Variant(DeferredBlock<FluidTankBlock> block, DeferredItem<Item> item, int capacity) {}
    private static Variant tank(String id, int capacity) {
        var block = ModBlocks.BLOCKS.register(id, () -> new FluidTankBlock(
                BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.GLASS).noOcclusion(), false, capacity));
        DeferredItem<Item> item = ModItems.ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()));
        return new Variant(block, item, capacity);
    }
    private static final Variant STEEL = tank("fluid_tank", FluidTankBlock.STEEL_CAPACITY);
    public static final List<Variant> TANKS = List.of(STEEL,
            tank("aluminum_fluid_tank", 64_000),
            tank("stainless_steel_fluid_tank", 128_000),
            tank("titanium_fluid_tank", 256_000),
            tank("tungsten_steel_fluid_tank", 512_000));
    public static final DeferredBlock<FluidTankBlock> TANK = STEEL.block();
    public static final DeferredBlock<FluidTankBlock> CREATIVE = ModBlocks.BLOCKS.register("creative_fluid_tank", () -> new FluidTankBlock(
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.GLASS).noOcclusion(), true));
    public static final DeferredItem<Item> TANK_ITEM = STEEL.item();
    public static final DeferredItem<Item> CREATIVE_ITEM = ModItems.ITEMS.register("creative_fluid_tank", () -> new BlockItem(CREATIVE.get(), new Item.Properties()));
    public static final List<DeferredItem<Item>> ITEMS = java.util.stream.Stream.concat(
            TANKS.stream().map(Variant::item), java.util.stream.Stream.of(CREATIVE_ITEM)).toList();
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidTankBlockEntity>> TANK_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("fluid_tank", ModTanks::type);
    private static BlockEntityType<FluidTankBlockEntity> type() {
        Block[] blocks = java.util.stream.Stream.concat(TANKS.stream().map(t -> t.block().get()),
                java.util.stream.Stream.of(CREATIVE.get())).toArray(Block[]::new);
        return BlockEntityType.Builder.of((pos, state) -> new FluidTankBlockEntity(TANK_ENTITY.get(), pos, state,
                state.is(CREATIVE.get())), blocks).build(null);
    }
    public static void initialize() {}
    public static void capabilities(RegisterCapabilitiesEvent event) {
        for (var tank : TANKS) {
            event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) ->
                    new net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack(CONTENT, stack, tank.capacity()), tank.item().get());
        }
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TANK_ENTITY.get(), (tank, side) -> tank.handler());
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof FluidTankBlockEntity tank)) return;
        if (!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
            event.setUseBlock(TriState.FALSE);
            if (!event.getLevel().isClientSide && !event.getEntity().isSpectator()
                    && FluidUtil.interactWithFluidHandler(event.getEntity(), event.getHand(), tank.handler())) {
                event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }
        event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
        if (!event.getLevel().isClientSide && event.getEntity() instanceof ServerPlayer player) {
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new FluidTankMenu(id, inventory, event.getPos()),
                    tank.getDisplayName()), buffer -> buffer.writeBlockPos(event.getPos()));
        }
    }
    private ModTanks() {}
}
