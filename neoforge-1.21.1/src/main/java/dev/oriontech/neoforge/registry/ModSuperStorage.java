package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.superstorage.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.InteractionResult;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.common.util.TriState;

import java.util.ArrayList;
import java.util.List;

/** LV through IV single-key super tanks and super chests. */
public final class ModSuperStorage {
    public record TankVariant(SuperStorageTier tier, DeferredBlock<SuperTankBlock> block, DeferredItem<BlockItem> item) {}
    public record ChestVariant(SuperStorageTier tier, DeferredBlock<SuperChestBlock> block, DeferredItem<BlockItem> item) {}

    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(OrionTech.MOD_ID);
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<CustomData>> CHEST_CONTENT =
            COMPONENTS.registerComponentType("super_chest_contents", builder -> builder.persistent(CustomData.CODEC)
                    .networkSynchronized(CustomData.STREAM_CODEC));
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Boolean>> TANK_VOID_MODE =
            COMPONENTS.registerComponentType("super_tank_void_mode", builder -> builder.persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL));
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Boolean>> TANK_DISPLAY_BUCKETS =
            COMPONENTS.registerComponentType("super_tank_display_buckets", builder -> builder.persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL));
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Boolean>> CHEST_VOID_MODE =
            COMPONENTS.registerComponentType("super_chest_void_mode", builder -> builder.persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL));
    public static final List<TankVariant> TANKS;
    public static final List<ChestVariant> CHESTS;

    static {
        List<TankVariant> tanks = new ArrayList<>();
        List<ChestVariant> chests = new ArrayList<>();
        for (SuperStorageTier tier : SuperStorageTier.values()) {
            String tankId = tier.id() + "_super_tank";
            var tankBlock = ModBlocks.BLOCKS.register(tankId, () -> new SuperTankBlock(SuperTankBlock.storageProperties(), tier));
            var tankItem = ModItems.ITEMS.register(tankId, () -> new BlockItem(tankBlock.get(), new Item.Properties()));
            tanks.add(new TankVariant(tier, tankBlock, tankItem));

            String chestId = tier.id() + "_super_chest";
            var chestBlock = ModBlocks.BLOCKS.register(chestId, () -> new SuperChestBlock(SuperChestBlock.storageProperties(), tier));
            var chestItem = ModItems.ITEMS.register(chestId, () -> new BlockItem(chestBlock.get(), new Item.Properties()));
            chests.add(new ChestVariant(tier, chestBlock, chestItem));
        }
        TANKS = List.copyOf(tanks);
        CHESTS = List.copyOf(chests);
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SuperTankBlockEntity>> TANK_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("super_tank", ModSuperStorage::createTankEntity);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SuperChestBlockEntity>> CHEST_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("super_chest", ModSuperStorage::createChestEntity);

    private static BlockEntityType<SuperTankBlockEntity> createTankEntity() {
        Block[] blocks = TANKS.stream().map(variant -> (Block)variant.block().get()).toArray(Block[]::new);
        return BlockEntityType.Builder.of((pos, state) -> new SuperTankBlockEntity(TANK_ENTITY.get(), pos, state), blocks).build(null);
    }

    private static BlockEntityType<SuperChestBlockEntity> createChestEntity() {
        Block[] blocks = CHESTS.stream().map(variant -> (Block)variant.block().get()).toArray(Block[]::new);
        return BlockEntityType.Builder.of((pos, state) -> new SuperChestBlockEntity(CHEST_ENTITY.get(), pos, state), blocks).build(null);
    }

    public static void initialize() {}

    public static void capabilities(RegisterCapabilitiesEvent event) {
        for (TankVariant tank : TANKS) {
            event.registerItem(Capabilities.FluidHandler.ITEM,
                    (stack, context) -> new FluidHandlerItemStack(ModTanks.CONTENT, stack, tank.tier().fluidCapacity()),
                    tank.item().get());
        }
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TANK_ENTITY.get(), (tank, side) -> tank.handler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CHEST_ENTITY.get(), (chest, side) -> chest.handler());
        SuperStorageAe2.register(event);
    }

    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var blockEntity = event.getLevel().getBlockEntity(event.getPos());
        if (!(blockEntity instanceof SuperTankBlockEntity) && !(blockEntity instanceof SuperChestBlockEntity)) return;
        if (dev.oriontech.neoforge.me.module.ModuleAttachment.interact(event,blockEntity)) return;
        if (blockEntity instanceof SuperChestBlockEntity chest && SuperChestInteractions.insert(event,chest)) {
            event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);return;
        }
        if (!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
            event.setUseBlock(TriState.FALSE);
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ServerPlayer player)) return;
        boolean fluid = blockEntity instanceof SuperTankBlockEntity;
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> fluid
                        ? new SuperTankMenu(id, inventory, event.getPos())
                        : new SuperChestMenu(id, inventory, event.getPos()),
                ((MenuProvider)blockEntity).getDisplayName()), buffer -> buffer.writeBlockPos(event.getPos()));
    }

    private ModSuperStorage() {}
}
