package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.*;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.multiblock.StructureDefinition;
import dev.kmutliblock.multiblock.VoltageTierRange;
import dev.kmutliblock.voltage.NFVoltageTier;
import dev.oriontech.neoforge.distillation.TowerRuntime;
import dev.oriontech.neoforge.hatch.BronzeHatchRules;
import dev.oriontech.neoforge.laser.LaserPorts;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.me.MeHatches;
import dev.oriontech.neoforge.multiblock.StructureSync.Choices;
import dev.oriontech.neoforge.redstone.ControlHatch;
import dev.oriontech.neoforge.registry.ModS7Entities;
import dev.oriontech.neoforge.substation.Substation;
import dev.oriontech.neoforge.substation.SubstationStructure;
import dev.spacedcore.registry.NFContent;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/** Resolve the server's tags and position-specific part rules once per structure sync. */
final class StructureChoices {
    private record Part(Block block, PartRole role, NFVoltageTier tier, boolean bulk) {}
    private record Group(Class<?> type, PartRole role, boolean bulk) {}
    private final List<Part> parts = new ArrayList<>();
    private final List<Block> controls = new ArrayList<>();

    StructureChoices() {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof ControlHatch) controls.add(block);
            else if (block instanceof ItemBusBlock b) parts.add(new Part(b,b.role(),b.tier(),b.bulkCapacity()>0));
            else if (block instanceof FluidHatchBlock b)
                parts.add(new Part(b,b.role(),b.tier(),b.capacityMb()!=FluidHatchBlock.capacityMb(b.tier())));
            else if (block instanceof EnergyInputHatchBlock b) parts.add(new Part(b,PartRole.ENERGY_INPUT,b.tier(),false));
            else if (block instanceof EnergyOutputHatchBlock b) parts.add(new Part(b,PartRole.ENERGY_OUTPUT,b.tier(),false));
            else if (block instanceof dev.oriontech.neoforge.heat.HeatHatch) parts.add(new Part(block,PartRole.HEAT,NFVoltageTier.EV,false));
            else if (block instanceof dev.oriontech.neoforge.me.ActiveCraftingModule) parts.add(new Part(block,PartRole.ACTIVE_CRAFTING,NFVoltageTier.EV,false));
            else if (block instanceof dev.oriontech.neoforge.databank.DataAccessHatch hatch) parts.add(new Part(block,hatch.role(),NFVoltageTier.EV,false));
            else if (block instanceof dev.oriontech.neoforge.pressure.PressureHatch b) parts.add(new Part(b,b.role,b.tier,false));
            else if (block instanceof ParallelHatchBlock b) parts.add(new Part(b,PartRole.PARALLEL_HATCH,b.tier(),false));
            else if (block instanceof dev.oriontech.neoforge.drone.ConfigurationHatch) parts.add(new Part(block,PartRole.CONFIGURATION,NFVoltageTier.EV,false));
        }
        parts.sort(Comparator.comparing(Part::tier));
    }

    Map<Character, Choices> rules(ResourceLocation machine, StructureDefinition shape, Block casing) {
        Map<Character,Integer> counts = new HashMap<>();
        for (var layer : shape.layers()) for (var row : layer)
            for (int i=0;i<row.length();i++) counts.merge(row.charAt(i),1,Integer::sum);

        // A non-replaceable frame can use the same casing as a replaceable wall.
        var minimum = new HashMap<ResourceLocation,Integer>();
        var casingId = BuiltInRegistries.BLOCK.getKey(casing);
        for (var entry : shape.keys().entrySet()) {
            var key = entry.getKey();
            var rule = entry.getValue();
            if (rule.blocks().size()!=1 || !rule.tags().isEmpty()) continue;
            var id = rule.blocks().iterator().next();
            if (!id.equals(casingId) && !id.getPath().endsWith("_casing")) continue;
            int required = shape.replaceableKeys().contains(key) ? shape.minimumBlocks().getOrDefault(key,0)
                    : counts.getOrDefault(key,0);
            minimum.merge(id,required,Integer::sum);
        }
        Map<Character,Choices> result = new HashMap<>();
        for (var entry : shape.keys().entrySet()) {
            var key = entry.getKey();
            var rule = entry.getValue();
            if (rule.air() || rule.controller()) continue;
            var blocks = new LinkedHashSet<Block>();
            for (var id : rule.blocks()) BuiltInRegistries.BLOCK.getOptional(id).ifPresent(blocks::add);
            for (var tag : rule.tags()) for (var h : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) blocks.add(h.value());
            blocks.removeIf(b -> b.asItem()==Items.AIR || rule.placement(b)==null);
            List<List<Block>> groups = new ArrayList<>();
            for (var block : blocks) groups.add(List.of(block));
            if (shape.replaceableKeys().contains(key)) {
                var allowed = shape.keyAllowedParts().getOrDefault(key,shape.allowedParts());
                addParts(groups,machine,allowed,shape.keyVoltageRanges().get(key),false);
            }
            int min = blocks.size()==1 ? minimum.getOrDefault(BuiltInRegistries.BLOCK.getKey(blocks.getFirst()),-1) : -1;
            if (groups.size()>1 || min>=0) result.put(key,new Choices(min,groups.stream().limit(256).toList()));
        }
        return result;
    }

    private void addParts(List<List<Block>> result, ResourceLocation machine, Set<PartRole> roles,
                          VoltageTierRange range, boolean station) {
        if (roles.isEmpty()) return;
        boolean standardOnly = ModS7Entities.ID.equals(machine);
        boolean turbine = dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID.equals(machine)
                || dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ID.equals(machine);
        boolean drone = dev.oriontech.neoforge.registry.ModDronePort.ID.equals(machine);
        var grouped = new LinkedHashMap<Group,List<Block>>();
        for (var part : parts) {
            var block = part.block;
            if (!roles.contains(part.role) || range!=null && !range.contains(part.tier)) continue;
            if (standardOnly && part.bulk) continue;
            if (drone && part.role == PartRole.ENERGY_INPUT && part.tier.ordinal() < NFVoltageTier.EV.ordinal()) continue;
            if ((drone || turbine) && part.role == PartRole.ENERGY_OUTPUT && block instanceof LaserPorts.Optical) continue;
            if (station && block instanceof LaserPorts.Optical) continue;
            if (BronzeHatchRules.isBronze(block) && !BronzeHatchRules.allowed(machine)) continue;
            grouped.computeIfAbsent(new Group(block.getClass(),part.role,part.bulk),k->new ArrayList<>()).add(block);
        }
        result.addAll(grouped.values());
        if (!standardOnly && !drone) for (var entry : MeHatches.ENTRIES) {
            if (entry.kind()==MeHatches.Kind.PATTERN) {
                if (turbine || machine.getPath().contains("assembly_line")) continue;
                boolean item = roles.contains(PartRole.ITEM_INPUT) && !TowerRuntime.ID.equals(machine);
                boolean fluid = roles.contains(PartRole.FLUID_INPUT) && !SteamFurnaceRuntime.MACHINE_ID.equals(machine);
                if (!item && !fluid) continue;
            } else if (!roles.contains(entry.kind().role)) continue;
            result.add(List.of(entry.block().get()));
        }
        if (!controls.isEmpty() && !(turbine && roles.contains(PartRole.ENERGY_OUTPUT))) result.add(controls);
    }

    List<Choices> station(int size) {
        boolean small = size==3;
        var ports = new ArrayList<List<Block>>();
        addParts(ports,BuiltInRegistries.BLOCK.getKey(small?Substation.ACTIVE_TRANSFORMER.get():Substation.CONTROLLER.get()),
                EnumSet.of(PartRole.ENERGY_INPUT,PartRole.ENERGY_OUTPUT),null,!small);
        if (small) {
            ports.addFirst(List.of(Substation.HIGH_CURRENT_CASING.get()));
            var shell = new Choices(SubstationStructure.MIN_TRANSFORMER_CASINGS,ports);
            return List.of(Choices.FIXED,shell,shell);
        }
        var inside = new ArrayList<List<Block>>();
        for (var tier : PowerTier.values()) inside.add(List.of(Substation.battery(tier)));
        inside.add(List.of(Substation.FUSE.get()));
        var panel = new ArrayList<List<Block>>();
        for (var block : List.of(Substation.GLASS.get(),Substation.COOLING_FAN.get(),
                Substation.FLUID_COOLANT_PORT.get(),Substation.CHEMICAL_COOLANT_PORT.get())) panel.add(List.of(block));
        panel.addAll(ports);
        ports.addFirst(List.of(Substation.CASING.get()));
        return List.of(new Choices(-1,inside),new Choices(-1,panel),new Choices(0,ports));
    }

    static Map<Character,Choices> observatory(dev.spacedcore.multiblock.MachineDefinition shape) {
        var result = new HashMap<Character,Choices>();
        for (var key : shape.replaceableKeys()) {
            var groups = new ArrayList<List<Block>>();
            groups.add(List.of(NFContent.ASTRONOMICAL_CASING.get()));
            var allowed = shape.keyAllowedParts().getOrDefault(key,shape.allowedParts());
            if (allowed.contains(dev.spacedcore.multiblock.PartRole.ENERGY_INPUT)) {
                groups.add(ApiContent.ALL_ENERGY_INPUT_HATCHES.stream().map(b -> (Block) b.get()).toList());
                groups.add(List.of(NFContent.ENERGY_INPUT_HATCH.get()));
            }
            if (allowed.contains(dev.spacedcore.multiblock.PartRole.DATA_INPUT))
                groups.add(List.of(NFContent.DATA_HATCH.get()));
            if (allowed.contains(dev.spacedcore.multiblock.PartRole.SNET))
                groups.add(List.of(NFContent.SNET_HATCH.get()));
            if (allowed.contains(dev.spacedcore.multiblock.PartRole.ITEM_INPUT)) {
                groups.add(ApiContent.ITEM_INPUT_BUSES.values().stream().map(b -> (Block) b.get()).toList());
                groups.add(ApiContent.SUPER_ITEM_BUSES.stream().map(b -> b.get())
                        .filter(bus -> bus.role() == PartRole.ITEM_INPUT).map(bus -> (Block) bus).toList());
            }
            result.put(key,new Choices(0,groups));
        }
        return result;
    }
}
