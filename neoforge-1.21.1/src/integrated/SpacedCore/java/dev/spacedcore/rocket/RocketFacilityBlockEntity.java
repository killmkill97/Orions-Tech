package dev.spacedcore.rocket;

import dev.spacedcore.block.RocketLoaderBlock;
import dev.spacedcore.block.FluidSideMode;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.SpaceDisplayName;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class RocketFacilityBlockEntity extends BlockEntity implements MenuProvider {
    public static final int MAX_STATION_NAME_LENGTH = SpaceDisplayName.MAX_LENGTH;
    private RocketStructure.Scan scan;
    private RocketStructure.Status status = RocketStructure.Status.NO_PAD;
    private RocketStructure.Pad loaderPad;
    private RocketEntity target;
    private long lastScan = Long.MIN_VALUE;
    private String stationName = "";
    private int fluidOutputSides;
    private int configuredFluidSides;
    private boolean refreshPipes = true;
    private final FluidTank tank = new FluidTank(RocketFlight.LOADER_CAPACITY,
            stack -> fluidLoader() || (oxidizerLoader()
                    ? stack.is(dev.oriontech.neoforge.registry.ModPetroleum.LIQUID_OXYGEN.fluid().get())
                    : stack.is(NFContent.ROCKET_FUEL.fluid().get()) || stack.is(dev.oriontech.neoforge.registry.ModFluids.XENON.get()))) {
        @Override
        protected void onContentsChanged() { setChanged(); }
    };

    public static RocketFacilityBlockEntity create(BlockPos pos, BlockState state) {
        var facility = (RocketFacilityBlock) state.getBlock();
        return facility.powerTier == null ? new RocketFacilityBlockEntity(pos, state)
                : new RocketEnergyLoader(pos, state, facility.powerTier.voltage(), facility.powerAmps);
    }

    RocketEntity docked() { return hasDockedRocket() ? target : null; }

    public RocketFacilityBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.ROCKET_FACILITY_BLOCK_ENTITY.get(), pos, state);
    }

    public boolean loader() {
        return !getBlockState().is(NFContent.ROCKET_ASSEMBLER.get());
    }
    public boolean oxidizerLoader() {
        return getBlockState().is(NFContent.ROCKET_OXIDIZER_LOADER.get());
    }
    private net.minecraft.world.level.material.Fluid propellant(RocketEntity rocket) {
        return oxidizerLoader() ? dev.oriontech.neoforge.registry.ModPetroleum.LIQUID_OXYGEN.fluid().get()
                : rocket.fuelType();
    }
    public boolean fluidLoader() {
        return getBlockState().is(NFContent.ROCKET_FLUID_LOADER.get());
    }
    public boolean loading() {
        return RocketLoaderBlock.isLoading(getBlockState());
    }
    public IFluidHandler fluidHandler() { return loader() && !(this instanceof RocketEnergyLoader) ? new LoaderTankHandler() : null; }
    public IFluidHandler fluidHandler(@org.jetbrains.annotations.Nullable Direction side) {
        if (!loader() || this instanceof RocketEnergyLoader) return null;
        IFluidHandler handler = new LoaderTankHandler();
        return side == null ? handler : new SidedLoaderTankHandler(side, handler);
    }
    public FluidSideMode toggleFluidOutput(Direction side) {
        int bit = 1 << side.ordinal();
        FluidSideMode next = fluidSideMode(side).toggle();
        if (next == FluidSideMode.OUTPUT) fluidOutputSides |= bit;
        else fluidOutputSides &= ~bit;
        configuredFluidSides |= bit;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        return fluidSideMode(side);
    }
    private FluidSideMode fluidSideMode(Direction side) {
        int bit = 1 << side.ordinal();
        if ((configuredFluidSides & bit) == 0) return loading() ? FluidSideMode.INPUT : FluidSideMode.OUTPUT;
        return (fluidOutputSides & bit) == 0 ? FluidSideMode.INPUT : FluidSideMode.OUTPUT;
    }
    public int storedFuel() { return tank.getFluidAmount(); }
    net.minecraft.world.level.material.Fluid storedFluid() { return tank.getFluid().getFluid(); }
    boolean hasDockedRocket() { return target != null && target.isAlive() && target.dockedAt(loaderPad); }
    public String stationName() { return stationName; }
    public boolean setStationName(String value) {
        String normalized = sanitizeStationName(value);
        if (stationName.equals(normalized)) return false;
        stationName = normalized;
        if (level instanceof ServerLevel server && !loader()) OrbitalStations.registerDock(server, worldPosition, stationName);
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return true;
    }
    public RocketStructure.Scan scan() { return scan; }
    public RocketStructure.Status status() { return status; }

    /** Reuse the menu scan. A data-slot read must not flood-fill the launch pad again. */
    RocketEntity activeFlight() {
        if (scan == null || scan.flightId() == 0 || level == null) return null;
        return level.getEntity(scan.flightId()) instanceof RocketEntity rocket && rocket.returningTo(scan.pad())
                ? rocket : null;
    }

    RocketEntity pausedRocket() {
        if (scan == null || scan.flightId() == 0 || level == null) return null;
        return level.getEntity(scan.flightId()) instanceof RocketEntity rocket && rocket.dispatchPaused()
                && rocket.dockedAt(scan.pad()) ? rocket : null;
    }

    public void refreshScan() {
        if (level instanceof ServerLevel server && !loader()) {
            scan = RocketStructure.scan(server, worldPosition);
            status = scan.status();
            lastScan = level.getGameTime();
        }
    }

    public void refreshMenu() {
        if (level != null && (lastScan == Long.MIN_VALUE || level.getGameTime() - lastScan >= 20)) refreshScan();
    }

    public void assemble() {
        if (!(level instanceof ServerLevel server) || loader()) return;
        refreshScan();
        if (scan.status() != RocketStructure.Status.READY) return;
        status = RocketStructure.assemble(server, scan) == null ? RocketStructure.Status.FAILED : RocketStructure.Status.ASSEMBLED;
        if (status == RocketStructure.Status.ASSEMBLED) {
            NFContent.ROCKET_ASSEMBLER.get().showAssembly(server, worldPosition, getBlockState());
        }
        lastScan = level.getGameTime();
        setChanged();
    }

    public boolean toggleLoadingMode() {
        if (level == null || level.isClientSide || !loader()) return false;
        level.setBlock(worldPosition, RocketLoaderBlock.toggleMode(getBlockState()), Block.UPDATE_ALL);
        setChanged();
        return true;
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server && !loader()) OrbitalStations.registerDock(server, worldPosition, stationName);
        dev.spacedcore.snet.SNet.changed(level, worldPosition);
    }

    @Override public void setRemoved() {
        dev.spacedcore.snet.SNet.changed(level, worldPosition);
        super.setRemoved();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RocketFacilityBlockEntity facility) {
        if (!facility.loader()) return;
        if (facility.refreshPipes && level instanceof ServerLevel server) {
            facility.refreshPipes = false;
            RocketLoaderBlock.refreshPipes(server, pos, false);
        }
        if (level.getGameTime() % 20 == 0) {
            RocketStructure.PadResult result = RocketStructure.findPad(level, pos, true);
            facility.loaderPad = result.pad();
            facility.status = result.status();
            facility.target = null;
            if (facility.loaderPad != null) {
                for (RocketEntity rocket : level.getEntitiesOfClass(RocketEntity.class, facility.loaderPad.bounds(level.getHeight()))) {
                    if (rocket.dockedAt(facility.loaderPad)) { facility.target = rocket; break; }
                }
            }
        }
        RocketEntity rocket = facility.target;
        if (facility instanceof RocketEnergyLoader || !facility.hasDockedRocket()) return;
        if (facility.fluidLoader()) {
            if (facility.loading() && !facility.tank.isEmpty()) {
                net.neoforged.neoforge.fluids.FluidStack supplied = facility.tank.getFluid();
                int filled = rocket.fillFluid(supplied, Math.min(1000, supplied.getAmount()));
                if (filled <= 0 && supplied.is(rocket.fuelType()) && rocket.fluidTankGroupCount() == 0) {
                    filled = rocket.fillFuel(Math.min(1000, supplied.getAmount()));
                }
                if (filled > 0) facility.tank.drain(filled, IFluidHandler.FluidAction.EXECUTE);
            } else if (!facility.loading() && facility.tank.getFluidAmount() < facility.tank.getCapacity()) {
                int space = Math.min(1000, facility.tank.getCapacity() - facility.tank.getFluidAmount());
                net.neoforged.neoforge.fluids.FluidStack request = facility.tank.isEmpty()
                        ? net.neoforged.neoforge.fluids.FluidStack.EMPTY
                        : facility.tank.getFluid().copyWithAmount(space);
                net.neoforged.neoforge.fluids.FluidStack drained = rocket.drainFluid(request, space);
                if (drained.isEmpty() && rocket.fluidTankGroupCount() == 0
                        && (request.isEmpty() || request.is(rocket.fuelType()))) {
                    int fuel = rocket.drainFuel(space);
                    if (fuel > 0) drained = new net.neoforged.neoforge.fluids.FluidStack(rocket.fuelType(), fuel);
                }
                if (!drained.isEmpty()) facility.tank.fill(drained, IFluidHandler.FluidAction.EXECUTE);
            }
            return;
        }
        var propellant = facility.propellant(rocket);
        if (!facility.tank.isEmpty() && !facility.tank.getFluid().is(propellant)) return;
        if (facility.loading() && !facility.tank.isEmpty()) {
            int amount = Math.min(1000, facility.tank.getFluidAmount());
            int filled = facility.oxidizerLoader() ? rocket.fillOxidizer(amount) : rocket.fillFuel(amount);
            facility.tank.drain(filled, IFluidHandler.FluidAction.EXECUTE);
        } else if (!facility.loading() && facility.tank.getFluidAmount() < facility.tank.getCapacity()) {
            int space = facility.tank.getCapacity() - facility.tank.getFluidAmount();
            int amount = Math.min(1000, space);
            int drained = facility.oxidizerLoader() ? rocket.drainOxidizer(amount) : rocket.drainFuel(amount);
            if (drained > 0) facility.tank.fill(
                    new net.neoforged.neoforge.fluids.FluidStack(propellant, drained),
                    IFluidHandler.FluidAction.EXECUTE
            );
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("StationName", stationName);
        tag.put("Fuel", tank.writeToNBT(registries, new CompoundTag()));
        tag.putInt("FluidOutputSides", fluidOutputSides);
        tag.putInt("ConfiguredFluidSides", configuredFluidSides);
    }
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stationName = sanitizeStationName(tag.getString("StationName"));
        fluidOutputSides = tag.getInt("FluidOutputSides") & 0b11_1111;
        // Legacy saves only distinguished explicitly selected outputs from the input default.
        configuredFluidSides = tag.contains("ConfiguredFluidSides")
                ? tag.getInt("ConfiguredFluidSides") & 0b11_1111 : fluidOutputSides;
        tank.readFromNBT(registries, tag.getCompound("Fuel"));
        if (!tank.isEmpty() && !tank.isFluidValid(tank.getFluid())) tank.setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
    }
    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return loader() ? new RocketFluidLoaderMenu(id, inventory, this) : new RocketFacilityMenu(id, inventory, this);
    }

    private static String sanitizeStationName(String value) {
        return SpaceDisplayName.sanitize(value);
    }

    private final class LoaderTankHandler implements IFluidHandler {
        @Override
        public int getTanks() { return 1; }

        @Override
        public net.neoforged.neoforge.fluids.FluidStack getFluidInTank(int tankIndex) {
            return tankIndex == 0 ? tank.getFluid() : net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tankIndex) {
            return tankIndex == 0 ? tank.getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tankIndex, net.neoforged.neoforge.fluids.FluidStack stack) {
            return tankIndex == 0 && loading() && tank.isFluidValid(stack);
        }

        @Override
        public int fill(net.neoforged.neoforge.fluids.FluidStack resource, FluidAction action) {
            return loading() ? tank.fill(resource, action) : 0;
        }

        @Override
        public net.neoforged.neoforge.fluids.FluidStack drain(net.neoforged.neoforge.fluids.FluidStack resource, FluidAction action) {
            return loading() ? net.neoforged.neoforge.fluids.FluidStack.EMPTY : tank.drain(resource, action);
        }

        @Override
        public net.neoforged.neoforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            return loading() ? net.neoforged.neoforge.fluids.FluidStack.EMPTY : tank.drain(maxDrain, action);
        }
    }

    private final class SidedLoaderTankHandler implements IFluidHandler {
        private final Direction side;
        private final IFluidHandler handler;

        private SidedLoaderTankHandler(Direction side, IFluidHandler handler) {
            this.side = side;
            this.handler = handler;
        }

        @Override public int getTanks() { return handler.getTanks(); }
        @Override public net.neoforged.neoforge.fluids.FluidStack getFluidInTank(int tankIndex) { return handler.getFluidInTank(tankIndex); }
        @Override public int getTankCapacity(int tankIndex) { return handler.getTankCapacity(tankIndex); }
        @Override public boolean isFluidValid(int tankIndex, net.neoforged.neoforge.fluids.FluidStack stack) {
            return fluidSideMode(side) == FluidSideMode.INPUT
                    ? handler.isFluidValid(tankIndex, stack) : false;
        }
        @Override public int fill(net.neoforged.neoforge.fluids.FluidStack resource, FluidAction action) {
            return fluidSideMode(side) == FluidSideMode.INPUT ? handler.fill(resource, action) : 0;
        }
        @Override public net.neoforged.neoforge.fluids.FluidStack drain(net.neoforged.neoforge.fluids.FluidStack resource, FluidAction action) {
            return fluidSideMode(side) == FluidSideMode.OUTPUT ? handler.drain(resource, action)
                    : net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        }
        @Override public net.neoforged.neoforge.fluids.FluidStack drain(int maxDrain, FluidAction action) {
            return fluidSideMode(side) == FluidSideMode.OUTPUT ? handler.drain(maxDrain, action)
                    : net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        }
    }
}
