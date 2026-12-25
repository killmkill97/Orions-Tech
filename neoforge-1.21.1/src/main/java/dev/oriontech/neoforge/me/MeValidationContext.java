package dev.oriontech.neoforge.me;

import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.neoforge.distillation.TowerRuntime;
import dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Check role eligibility without binding a device to a candidate structure. */
public record MeValidationContext(BlockPos controller, ResourceLocation machine) {
    public boolean countRoles(MeDeviceEntity device, Set<PartRole> allowed, Map<PartRole, Integer> counts) {
        if (!device.isAvailableForMultiblock()) return false;
        var owner = device.controller();
        if (owner != null && !owner.getBlockPos().equals(controller)) return false;
        if (device.kind() != MeHatches.Kind.PATTERN) {
            if (!allowed.contains(device.role())) return false;
            counts.merge(device.role(), 1, Integer::sum);
            return true;
        }
        if (machine.getPath().contains("assembly_line")) return false;
        var roles = EnumSet.noneOf(PartRole.class);
        boolean fixed = machine.equals(TowerRuntime.ID);
        if (!fixed && allowed.contains(PartRole.ITEM_INPUT)) roles.add(PartRole.ITEM_INPUT);
        if (!machine.equals(SteamFurnaceRuntime.MACHINE_ID) && allowed.contains(PartRole.FLUID_INPUT))
            roles.add(PartRole.FLUID_INPUT);
        if (roles.isEmpty()) return false;
        if (!fixed && device.data().absorb) {
            if (allowed.contains(PartRole.ITEM_OUTPUT)) roles.add(PartRole.ITEM_OUTPUT);
            if (allowed.contains(PartRole.FLUID_OUTPUT)) roles.add(PartRole.FLUID_OUTPUT);
        }
        for (var role : roles) counts.merge(role, 1, Integer::sum);
        return true;
    }
}
