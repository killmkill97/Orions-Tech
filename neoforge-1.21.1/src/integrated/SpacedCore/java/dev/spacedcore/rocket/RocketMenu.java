package dev.spacedcore.rocket;

import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.menu.MenuFluidTransfer;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RocketMenu extends AbstractContainerMenu {
    public enum LaunchType { TEST, PLANET, SATELLITE, MINING, ORBIT, DOCK }
    private static final LaunchType[] LAUNCH_TYPES = LaunchType.values();
    public static final int CARGO_COLUMNS = 9, CARGO_START_X = 10, CARGO_START_Y = 44, SLOT_SIZE = 18;
    private static final int LINKER_SLOT_X = 190, LINKER_SLOT_Y = 7;
    public static final int FLUID_START_X = 190, FLUID_ROW_HEIGHT = 22;
    private static final int MAX_CARGO_ROWS = 6, MAX_FLUID_ROWS = 4;
    private static final int BUTTON_AREA = 40;
    private static final int INVENTORY_HEIGHT = 58 + SLOT_SIZE;
    private static final int LAUNCH_TYPE_FIELD = 12;
    private static final int OXIDIZER_FIELD = 14, OXIDIZER_CAPACITY_FIELD = 15;
    private static final int DRIVE = 16, XENON = 17, CELL_FE = 19;
    private static final int GRAVITY = 21, BURN_FRACTION = 22;
    private static final int BASE_DATA_COUNT = (BURN_FRACTION + 1) * 2, FLUID_DATA_COUNT = 4;
    private static final int OXYGEN_SATURATION_FIELD = 8, OXYGEN_MAX_FIELD = 9, OXYGEN_SEALED_FIELD = 10;
    private static final int MAX_FLIGHT_SECONDS_FIELD = 11;
    public static final int BUTTON_FLIGHT = 0, BUTTON_DISASSEMBLE = 1;
    public static final int CLEAR_FILTERS = 2, BUTTON_BUILD = 3, BUTTON_RETURN_HOME = 4;
    private static final int BUTTON_FLUID_CLICK_BASE = 20, BUTTON_CLEAR_FLUID_FILTER_BASE = 20_000;
    private static final int BUTTON_SET_FLUID_FILTER_BASE = 1_000_000, FLUID_FILTER_GROUP_STRIDE = 65_536;
    private final RocketEntity rocket;
    // The menu can reach the client before the rocket starts being tracked.
    private boolean infiniteFuel;
    private String creativeSpeed;
    private final Container linker, cargo;
    private final int cargoSlotCount, cargoRows, fluidTankGroupCount;
    private int playerInventoryStartY, visibleCargoRows, visibleFluidRows, firstCargoRow, firstFluidGroup;
    private boolean compact;
    public boolean compact() { return compact; }
    public int fluidStartY() { return compact ? 154 : 176; }
    private final ContainerData data;

    public RocketMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) { this(id, inventory, clientData(buffer)); }
    private RocketMenu(int id, Inventory inventory, ClientData data) {
        this(id, inventory, inventory.player.level().getEntity(data.rocketId()) instanceof RocketEntity entity ? entity : null,
                data.cargoSlots(), data.fluidGroups(), data.linker());
        infiniteFuel = data.infiniteFuel();
        creativeSpeed = data.creativeSpeed();
    }
    public RocketMenu(int id, Inventory inventory, RocketEntity rocket) {
        this(id, inventory, rocket, rocket == null ? 0 : rocket.cargoSlotCount(),
                rocket == null ? 0 : rocket.fluidTankGroupCount(), rocket == null ? ItemStack.EMPTY : rocket.linker());
    }
    private RocketMenu(int id, Inventory inventory, RocketEntity rocket, int cargoSlots, int fluidGroups, ItemStack linkerStack) {
        super(NFContent.ROCKET_MENU.get(), id);
        this.rocket = rocket;
        infiniteFuel = rocket != null && rocket.hasInfiniteFuel();
        creativeSpeed = rocket != null && rocket.hasCreativeEngine() ? rocket.cruiseSpeed() : null;
        cargoSlotCount = Math.max(0, cargoSlots);
        cargoRows = Math.max(1, (cargoSlotCount + CARGO_COLUMNS - 1) / CARGO_COLUMNS);
        fluidTankGroupCount = Math.max(0, fluidGroups);
        layout(Integer.MAX_VALUE);
        linker = rocket == null || inventory.player.level().isClientSide
                ? new SimpleContainer(linkerStack) : new RocketLinkerContainer(rocket);
        cargo = rocket == null || inventory.player.level().isClientSide
                ? new SimpleContainer(cargoSlotCount) : new RocketCargoContainer(rocket, true, true);
        int dataCount = BASE_DATA_COUNT + fluidTankGroupCount * FLUID_DATA_COUNT;
        data = rocket == null || inventory.player.level().isClientSide ? new SimpleContainerData(dataCount) : new RocketData(rocket, fluidTankGroupCount);
        checkContainerDataCount(data, dataCount);
        addDataSlots(data);
        addSlot(new Slot(linker, 0, LINKER_SLOT_X, LINKER_SLOT_Y) {
            @Override public boolean mayPickup(Player player) { return !locked(); }
            @Override public boolean mayPlace(ItemStack stack) { return !locked() && stack.getItem() instanceof RocketLinkerItem; }
        });
        for (int slot = 0; slot < cargoSlotCount; slot++) {
            addSlot(cargoSlot(slot));
        }
        addPlayerInventory(inventory);
    }

    private void layout(int height) {
        compact = height < 238;
        int gap = compact ? 20 : 24;
        int fixedHeight = CARGO_START_Y + gap + INVENTORY_HEIGHT + BUTTON_AREA;
        visibleCargoRows = Math.min(cargoRows, Math.clamp((height - fixedHeight) / SLOT_SIZE, 1, MAX_CARGO_ROWS));
        visibleFluidRows = Math.min(fluidTankGroupCount, Math.clamp((height - fluidStartY() - BUTTON_AREA) / FLUID_ROW_HEIGHT, 1, MAX_FLUID_ROWS));
        int cargoBottom = CARGO_START_Y + visibleCargoRows * SLOT_SIZE;
        int infoBottom = Math.max(compact ? 176 : 196, fluidStartY() + visibleFluidRows * FLUID_ROW_HEIGHT);
        playerInventoryStartY = Math.max(cargoBottom + gap, infoBottom - INVENTORY_HEIGHT);
    }

    // Slot coordinates are final. Replace only the client view, preserving menu and container indices.
    public void fitScreen(int height) {
        int oldInventoryY = playerInventoryStartY;
        int oldRows = visibleCargoRows;
        layout(height);
        if (oldRows != visibleCargoRows) updateCargoWindow(firstCargoRow, oldRows);
        scrollFluids(firstFluidGroup);
        int offset = playerInventoryStartY - oldInventoryY;
        if (offset == 0) return;
        for (int index = cargoSlotOffset() + cargoSlotCount; index < slots.size(); index++) {
            var old = slots.get(index);
            replaceSlot(index, new Slot(old.container, old.getContainerSlot(), old.x, old.y + offset));
        }
    }

    private void replaceSlot(int index, Slot view) {
        view.index = index;
        slots.set(index, view);
    }

    private boolean locked() {
        if (rocket != null && !rocket.level().isClientSide) return rocket.cargoLocked();
        return value(13) != 0;
    }

    private Slot cargoSlot(int slot) {
        int row = slot / CARGO_COLUMNS - firstCargoRow;
        boolean visible = row >= 0 && row < visibleCargoRows;
        int x = visible ? CARGO_START_X + slot % CARGO_COLUMNS * SLOT_SIZE : -1000;
        int y = visible ? CARGO_START_Y + row * SLOT_SIZE : -1000;
        return new Slot(cargo, slot, x, y) {
            @Override public boolean isActive() { return visible; }
            @Override public boolean mayPlace(ItemStack stack) {
                return !locked() && cargo.canPlaceItem(slot, stack);
            }
            @Override public boolean mayPickup(Player player) {
                return !locked() && (!(cargo instanceof RocketCargoContainer bays) || bays.mayTake(slot));
            }
            @Override public int getMaxStackSize(ItemStack stack) {
                return cargo instanceof RocketCargoContainer bays
                        ? bays.placementLimit(slot, stack) : super.getMaxStackSize(stack);
            }
        };
    }

    public void scrollCargo(int row) {
        int next = Math.clamp(row, 0, cargoRows - visibleCargoRows);
        if (next != firstCargoRow) updateCargoWindow(next, visibleCargoRows);
    }

    private void updateCargoWindow(int row, int oldRows) {
        int oldStart = firstCargoRow * CARGO_COLUMNS;
        firstCargoRow = Math.clamp(row, 0, cargoRows - visibleCargoRows);
        int start = firstCargoRow * CARGO_COLUMNS;
        int end = Math.min(cargoSlotCount, start + visibleCargoRows * CARGO_COLUMNS);
        for (int i = oldStart; i < Math.min(cargoSlotCount, oldStart + oldRows * CARGO_COLUMNS); i++) {
            if (i < start || i >= end) replaceSlot(cargoSlotOffset() + i, cargoSlot(i));
        }
        for (int i = start; i < end; i++) replaceSlot(cargoSlotOffset() + i, cargoSlot(i));
    }

    public void scrollFluids(int group) {
        firstFluidGroup = Math.clamp(group, 0, fluidTankGroupCount - visibleFluidRows);
    }

    public int firstCargoRow() { return firstCargoRow; }
    public int visibleCargoRows() { return visibleCargoRows; }
    public int firstFluidGroup() { return firstFluidGroup; }
    public int visibleFluidRows() { return visibleFluidRows; }

    private static ClientData clientData(RegistryFriendlyByteBuf buffer) {
        int entityId = buffer.readVarInt(), cargoSlots = buffer.readVarInt(), fluidGroups = buffer.readVarInt();
        ItemStack linker = buffer.readBoolean() ? ItemStack.STREAM_CODEC.decode(buffer) : ItemStack.EMPTY;
        return new ClientData(entityId, cargoSlots, fluidGroups, linker, buffer.readBoolean(),
                buffer.readBoolean() ? buffer.readUtf(RocketSpeed.MAX_LENGTH) : null);
    }
    private record ClientData(int rocketId, int cargoSlots, int fluidGroups, ItemStack linker, boolean infiniteFuel, String creativeSpeed) { }

    public int value(int field) { return (data.get(field * 2) & 0xFFFF) | (data.get(field * 2 + 1) & 0xFFFF) << 16; }
    public ItemStack linker() { return linker.getItem(0); }
    public LaunchType launchType() { return LAUNCH_TYPES[value(LAUNCH_TYPE_FIELD)]; }
    public boolean canReturnHome(Player player) { return rocket != null && rocket.canReturnHome(player); }
    public int linkerSlotX() { return LINKER_SLOT_X; }
    public int linkerSlotY() { return LINKER_SLOT_Y; }
    public int cargoSlotOffset() { return 1; }
    public int fluidTankGroupCount() { return fluidTankGroupCount; }
    public int fluidSlotX(int group) { return FLUID_START_X; }
    public int fluidSlotY(int group) {
        int row = group - firstFluidGroup;
        return row < 0 || row >= visibleFluidRows ? -1000 : fluidStartY() + row * FLUID_ROW_HEIGHT;
    }
    public int fluidFilterX(int group) { return FLUID_START_X + 20; }
    public int fluidFilterY(int group) { return fluidSlotY(group); }
    public FluidStack fluidStack(int group) {
        if (group < 0 || group >= fluidTankGroupCount) return FluidStack.EMPTY;
        Fluid fluid = NFContent.clientFluidById(data.get(fluidDataIndex(group, 0)));
        int amount = Math.max(0, data.get(fluidDataIndex(group, 1)));
        return fluid == Fluids.EMPTY || amount <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, amount);
    }
    public int fluidCapacity(int group) { return group < 0 || group >= fluidTankGroupCount ? 0 : Math.max(0, data.get(fluidDataIndex(group, 2))); }
    public FluidStack fluidFilter(int group) {
        if (group < 0 || group >= fluidTankGroupCount) return FluidStack.EMPTY;
        Fluid fluid = NFContent.clientFluidById(data.get(fluidDataIndex(group, 3)));
        return fluid == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(fluid, 1);
    }
    public static int fluidFilterButtonId(int group, Fluid fluid) {
        return BUTTON_SET_FLUID_FILTER_BASE + group * FLUID_FILTER_GROUP_STRIDE + BuiltInRegistries.FLUID.getId(fluid);
    }

    @Override public boolean stillValid(Player player) { return rocket == null ? player.level().isClientSide : !rocket.miningAsteroid() && rocket.accessible(player); }
    @Override
    public void clicked(int index, int button, ClickType type, Player player) {
        // Vanilla requires pickup permission to add to an occupied slot. A loading
        // station may accept more of the same cargo while extraction is disabled.
        if (type == ClickType.PICKUP && (button == 0 || button == 1)
                && index >= cargoSlotOffset() && index < cargoSlotOffset() + cargoSlotCount) {
            Slot slot = slots.get(index);
            ItemStack carried = getCarried();
            if (!carried.isEmpty() && ItemStack.isSameItemSameComponents(slot.getItem(), carried)
                    && !slot.mayPickup(player) && slot.mayPlace(carried)) {
                setCarried(slot.safeInsert(carried, button == 0 ? carried.getCount() : 1));
                return;
            }
        }
        super.clicked(index, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (locked() || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack original = slot.getItem().copy(), moving = slot.getItem();
        int cargoStart = cargoSlotOffset(), playerStart = cargoStart + cargoSlotCount, playerEnd = playerStart + 36;
        if (index < playerStart) {
            if (!moveItemStackTo(moving, playerStart, playerEnd, true)) return ItemStack.EMPTY;
        } else {
            boolean moved = moving.getItem() instanceof RocketLinkerItem && moveItemStackTo(moving, 0, 1, false);
            if (!moving.isEmpty() && cargoSlotCount > 0) moved |= moveItemStackTo(moving, cargoStart, playerStart, false);
            if (!moved) return ItemStack.EMPTY;
        }
        if (moving.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        return original;
    }
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (player.isSpectator() || rocket == null || !stillValid(player)) return false;
        if (id == BUTTON_RETURN_HOME) {
            if (!rocket.requestReturnHome(player)) return false;
            player.closeContainer();
            return true;
        }
        if (id == BUTTON_FLIGHT || id == BUTTON_BUILD) {
            if (!rocket.flying() && !rocket.drivePowered()) {
                player.displayClientMessage(Component.translatable("message.orionstech.rocket.no_drive_power"), true);
                return false;
            }
            if (!rocket.flying() && !rocket.hasFuel()) {
                player.displayClientMessage(Component.translatable(rocket.ionPowered() ? "message.orionstech.rocket.no_xenon" : "message.orionstech.rocket.no_fuel"), true);
                return false;
            }
            if (!rocket.flying() && !rocket.hasOxidizer()) {
                player.displayClientMessage(Component.translatable("message.orionstech.rocket.no_oxidizer"), true);
                return false;
            }
            boolean started = rocket.startTestFlight(player, id == BUTTON_BUILD);
            if (!started && rocket.destinationFailure() != null) {
                player.displayClientMessage(Component.translatable(rocket.destinationFailure()), true);
            } else if (!started && rocket.asteroidFailure() != null) {
                player.displayClientMessage(Component.translatable("message.orionstech.asteroid." + rocket.asteroidFailure()), true);
            } else if (!started && rocket.satelliteDeploymentRejected()) {
                player.displayClientMessage(Component.translatable(
                        "message.spaced_core.rocket.satellite_already_installed"), true);
            }
            return started;
        }
        if (id == BUTTON_DISASSEMBLE) return rocket.disassemble();
        if (id == CLEAR_FILTERS && !player.isSpectator()) {
            for (int group = 0; group < fluidTankGroupCount; group++)
                rocket.setFluidTankGroupFilter(group, Fluids.EMPTY);
            return true;
        }
        if (id >= BUTTON_FLUID_CLICK_BASE && id < BUTTON_FLUID_CLICK_BASE + fluidTankGroupCount) {
            return MenuFluidTransfer.interactCarried(this, player, rocket.fluidTankHandler(id - BUTTON_FLUID_CLICK_BASE));
        }
        if (id >= BUTTON_CLEAR_FLUID_FILTER_BASE && id < BUTTON_CLEAR_FLUID_FILTER_BASE + fluidTankGroupCount) {
            return rocket.setFluidTankGroupFilter(id - BUTTON_CLEAR_FLUID_FILTER_BASE, Fluids.EMPTY);
        }
        if (id >= BUTTON_SET_FLUID_FILTER_BASE) {
            int encoded = id - BUTTON_SET_FLUID_FILTER_BASE, group = encoded / FLUID_FILTER_GROUP_STRIDE;
            Fluid filter = BuiltInRegistries.FLUID.byId(encoded % FLUID_FILTER_GROUP_STRIDE);
            return group < fluidTankGroupCount && filter != Fluids.EMPTY && rocket.setFluidTankGroupFilter(group, filter);
        }
        return false;
    }
    public boolean ionPowered() { return value(DRIVE) == 1; }
    private long longValue(int field) {
        return Integer.toUnsignedLong(value(field)) | ((long) value(field + 1) << 32);
    }
    public long xenonUnits() { return longValue(XENON); }
    private int gravity() { return value(GRAVITY) > 0 ? value(GRAVITY) : RocketGravity.EARTH; }
    public int liftLimit() { return RocketGravity.liftLimit(value(1), ionPowered(), gravity()); }
    public double burnFraction() { return value(BURN_FRACTION) / (double) RocketGravity.EARTH; }
    public double xenonRate() { return (double) value(1) * gravity() / RocketGravity.EARTH; }
    public boolean hasXenon() {
        return xenonUnits() * RocketGravity.EARTH - value(BURN_FRACTION) >= (long) value(1) * gravity();
    }
    public long cellEnergy() { return longValue(CELL_FE); }
    public int oxidizerUnits() { return value(OXIDIZER_FIELD); }
    public int oxidizerCapacity() { return value(OXIDIZER_CAPACITY_FIELD); }
    public boolean hasInfiniteFuel() { return infiniteFuel; }
    public boolean hasCreativeEngine() { return creativeSpeed != null; }
    public String cruiseSpeed() { return rocket != null && rocket.hasCreativeEngine() ? rocket.cruiseSpeed() : creativeSpeed; }
    public void setCruiseSpeed(String speed) {
        if (!hasCreativeEngine() || RocketSpeed.parse(speed) <= 0) return;
        creativeSpeed = speed;
        if (rocket != null) rocket.setCruiseSpeed(speed);
    }
    public boolean canDisassemble() { return rocket != null && rocket.canDisassemble(); }
    public int miningDrills() { return rocket == null ? 0 : rocket.miningDrills(); }
    public int cargoSlotCount() { return cargoSlotCount; }
    public int cargoRows() { return cargoRows; }
    public int playerInventoryStartY() { return playerInventoryStartY; }
    public int imageHeight() { return playerInventoryStartY + INVENTORY_HEIGHT + BUTTON_AREA; }
    public int fluidClickButton(int group) { return BUTTON_FLUID_CLICK_BASE + group; }
    public int clearFluidFilterButton(int group) { return BUTTON_CLEAR_FLUID_FILTER_BASE + group; }

    private int fluidDataIndex(int group, int field) { return BASE_DATA_COUNT + group * FLUID_DATA_COUNT + field; }
    private void addPlayerInventory(Inventory inventory) {
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column + row * 9 + 9, CARGO_START_X + column * SLOT_SIZE, playerInventoryStartY + row * SLOT_SIZE));
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, CARGO_START_X + column * SLOT_SIZE, playerInventoryStartY + 58));
    }

    private static final class RocketData implements ContainerData {
        private final RocketEntity rocket; private final int groups;
        private RocketData(RocketEntity rocket, int groups) { this.rocket = rocket; this.groups = groups; }
        @Override public int get(int index) {
            if (index < BASE_DATA_COUNT) {
                int value = switch (index / 2) {
                    case 0 -> rocket.weightBlocks(); case 1 -> rocket.engineCount(); case 2 -> (int) rocket.fuelUnits();
                    case 3 -> rocket.capacity(); case 4 -> rocket.phase().ordinal(); case 5 -> (int) Math.round(rocket.getY() * 100);
                    case 6 -> (int) Math.round(rocket.getDeltaMovement().y * 2000); case 7 -> rocket.canTestFlight() ? 1 : 0;
                    case OXYGEN_SATURATION_FIELD -> rocket.oxygenSaturation();
                    case OXYGEN_MAX_FIELD -> rocket.oxygenSaturationMax();
                    case OXYGEN_SEALED_FIELD -> rocket.hasSealedCompartment() ? 1 : 0;
                    case OXIDIZER_FIELD -> rocket.oxidizerUnits();
                    case OXIDIZER_CAPACITY_FIELD -> rocket.oxidizerCapacity();
                    case DRIVE -> rocket.ionPowered() ? 1 : 0;
                    case GRAVITY -> rocket.localGravity();
                    case BURN_FRACTION -> rocket.fuelFraction();
                    case XENON -> (int) rocket.xenonUnits();
                    case XENON + 1 -> (int) (rocket.xenonUnits() >>> 32);
                    case CELL_FE -> rocket.ionPowered() ? (int) rocket.freight.energy() : 0;
                    case CELL_FE + 1 -> rocket.ionPowered() ? (int) (rocket.freight.energy() >>> 32) : 0;
                    case MAX_FLIGHT_SECONDS_FIELD -> rocket.hasInfiniteFuel() && !rocket.ionPowered() ? 0
                            : (int) Math.min(Integer.MAX_VALUE, Math.round(rocket.maximumFlightSeconds() * 100.0D));
                    case 13 -> rocket.cargoLocked() ? 1 : 0;
                    case LAUNCH_TYPE_FIELD -> index % 2 == 0 ? rocket.launchType().ordinal() : 0;
                    default -> 0;
                };
                return index % 2 == 0 ? value & 0xFFFF : value >>> 16;
            }
            int fluidIndex = index - BASE_DATA_COUNT, group = fluidIndex / FLUID_DATA_COUNT;
            if (group < 0 || group >= groups) return 0;
            return switch (fluidIndex % FLUID_DATA_COUNT) {
                case 0 -> NFContent.clientFluidId(rocket.fluidTankGroupFluid(group).getFluid());
                case 1 -> rocket.fluidTankGroupFluid(group).getAmount();
                case 2 -> rocket.fluidTankGroupCapacity(group);
                case 3 -> NFContent.clientFluidId(rocket.fluidTankGroupFilter(group).getFluid());
                default -> 0;
            };
        }
        @Override public void set(int index, int value) { }
        @Override public int getCount() { return BASE_DATA_COUNT + groups * FLUID_DATA_COUNT; }
    }
}
