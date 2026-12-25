package dev.oriontech.neoforge.substation.block.entity;

import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.oriontech.neoforge.substation.Substation;
import dev.oriontech.neoforge.substation.SubstationStructure;
import dev.oriontech.neoforge.validation.SubstationShadow;
import dev.oriontech.neoforge.substation.block.SubstationControllerBlock;
import dev.oriontech.neoforge.substation.block.ActiveTransformerBlock;
import dev.oriontech.neoforge.substation.menu.SubstationMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import static dev.oriontech.neoforge.substation.menu.SubstationMenu.*;

public final class SubstationControllerBlockEntity extends BlockEntity implements MenuProvider {
    private final dev.oriontech.neoforge.redstone.ControlGroup controls=new dev.oriontech.neoforge.redstone.ControlGroup(this);
    private long energy;
    private final EnergyFlowMeter inputFlow = new EnergyFlowMeter();
    private final EnergyFlowMeter outputFlow = new EnergyFlowMeter();
    private boolean enabled = true;
    private SubstationStructure.Result structure = SubstationStructure.Result.INCOMPLETE;
    private final boolean transformer;
    private final SubstationStructure.Cache cache;
    private SubstationShadow.Station shadow;

    @Override public void onLoad() {
        super.onLoad();
        if (!transformer && SubstationShadow.ENABLED) refreshShadow();
    }

    private void refreshShadow() {
        if (shadow != null) shadow.close();
        shadow = null;
        if (level instanceof ServerLevel server && !isRemoved()) {
            try {
                shadow = new SubstationShadow.Station(server, worldPosition, getBlockState().getValue(SubstationControllerBlock.FACING));
                shadow.onDefinitionReload(this::refreshShadow);
            } catch (RuntimeException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("Unable to attach substation shadow at {}", worldPosition, ex);
            }
        }
    }

    @Override public void setBlockState(BlockState next) {
        BlockState previous = getBlockState();
        super.setBlockState(next);
        if (shadow != null && previous.getValue(SubstationControllerBlock.FACING) != next.getValue(SubstationControllerBlock.FACING))
            refreshShadow();
    }

    public SubstationShadow.Outcome shadowOutcome() { return shadow == null ? null : shadow.outcome(); }

    public SubstationControllerBlockEntity(BlockPos pos, BlockState state) {
        super(Substation.CONTROLLER_BLOCK_ENTITY.get(), pos, state);
        transformer = state.is(Substation.ACTIVE_TRANSFORMER.get());
        cache = new SubstationStructure.Cache(transformer);
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new SubstationMenu(id, inventory, this);
    }

    public ContainerData createMenuData() {
        return new ContainerData() {
            public int get(int index) {
                if (index >= DATA_STORED_0 && index <= DATA_STORED_3) return part(energy, index - DATA_STORED_0);
                if (index >= DATA_CAPACITY_0 && index <= DATA_CAPACITY_3) return part(structure.capacity(), index - DATA_CAPACITY_0);
                if (index >= DATA_LEAKAGE_0 && index <= DATA_LEAKAGE_3) return part(leakage(), index - DATA_LEAKAGE_0);
                if (index >= DATA_INPUT_RATE && index < DATA_COUNT && level != null) {
                    boolean input = index < DATA_OUTPUT_RATE;
                    long rate = (input ? inputFlow : outputFlow).read(level.getGameTime());
                    return part(rate, index - (input ? DATA_INPUT_RATE : DATA_OUTPUT_RATE));
                }
                return switch (index) {
                    case DATA_MULTIBLOCK_FORMED -> structure.size() > 0 ? 1 : 0;
                    case DATA_BATTERY_COUNT -> structure.batteries();
                    case DATA_FUSE_COUNT -> structure.fuses();
                    case DATA_INPUTS -> structure.inputs().size();
                    case DATA_OUTPUTS -> structure.outputs().size();
                    case DATA_OVER_CAPACITY -> structure.size() > 0 && energy > structure.capacity() ? 1 : 0;
                    case DATA_ENABLED -> enabled ? 1 : 0;
                    case DATA_TRANSFORMER -> transformer ? 1 : 0;
                    default -> 0;
                };
            }
            public void set(int index, int value) {}
            public int getCount() { return DATA_COUNT; }
        };
    }

    private static int part(long value, int index) { return (int)(value >>> (16 * index)) & 0xffff; }

    public void toggleEnabled() {
        enabled = !enabled;
        setChanged();
    }

    private void refresh(ServerLevel level) {
        var next = cache.get(level, worldPosition, getBlockState().getValue(SubstationControllerBlock.FACING));
        if (transformer && getBlockState().getValue(ActiveTransformerBlock.FORMED) != (next.size() != 0)) {
            level.setBlock(worldPosition, getBlockState().setValue(ActiveTransformerBlock.FORMED, next.size() != 0),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
        if (shadow != null) {
            try { shadow.compare(next); }
            catch (RuntimeException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("Suspending substation shadow comparison at {}", worldPosition, ex);
                shadow.close();
                shadow = null;
            }
        }
        if (structure == next) return;
        updateCasings(level, structure.inputs(), next.inputs());
        updateCasings(level, structure.outputs(), next.outputs());
        updateCasings(level, structure.controls(), next.controls());
        structure = next;
        controls.bind(next.controls());
    }

    private void updateCasings(ServerLevel level, List<BlockPos> previous, List<BlockPos> current) {
        var frame = transformer ? Substation.HIGH_CURRENT_CASING : Substation.CASING;
        ResourceLocation casing = frame.getId();
        for (BlockPos pos : previous) {
            if (!current.contains(pos) && level.hasChunkAt(pos)
                    && level.getBlockEntity(pos) instanceof CasingCamouflagedHatchBlockEntity hatch
                    && hatch.multiblockCasingState() == frame.get().defaultBlockState()) {
                hatch.setMultiblockCasing(null);
            }
        }
        for (BlockPos pos : current) {
            if (level.getBlockEntity(pos) instanceof CasingCamouflagedHatchBlockEntity hatch) {
                hatch.setMultiblockCasing(casing);
            }
        }
    }

    @Override public void onChunkUnloaded() {
        controls.onChunkUnloaded();
        // Camouflage is transient. Do not look up hatches or send block updates while unloading.
        structure = SubstationStructure.Result.INCOMPLETE;
        super.onChunkUnloaded();
    }

    @Override public void setRemoved() {
        controls.clear();
        if (shadow != null) { shadow.close(); shadow = null; }
        if (structure != SubstationStructure.Result.INCOMPLETE && level instanceof ServerLevel server
                && server.getServer().isRunning()) {
            updateCasings(server, structure.inputs(), List.of());
            updateCasings(server, structure.outputs(), List.of());
            updateCasings(server, structure.controls(), List.of());
        }
        structure = SubstationStructure.Result.INCOMPLETE;
        super.setRemoved();
    }

    public boolean isActiveTransformer() { return transformer; }

    public long draw(BlockPos hatch, long requested, boolean simulate) {
        return draw(hatch, requested, simulate, null);
    }

    public long draw(BlockPos hatch, long requested, boolean simulate, java.util.List<BlockEntity> changes) {
        if (!enabled || isRemoved() || requested <= 0 || (!transformer && energy == 0) || !(level instanceof ServerLevel server)) return 0;
        refresh(server);
        if (controls.blocked() || !structure.outputs().contains(hatch)) return 0;
        if (transformer) {
            long remaining = requested;
            for (BlockPos pos : structure.inputs()) {
                if (server.getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity input)
                    remaining -= input.drawForTransformer(remaining, simulate, changes);
                if (remaining == 0) break;
            }
            long drawn = requested - remaining;
            if (!simulate) outputFlow.record(server.getGameTime(), drawn);
            return drawn;
        }
        if (energy > structure.capacity()) return 0;
        long amount = Math.min(energy, requested);
        if (!simulate) {
            energy -= amount;
            outputFlow.record(server.getGameTime(), amount);
            setChanged();
        }
        return amount;
    }

    public static void serverTick(ServerLevel level, BlockPos pos, BlockState state, SubstationControllerBlockEntity station) {
        station.tick(level);
    }

    private void tick(ServerLevel level) {
        refresh(level);
        if (structure.size() == 0) return;
        boolean blocked=controls.blocked();
        if(controls.present()){
            long now=level.getGameTime();
            long output=outputFlow.previous(now);
            long input=transformer?output:inputFlow.previous(now);
            var reason=!enabled?dev.oriontech.neoforge.redstone.Control.Reason.MANUAL
                    :blocked?dev.oriontech.neoforge.redstone.Control.Reason.REDSTONE
                    :energy>structure.capacity()?dev.oriontech.neoforge.redstone.Control.Reason.OVER_CAPACITY:null;
            controls.publish(new dev.oriontech.neoforge.redstone.Control.Sample(reason==null && (output>0 || input>0),
                    reason,0,0,input,output,energy));
        }
        for (BlockPos pos : structure.outputs()) {
            if (level.getBlockEntity(pos) instanceof EnergyOutputHatchBlockEntity hatch) {
                if (transformer && hatch.isLaserOutput()) dev.oriontech.neoforge.laser.LaserNetwork.transmit(level, this, hatch);
                else hatch.linkSubstation(this);
            }
        }
        if (transformer) return;
        long before = energy;
        energy -= leakage();
        if (enabled && !blocked) {
            for (BlockPos pos : structure.inputs()) {
                long room = structure.capacity() - energy;
                if (room <= 0) break;
                if (level.getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity hatch) {
                    long amount = Math.min(room, Math.min(hatch.storedEnergy(), hatch.maximumInputPower()));
                    if (amount > 0 && hatch.consumeEnergy(amount, false)) {
                        energy += amount;
                        inputFlow.record(level.getGameTime(), amount);
                    }
                }
            }
        }
        if (before != energy) setChanged();
    }

    public boolean leakEnergy() {
        if (energy <= 0) return false;
        energy -= dev.oriontech.neoforge.machine.MachineLeakage.loss(energy);
        return true;
    }

    private long leakage() {
        long capacity = structure.capacity();
        if (energy == 0 || capacity == 0) return 0;
        // Compare against exact tenths without multiplying a potentially full long buffer.
        int tenths = 1;
        while (tenths < 10 && energy >= (capacity / 10) * (tenths + 1)
                + ((capacity % 10) * (tenths + 1) + 9) / 10) tenths++;
        int units = (structure.batteries() * tenths + 9) / 10;
        int groups = units / 10;
        long coefficient = units + 5L * groups * (groups - 1) + (long)groups * (units % 10);
        long divisor = 1_000_000_000L;
        return Math.max(1, (energy / divisor) * coefficient + (energy % divisor) * coefficient / divisor);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = transformer ? 0 : Math.max(0, tag.getLong("Energy"));
        enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!transformer) tag.putLong("Energy", energy);
        tag.putBoolean("Enabled", enabled);
    }
}
