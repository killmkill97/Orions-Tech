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
        this(containerId, inventory, new SimpleContainerData(DATA_COUNT), null, null, "", "");
    }

    public MachineControllerMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, readClientInit(buffer));
    }

    private MachineControllerMenu(int containerId, Inventory inventory, ClientInit init) {
        this(containerId, inventory, new SimpleContainerData(DATA_COUNT), null,
                init.pos(), init.recipeId(), init.statusMessage());
    }

    public MachineControllerMenu(int containerId, Inventory inventory, ApiMachineControllerBlockEntity controller) {
        this(containerId, inventory, controller.menuData(), controller, controller.getBlockPos(),
                controller.currentRecipeId(), controller.statusMessage());
    }

    private MachineControllerMenu(int containerId, Inventory inventory, ContainerData data,
            @Nullable ApiMachineControllerBlockEntity controller, @Nullable BlockPos controllerPos,
            String initialRecipeId, String initialStatusMessage) {
        super(ApiContent.MACHINE_CONTROLLER_MENU.get(), containerId);
        this.inventory = inventory;
        this.data = data;
        this.serverController = controller;
        this.controllerPos = controllerPos;
        this.initialRecipeId = initialRecipeId;
        this.initialStatusMessage = initialStatusMessage;
        checkContainerDataCount(data, DATA_COUNT);
        this.addDataSlots(data);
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
        return new ClientInit(buffer.readBlockPos(), buffer.readUtf(), buffer.readUtf());
    }

    private record ClientInit(BlockPos pos, String recipeId, String statusMessage) { }
}
