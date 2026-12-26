package dev.oriontech.neoforge.registry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.supermartijn642.fusion.api.texture.types.connecting.predicates.ConnectionDirection;
import com.supermartijn642.fusion.api.texture.types.connecting.predicates.ConnectionPredicate;
import com.supermartijn642.fusion.api.texture.types.connecting.predicates.FusionConnectionPredicateRegistry;
import com.supermartijn642.fusion.api.util.Serializer;
import dev.kmutliblock.registry.ApiContent;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.HashSet;
import java.util.Set;

/** Symmetric Fusion connections for casings and casing-camouflaged hatches. */
public final class CasingConnectionPredicate implements ConnectionPredicate {
    private static final CasingConnectionPredicate INSTANCE = new CasingConnectionPredicate();
    private static final Serializer<CasingConnectionPredicate> SERIALIZER = new Serializer<>() {
        @Override
        public CasingConnectionPredicate deserialize(JsonObject json) throws JsonParseException {
            return INSTANCE;
        }

        @Override
        public JsonObject serialize(CasingConnectionPredicate value) {
            return new JsonObject();
        }
    };
    private static volatile Set<Block> CONNECTABLE_BLOCKS = Set.of();
    private static volatile boolean BLOCKS_READY;

    public static void register() {
        FusionConnectionPredicateRegistry.registerConnectionPredicate(
                ResourceLocation.parse("orionstech:casing_and_hatch"), SERIALIZER);
    }

    @Override
    public boolean shouldConnect(Direction face, BlockState self, BlockState adjacent, BlockState stateInFront,
                                 ConnectionDirection connectionDirection) {
        if (self == null || adjacent == null)
            return false;
        Block selfBlock = self.getBlock();
        Block adjacentBlock = adjacent.getBlock();
        if (isTransformerFrame(self) || isTransformerFrame(adjacent))
            return isTransformerFrame(self) && isTransformerFrame(adjacent);
        if (isSubstationFrame(self) || isSubstationFrame(adjacent))
            return isSubstationFrame(self) && isSubstationFrame(adjacent);
        Set<Block> connectable = connectableBlocks();
        return selfBlock == adjacentBlock || (connectable.contains(selfBlock) && connectable.contains(adjacentBlock));
    }

    private static boolean isSubstationFrame(BlockState state) {
        return state.is(dev.oriontech.neoforge.substation.Substation.CASING.get())
                || state.is(dev.oriontech.neoforge.substation.Substation.CONTROLLER.get())
                || state.is(ApiContent.LASER_DISTRIBUTOR.get());
    }

    private static boolean isTransformerFrame(BlockState state) {
        return state.is(dev.oriontech.neoforge.substation.Substation.HIGH_CURRENT_CASING.get())
                || state.is(ModSolidCasings.ELECTROLYTIC_CELL.block().get())
                || state.is(ModLargeElectrolyzer.BLOCK.get())
                || state.is(dev.oriontech.neoforge.substation.Substation.ACTIVE_TRANSFORMER.get());
    }

    @Override
    public Serializer<? extends ConnectionPredicate> getSerializer() {
        return SERIALIZER;
    }

    private static Set<Block> connectableBlocks() {
        if (BLOCKS_READY)
            return CONNECTABLE_BLOCKS;
        synchronized (CasingConnectionPredicate.class) {
            if (BLOCKS_READY)
                return CONNECTABLE_BLOCKS;

            Set<Block> blocks = new HashSet<>();
            boolean ready = true;

            ready &= collect(blocks, ApiContent.ITEM_INPUT_BUSES.values());
            ready &= collect(blocks, ApiContent.SUPER_ITEM_BUSES);
            ready &= collect(blocks, ApiContent.SUPER_FLUID_HATCHES);
            ready &= collect(blocks, ApiContent.ITEM_OUTPUT_BUSES.values());
            ready &= collect(blocks, ApiContent.ALL_ENERGY_INPUT_HATCHES);
            ready &= collect(blocks, ApiContent.ALL_ENERGY_OUTPUT_HATCHES);
            ready &= collect(blocks, ApiContent.FLUID_INPUT_HATCHES.values());
            ready &= collect(blocks, ApiContent.FLUID_OUTPUT_HATCHES.values());
            ready &= add(blocks,dev.oriontech.neoforge.heat.Heat.HATCH);
            ready &= add(blocks,dev.oriontech.neoforge.me.MeHatches.ACTIVE_MODULE);
            for (var port:dev.oriontech.neoforge.pressure.Pressure.PORTS) ready &= add(blocks,port.block());
            ready &= collect(blocks, ApiContent.PARALLEL_HATCHES.values());
            ready &= add(blocks, ModAirCompressor.BLOCK);
            ready &= add(blocks, ModLargeGasTurbine.BLOCK);
            ready &= add(blocks, ModLargeCombustionTurbine.BLOCK);
            ready &= collect(blocks, ModRotors.HOLDERS.values());
            ready &= add(blocks, ModBlocks.REDSTONE_CONTROL_HATCH);
            for (var hatch : ModBronzeHatches.HATCHES) {
                if (hatch.block().isBound()) blocks.add(hatch.block().get()); else ready = false;
            }
            for (var hatch : dev.oriontech.neoforge.me.MeHatches.ENTRIES) {
                if (hatch.block().isBound()) blocks.add(hatch.block().get()); else ready = false;
            }

            ready &= add(blocks, ModBlocks.HEATPROOF_CASING);
            ready &= add(blocks, ModBlocks.TMC_CONTROLLER);
            ready &= add(blocks, ModBlocks.LV_CASING);
            ready &= add(blocks, ModMvMachines.CASING);
            ready &= add(blocks, ModHvMachines.CASING);
            ready &= add(blocks, ModPrecisionLaserEngraver.BLOCK);
            ready &= add(blocks, ModVacuumCooler.BLOCK);
            ready &= add(blocks, ModLargeChemicalReactor.BLOCK);
            ready &= add(blocks, ModMetalForming.BLOCK);
            ready &= add(blocks, ModLaserPrecisionBlocks.PRECISION_LASER_EMITTER);
            ready &= add(blocks, ModLaserPrecisionBlocks.PRECISION_PEDESTAL);
            // Drone and CNC blocks define their own connection groups in the Fusion models.
            for (var casing : ModSolidCasings.COMMON_CASINGS)
                ready &= add(blocks, casing.block());
            for (var casing : ModUpperTiers.CASINGS)
                ready &= add(blocks, casing.block());

            CONNECTABLE_BLOCKS = Set.copyOf(blocks);
            BLOCKS_READY = ready;
            return CONNECTABLE_BLOCKS;
        }
    }

    private static boolean collect(Set<Block> blocks, Iterable<? extends DeferredHolder<Block, ?>> holders) {
        boolean ready = true;
        for (var holder : holders) {
            if (holder.isBound()) blocks.add(holder.get()); else ready = false;
        }
        return ready;
    }

    private static boolean add(Set<Block> blocks, DeferredHolder<Block, ?> holder) {
        if (!holder.isBound())
            return false;
        blocks.add(holder.get());
        return true;
    }
}
