package dev.oriontech.neoforge.tank;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

public final class FluidTankMenu extends AbstractContainerMenu implements dev.oriontech.neoforge.menu.FluidClearTarget.Menu {
    private final BlockPos pos;
    private final FluidTankBlockEntity tank;
    private final ContainerData data;
    private final boolean creative;
    private final int capacity;
    public FluidTankMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) { this(id, inventory, buffer.readBlockPos()); }
    public FluidTankMenu(int id, Inventory inventory, BlockPos pos) {
        super(ModMenus.FLUID_TANK.get(), id); this.pos = pos;
        this.tank = inventory.player.level().getBlockEntity(pos) instanceof FluidTankBlockEntity be ? be : null;
        var state = inventory.player.level().getBlockState(pos);
        this.creative = state.is(ModTanks.CREATIVE.get());
        this.capacity = state.getBlock() instanceof FluidTankBlock block ? block.capacity() : FluidTankBlock.STEEL_CAPACITY;
        this.data = inventory.player.level().isClientSide || tank == null ? new SimpleContainerData(4) : new ContainerData() {
            @Override public int get(int index) {
                return switch(index) {
                    // 유체량은 16비트 데이터 슬롯 두 개로 나눠 보낸다.
                    case 0 -> tank.amount() & 0xFFFF;
                    case 1 -> tank.trash() ? 1 : 0;
                    case 2 -> BuiltInRegistries.FLUID.getId(tank.creative() ? tank.selectedFluid() : tank.displayedFluid().getFluid());
                    case 3 -> tank.amount() >>> 16;
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 4; }
        };
        int x = creative ? 79 : 8, y = creative ? 164 : 95;
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, 9 + row * 9 + column, x + column * 18, y + row * 18));
        }
        for(int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, x + column * 18, y + 58));
        addDataSlots(data);
    }
    public boolean creative() { return creative; }
    public boolean trash() { return data.get(1) != 0; }
    public int amount() { return (data.get(0) & 0xFFFF) | (data.get(3) << 16); }
    public int capacity() { return capacity; }
    public FluidStack fluid() {
        Fluid fluid = BuiltInRegistries.FLUID.byId(data.get(2));
        return fluid == null || fluid == Fluids.EMPTY || trash() ? FluidStack.EMPTY : new FluidStack(fluid, Math.max(1, amount()));
    }
    @Override public boolean stillValid(Player player) {
        return player.level().getBlockEntity(pos) instanceof FluidTankBlockEntity
                && (player.level().isClientSide || player.level().getBlockEntity(pos) == tank)
                && player.distanceToSqr(pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5) < 64;
    }
    public void selectFluid(Player player, ResourceLocation id) {
        if (player.isSpectator() || !creative || tank == null || !stillValid(player) || !BuiltInRegistries.FLUID.containsKey(id)) return;
        Fluid selected = BuiltInRegistries.FLUID.get(id);
        if (selected != Fluids.EMPTY) tank.select(selected);
        broadcastChanges();
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (tank == null || !stillValid(player)) return false;
        if (creative && (id == 0 || id == 1)) {
            tank.setTrash(id == 1); broadcastChanges(); return true;
        }
        if (id == 2) {
            // Menu buttons are first queried on the client to decide whether to send the click packet.
            // 용기 이동은 서버의 실제 인벤토리를 사용하므로 클라이언트에서는 클릭만 승인한다.
            if (player.level().isClientSide) return true;
            boolean changed = transferCarriedFluid(player);
            if (changed) broadcastChanges();
            return changed;
        }
        return false;
    }
    private boolean transferCarriedFluid(Player player) {
        ItemStack carried=getCarried();
        if(carried.isEmpty())return false;
        if(FluidTankItemTransfer.isTankItem(carried))return FluidTankItemTransfer.transferCarried(this,player,tank.handler(),false);
        IItemHandler inventory=new InvWrapper(player.getInventory());
        // A non-empty carried container is input to the tank; an empty one is filled from it.
        // Trying to fill first can draw fluid back out of the tank when both directions are possible.
        if(!FluidUtil.getFluidContained(carried).orElse(FluidStack.EMPTY).isEmpty()){
            var result=FluidUtil.tryEmptyContainerAndStow(carried,tank.handler(),inventory,Integer.MAX_VALUE,player,true);
            if(result.isSuccess()){
                setCarried(result.getResult());
                return true;
            }
        }else{
            var result=FluidUtil.tryFillContainerAndStow(carried,tank.handler(),inventory,Integer.MAX_VALUE,player,true);
            if(result.isSuccess()){
                setCarried(result.getResult());
                return true;
            }
        }
        // BucketItem 호환이 부족한 용기도 탱크 GUI에서는 직접 교환한다.
        if(carried.is(Items.BUCKET)){
            FluidStack drained=tank.handler().drain(1000,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE);
            if(drained.getAmount()<1000)return false;
            Item bucket=drained.getFluid().getBucket();
            if(bucket==Items.AIR)return false;
            FluidStack actual=tank.handler().drain(1000,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            if(actual.getAmount()<1000){if(!actual.isEmpty())tank.handler().fill(actual,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);return false;}
            setCarried(new ItemStack(bucket));
            return true;
        }
        if(carried.getItem() instanceof BucketItem){
            FluidStack offered=FluidUtil.getFluidContained(carried).orElse(FluidStack.EMPTY);
            if(offered.getAmount()<1000)return false;
            FluidStack bucketFluid=offered.copyWithAmount(1000);
            if(tank.handler().fill(bucketFluid,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE)<1000)return false;
            if(tank.handler().fill(bucketFluid,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE)<1000)return false;
            setCarried(new ItemStack(Items.BUCKET));
            return true;
        }
        return false;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if(index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if(!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack=slot.getItem(), original=stack.copy();
        if(!moveItemStackTo(stack, index<27?27:0, index<27?36:27, false)) return ItemStack.EMPTY;
        if(stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player,stack); return original;
    }
    @Override public dev.oriontech.neoforge.menu.FluidClearTarget fluidClearTarget(int slot){return slot==0&&!creative&&tank!=null&&!tank.isRemoved()?dev.oriontech.neoforge.menu.FluidClearTarget.tank(tank,tank.handler()):null;}
}
