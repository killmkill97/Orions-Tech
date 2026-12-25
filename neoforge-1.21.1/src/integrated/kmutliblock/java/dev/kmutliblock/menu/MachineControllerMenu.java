package dev.kmutliblock.menu;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.registry.ApiContent;
import dev.oriontech.neoforge.registry.ModCnc;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Controller status and the CNC's per-installation display selector. */
public final class MachineControllerMenu extends AbstractContainerMenu {
    public static final int DATA_FORMED = 0;
    public static final int DATA_PROGRESS = 1;
    public static final int DATA_DURATION = 2;
    public static final int CNC_NORMAL = 10, CNC_MAGNIFIED = 11;
    private static final int DATA_COUNT = 3;

    private final Inventory inventory;
    private final ContainerData data;
    @Nullable private final BlockPos controllerPos;
    @Nullable private final ApiMachineControllerBlockEntity serverController;
    private final String initialRecipeId;
    private final String initialStatusMessage;

    public MachineControllerMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainerData(DATA_COUNT), null, null, "", "", 0);
    }

    public MachineControllerMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, readClientInit(buffer));
    }

    private MachineControllerMenu(int containerId, Inventory inventory, ClientInit init) {
        this(containerId, inventory, new SimpleContainerData(DATA_COUNT), null,
                init.pos(), init.recipeId(), init.statusMessage(), init.turbine());
    }

    public MachineControllerMenu(int containerId, Inventory inventory, ApiMachineControllerBlockEntity controller) {
        this(containerId, inventory, controller.menuData(), controller, controller.getBlockPos(),
                controller.currentRecipeId(), controller.statusMessage(), controller.turbine == null ? 0
                        : controller.turbine instanceof dev.oriontech.neoforge.turbine.LargeCombustionTurbine ? 2 : 1);
    }

    private MachineControllerMenu(int containerId, Inventory inventory, ContainerData data,
            @Nullable ApiMachineControllerBlockEntity controller, @Nullable BlockPos controllerPos,
            String initialRecipeId, String initialStatusMessage, int turbine) {
        super(ApiContent.MACHINE_CONTROLLER_MENU.get(), containerId);
        this.inventory = inventory;
        this.data = data;
        this.serverController = controller;
        this.controllerPos = controllerPos;
        this.initialRecipeId = initialRecipeId;
        this.initialStatusMessage = initialStatusMessage;
        checkContainerDataCount(data, DATA_COUNT);
        this.addDataSlots(data);
        // Opening a screen can precede the client chunk update for a newly built controller.
        combustion = turbine == 2;
        int fields = combustion ? dev.oriontech.neoforge.turbine.LargeCombustionTurbine.FIELDS
                : turbine == 1 ? dev.oriontech.neoforge.turbine.LargeGasTurbine.FIELDS : 0;
        turbineReadings = new net.minecraft.world.inventory.DataSlot[fields * 2];
        if (fields > 0) {
            for (int i = 0; i < turbineReadings.length; i++) {
                final int field = i / 2, shift = (i % 2) * 16;
                turbineReadings[i] = controller == null ? net.minecraft.world.inventory.DataSlot.standalone()
                        : new net.minecraft.world.inventory.DataSlot() {
                            @Override public int get() { return (controller.turbine.reading(field) >>> shift) & 65535; }
                            @Override public void set(int value) {}
                        };
                addDataSlot(turbineReadings[i]);
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return this.controllerPos == null || (this.serverController == null || !this.serverController.isRemoved())
                && player.distanceToSqr(this.controllerPos.getX() + 0.5D, this.controllerPos.getY() + 0.5D,
                this.controllerPos.getZ() + 0.5D) <= 64.0D;
    }

    public boolean isCnc() {
        var controller = this.getController();
        return controller != null && controller.cnc != null;
    }

    public ModCnc.View cncView() {
        var controller = getController();
        return controller == null ? ModCnc.View.SOLAR_SYSTEM : controller.cncView();
    }

    public boolean cncMagnified() {
        var controller = getController();
        return controller != null && controller.cncMagnified();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (serverController == null || serverController.cnc == null || player != inventory.player
                || player.isSpectator() || !stillValid(player)
                || player.level().getBlockEntity(controllerPos) != serverController) return false;
        if (id == CNC_NORMAL || id == CNC_MAGNIFIED) {
            if (serverController.cncView() != ModCnc.View.LOCAL_GROUP) return false;
            serverController.selectCncView(ModCnc.View.LOCAL_GROUP, id == CNC_MAGNIFIED);
            return true;
        }
        var views = ModCnc.View.values();
        if (id < 0 || id >= views.length) return false;
        serverController.selectCncView(views[id], serverController.cncMagnified());
        return true;
    }

    /** A structure-only controller uses the two unused recipe fields for its live inspection result. */
    public net.minecraft.network.chat.Component cncStatus() {
        var statuses = dev.oriontech.neoforge.validation.CncValidation.Status.values();
        int status = this.data.get(DATA_DURATION);
        return statuses[status >= 0 && status < statuses.length ? status : 0].message(this.data.get(DATA_PROGRESS));
    }

    private final net.minecraft.world.inventory.DataSlot[] turbineReadings;

    private final boolean combustion;
    public boolean isCombustion() { return combustion; }

    public boolean isTurbine() { return turbineReadings.length != 0; }

    public int turbine(int field) {
        var low = turbineReadings[field * 2];
        return low == null ? 0 : (low.get() & 65535) | turbineReadings[field * 2 + 1].get() << 16;
    }

    public boolean isAirCompressor() {
        var controller=getController();
        return controller!=null && controller.compressor!=null;
    }

    public boolean isS7Entities() {
        var controller = this.getController();
        return controller != null && dev.oriontech.neoforge.registry.ModS7Entities.ID.equals(controller.targetDefinitionId());
    }
    public boolean isFormed() { return this.data.get(DATA_FORMED) != 0; }
    public int progress() { return Math.max(0, this.data.get(DATA_PROGRESS)); }
    public int duration() { return Math.max(0, this.data.get(DATA_DURATION)); }
    public int remainingTicks() { return Math.max(0, this.duration() - this.progress()); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    public String recipeId() {
        ApiMachineControllerBlockEntity controller = this.getController();
        return controller == null ? this.initialRecipeId : controller.currentRecipeId();
    }

    public String statusMessage() {
        ApiMachineControllerBlockEntity controller = this.getController();
        return controller == null ? this.initialStatusMessage : controller.statusMessage();
    }

    @Nullable
    private ApiMachineControllerBlockEntity getController() {
        if (this.serverController != null) return this.serverController;
        if (this.controllerPos != null
                && this.inventory.player.level().getBlockEntity(this.controllerPos) instanceof ApiMachineControllerBlockEntity controller) {
            return controller;
        }
        return null;
    }

    private static ClientInit readClientInit(RegistryFriendlyByteBuf buffer) {
        return new ClientInit(buffer.readBlockPos(), buffer.readUtf(), buffer.readUtf(), buffer.isReadable() ? buffer.readUnsignedByte() : 0);
    }

    private record ClientInit(BlockPos pos, String recipeId, String statusMessage, int turbine) { }
}
