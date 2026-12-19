package dev.oriontech.neoforge.me;

import dev.kmutliblock.multiblock.*;
import dev.kmutliblock.voltage.NFVoltageTier;
import dev.oriontech.neoforge.voidstorage.VoidStorageData;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.*;

public final class MeDeviceEntity extends BlockEntity implements MultiblockPart, MenuProvider, net.neoforged.neoforge.client.extensions.IMenuProviderExtension {
    @Override
    public void writeClientSideData(AbstractContainerMenu menu, net.minecraft.network.RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(worldPosition);
        buffer.writeUUID(((MeDeviceMenu) menu).session);
    }

    private UUID id;
    private boolean claimed;
    private MeDeviceData data;
    private MeNetworkBridge network = MeNetworkBridge.NONE;
    private CompoundTag nodeData = new CompoundTag();
    private BlockPos controllerPos;
    private boolean fixedOutputOwner;
    private ResourceLocation multiblockCasing;
    private MePatternSpec[] specs = new MePatternSpec[18];
    private long specRevision = -1;

    public MeDeviceEntity(BlockPos pos, BlockState state) {
        super(MeHatches.ENTITY.get(), pos, state);
    }

    public UUID id() {
        return id;
    }

    public MeHatches.Kind kind() {
        return ((MeHatches.MeBlock) getBlockState().getBlock()).kind;
    }

    public MeDeviceData data() {
        if (!(level instanceof ServerLevel server) || !claimed || isRemoved()) return null;
        if (data == null) {
            data = MeDeviceData.get(server, id);
            data.main.bind(kind());
        }
        return data;
    }

    public MeNetworkBridge network() {
        return network;
    }

    public void bind(UUID requested) {
        if (!(level instanceof ServerLevel server)) return;
        if (id != null && claimed)
            VoidStorageData.Anchors.get(server).release(id, server.dimension().location().toString(), worldPosition);
        id = requested == null ? UUID.randomUUID() : requested;
        data = null;
        claimed = VoidStorageData.Anchors.get(server).claim(id, server.dimension().location().toString(), worldPosition);
        specRevision = -1;
        structuralFieldsChanged();
        network.rebound();
        setChanged();
    }

    public void changed() {
        if (data() != null) data.changed();
        setChanged();
        network.changed();
    }

    public void bindController(BlockPos pos, boolean fixed) {
        if (!Objects.equals(controllerPos, pos) || fixedOutputOwner != fixed) {
            controllerPos = pos.immutable();
            fixedOutputOwner = fixed;
            structuralFieldsChanged();
            setChanged();
            network.changed();
        }
    }

    void structuralFieldsChanged() {
        if (!dev.oriontech.neoforge.validation.ShadowValidation.DISABLED && level instanceof ServerLevel server) {
            var chunk = server.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4);
            if (chunk != null) dev.oriontech.neoforge.validation.ShadowValidation.entityChanged(chunk, worldPosition);
        }
    }

    public BlockState multiblockCasingState() {
        return multiblockCasing == null ? null : BuiltInRegistries.BLOCK.getOptional(multiblockCasing).map(net.minecraft.world.level.block.Block::defaultBlockState).orElse(null);
    }

    public void setMultiblockCasing(ResourceLocation casing) {
        updateMultiblockCasing(casing, false);
    }

    public void refreshMultiblockCasing(ResourceLocation casing) {
        updateMultiblockCasing(casing, true);
    }

    private void updateMultiblockCasing(ResourceLocation casing, boolean force) {
        if (!force && Objects.equals(multiblockCasing, casing)) return;
        multiblockCasing = casing;
        setChanged();
        if (level != null) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }

    public dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity controller() {
        return level != null && controllerPos != null && level.hasChunkAt(controllerPos) && level.getBlockEntity(controllerPos) instanceof dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity c && c.isFormed() ? c : null;
    }

    public boolean fixedOutputs() {
        return fixedOutputOwner;
    }

    public boolean absorb() {
        return kind() == MeHatches.Kind.PATTERN && data() != null && data.absorb && !fixedOutputs();
    }

    public MePatternSpec spec(int slot) {
        if (data() == null) return null;
        if (specRevision != data.patternsRevision) {
            for (int i = 0; i < 18; i++)
                try {
                    specs[i] = network.decode(data.patterns[i]);
                } catch (RuntimeException malformed) {
                    specs[i] = null;
                }
            specRevision = data.patternsRevision;
        }
        return specs[slot];
    }

    public boolean accepts(MeKey key) {
        var d = data();
        if (d == null || key == null) return false;
        boolean any = false;
        for (var ghost : d.ghosts)
            if (ghost != null) {
                any = true;
                if (ghost.equals(key)) return true;
            }
        return !any;
    }

    private int configuredSlot(MeKey key) {
        var d = data();
        if (d == null || key == null) return -1;
        for (int i = 0; i < MeBuffer.TYPES; i++) if (key.equals(d.ghosts[i])) return i;
        return -1;
    }

    private boolean hasFilters() {
        var d = data();
        if (d == null) return false;
        for (var ghost : d.ghosts) if (ghost != null) return true;
        return false;
    }

    private long networkInsert(MeKey key, long amount, boolean simulate) {
        if (amount <= 0 || key == null) return 0;
        try {
            return Math.clamp(network.insert(key, amount, simulate), 0, amount);
        } catch (RuntimeException failure) {
            return 0;
        }
    }

    private boolean safe(MeKey key) {
        return key != null && (key.isFluid() ? MeDevicePackets.safe(key, level.registryAccess()) : dev.oriontech.neoforge.voidstorage.StorageWireSafety.roundtrip(key.item(), level.registryAccess()));
    }

    /** Front pulls replenish configured slots only. Never import the remainder into the grid. */
    public int receiveFromFront(MeKey key, int amount, boolean simulate) {
        if (key == null || amount <= 0 || !kind().input() || key.isFluid() != kind().fluid()) return 0;
        int slot = configuredSlot(key);
        if (slot < 0 || !safe(key)) return 0;
        long moved = key.isFluid() ? insertFluidBuffer(key, amount, simulate)
                : insertItemBuffer(slot, key, amount, simulate);
        if (moved > 0 && !simulate) changed();
        return (int) moved;
    }

    private long insertItemBuffer(int slot, MeKey key, long amount, boolean simulate) {
        var d = data();
        if (d == null || slot < 0 || slot >= MeBuffer.TYPES || key == null || key.isFluid()) return 0;
        if (kind() == MeHatches.Kind.ITEM_INPUT) {
            if (!key.equals(d.ghosts[slot])) return 0;
            return d.main.insert(slot, key, Math.min(amount, Math.max(0, d.targets[slot] - d.main.amount(slot))), simulate);
        }
        if (kind() == MeHatches.Kind.ITEM_OUTPUT) {
            if (configuredSlot(key) < 0) return 0;
            return d.main.insert(configuredSlot(key), key, amount, simulate);
        }
        return 0;
    }

    private long insertFluidBuffer(MeKey key, long amount, boolean simulate) {
        var d = data();
        if (d == null || key == null || !key.isFluid()) return 0;
        int filter = configuredSlot(key);
        if (kind() == MeHatches.Kind.FLUID_INPUT) {
            if (filter < 0) return 0;
            int index = MeBuffer.TYPES + filter;
            return d.main.insert(index, key, Math.min(amount, Math.max(0, d.targets[filter] - d.main.amount(index))), simulate);
        }
        if (kind() == MeHatches.Kind.FLUID_OUTPUT) {
            if (filter < 0) return 0;
            return d.main.insert(MeBuffer.TYPES + filter, key, amount, simulate);
        }
        return 0;
    }

    public boolean returnInputs(int slot) {
        if (data() == null || slot < 0 || slot >= 18 || data.hasCancelPending(slot)) return false;
        if (data.inputs[slot].isEmpty()) {
            data.returning[slot] = false;
            return true;
        }
        var before = data.inputs[slot].entries();
        data.returning[slot] = true;
        data.patternsRevision++;
        changed();
        boolean complete = network.returnUnused(data.inputs[slot]);
        for (var entry : before) {
            long left = data.inputs[slot].count(entry.key());
            long sent = entry.amount() - left;
            if (sent > 0) data.removeOwnedAny(slot, entry.key(), sent);
        }
        if (level instanceof ServerLevel server) data.indexOwned(server, id);
        if (complete) {
            data.returning[slot] = false;
            data.patternsRevision++;
            changed();
        }
        return complete;
    }

    public boolean replacePattern(int slot, ItemStack stack, boolean execute) {
        if (data() == null || slot < 0 || slot >= 18 || data.hasCancelPending(slot) || data.unresolvedPatterns[slot] != null || !stack.isEmpty() && (!network.pattern(stack) || !dev.oriontech.neoforge.voidstorage.StorageWireSafety.roundtrip(stack, level.registryAccess())))
            return false;
        var old = data.patterns[slot];
        if (ItemStack.isSameItemSameComponents(old, stack)) return true;
        if (!data.inputs[slot].isEmpty()) {
            if (!execute) return false;
            if (!returnInputs(slot)) return false;
        }
        if (execute) {
            data.patterns[slot] = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
            specRevision = -1;
            data.patternsRevision++;
            changed();
        }
        return true;
    }

    @Override
    public PartRole role() {
        return kind() == MeHatches.Kind.PATTERN && fixedOutputOwner ? PartRole.FLUID_INPUT : kind().role;
    }

    @Override
    public NFVoltageTier tier() {
        return NFVoltageTier.LV;
    }

    @Override
    public BlockPos partPos() {
        return worldPosition;
    }

    @Override
    public boolean isAvailableForMultiblock() {
        return data() != null;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new MeDeviceMenu(id, inv, worldPosition);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        dev.oriontech.neoforge.hatch.HatchAutomation.schedule(this);
        if (level instanceof ServerLevel) {
            if (id == null) bind(null);
            else
                claimed = VoidStorageData.Anchors.get((ServerLevel) level).claim(id, level.dimension().location().toString(), worldPosition);
            if (claimed) {
                data().indexOwned((ServerLevel) level, id);
                if (net.neoforged.fml.ModList.get().isLoaded("ae2")) {
                    network = new dev.oriontech.neoforge.me.ae2.AeMeBridge(this);
                    network.load(nodeData);
                    network.create();
                }
            }
        }
    }

    @Override
    public void setRemoved() {
        network.destroy();
        network = MeNetworkBridge.NONE;
        data = null;
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        if (id != null) t.putUUID("MeId", id);
        if (controllerPos != null) t.putLong("MeController", controllerPos.asLong());
        network.save(nodeData);
        t.put("MeNode", nodeData);
        t.putBoolean("MeFixedOutputOwner", fixedOutputOwner);
        if (multiblockCasing != null) t.putString("MeCasing", multiblockCasing.toString());
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        id = t.hasUUID("MeId") ? t.getUUID("MeId") : null;
        controllerPos = t.contains("MeController") ? BlockPos.of(t.getLong("MeController")) : null;
        fixedOutputOwner = t.getBoolean("MeFixedOutputOwner");
        nodeData = t.getCompound("MeNode").copy();
        multiblockCasing = t.contains("MeCasing", Tag.TAG_STRING) ? ResourceLocation.tryParse(t.getString("MeCasing")) : null;
        data = null;
        claimed = false;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        var tag = new CompoundTag();
        if (multiblockCasing != null) tag.putString("MeCasing", multiblockCasing.toString());
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection,
            net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider r) {
        var previous = multiblockCasing;
        multiblockCasing = tag.contains("MeCasing", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("MeCasing")) : null;
        if (!Objects.equals(previous, multiblockCasing)) {
            requestModelDataUpdate();
            if (level != null)
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    public IItemHandler items() {
        return new dev.oriontech.neoforge.itempipe.StockCount() {
            @Override public long storedCount(int slot) {
                var d=data();
                return d==null||slot<0||slot>=MeBuffer.TYPES ? 0 : d.main.amount(slot);
            }
            public int getSlots() {
                return MeBuffer.TYPES;
            }

            public int getSlotLimit(int slot) {
                return MeBuffer.ITEM_LIMIT;
            }

            public ItemStack getStackInSlot(int slot) {
                var d = data();
                if (slot < 0 || slot >= MeBuffer.TYPES || d == null) return ItemStack.EMPTY;
                var key = d.main.key(slot);
                return key == null ? ItemStack.EMPTY : key.item().copyWithCount((int) Math.min(d.main.amount(slot), key.item().getMaxStackSize()));
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                if (slot < 0 || slot >= MeBuffer.TYPES || stack.isEmpty() || kind().fluid() || kind() == MeHatches.Kind.PATTERN)
                    return false;
                var key = MeKey.of(stack);
                if (!safe(key)) return false;
                long queued = insertItemBuffer(slot, key, stack.getCount(), true);
                return queued + networkInsert(key, stack.getCount() - queued, true) > 0;
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (slot < 0 || slot >= MeBuffer.TYPES || stack.isEmpty() || kind().fluid() || kind() == MeHatches.Kind.PATTERN)
                    return stack;
                var key = MeKey.of(stack);
                if (!safe(key)) return stack;
                long queued = insertItemBuffer(slot, key, stack.getCount(), simulate);
                long remainder = stack.getCount() - queued;
                long sent = networkInsert(key, remainder, simulate);
                if (!simulate && (queued > 0 || sent > 0)) changed();
                return stack.copyWithCount((int) (remainder - sent));
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot < 0 || slot >= MeBuffer.TYPES || amount <= 0 || data() == null || kind() != MeHatches.Kind.ITEM_INPUT && kind() != MeHatches.Kind.ITEM_OUTPUT)
                    return ItemStack.EMPTY;
                var key = data.main.key(slot);
                if (key == null || key.isFluid()) return ItemStack.EMPTY;
                int n = (int) data.main.extract(slot, Math.min(amount, key.item().getMaxStackSize()), simulate);
                if (!simulate && n > 0) changed();
                return key.item().copyWithCount(n);
            }
        };
    }

    public IFluidHandler fluids() {
        return new dev.oriontech.neoforge.pipe.IndexedFluidInput() {
            @Override public int fillTank(int slot,FluidStack fluid,FluidAction action) {
                if(slot<0||!isFluidValid(slot,fluid)||configuredSlot(MeKey.of(fluid))!=slot)return 0;
                return fill(fluid,action);
            }

            public int getTanks() {
                return MeBuffer.TYPES;
            }

            public int getTankCapacity(int slot) {
                return kind().fluidCapacity();
            }

            public FluidStack getFluidInTank(int slot) {
                if (slot < 0 || slot >= MeBuffer.TYPES || data() == null) return FluidStack.EMPTY;
                int index = slot + MeBuffer.TYPES;
                var key = data.main.key(index);
                return key == null ? FluidStack.EMPTY : key.fluid().copyWithAmount((int) data.main.amount(index));
            }

            public boolean isFluidValid(int slot, FluidStack fluid) {
                if (slot < 0 || slot >= MeBuffer.TYPES || fluid.isEmpty() || !kind().fluid()) return false;
                var key = MeKey.of(fluid);
                if (!safe(key)) return false;
                long queued = insertFluidBuffer(key, fluid.getAmount(), true);
                return queued + networkInsert(key, fluid.getAmount() - queued, true) > 0;
            }

            public int fill(FluidStack fluid, FluidAction action) {
                if (fluid.isEmpty() || !kind().fluid() || data() == null) return 0;
                var key = MeKey.of(fluid);
                if (!safe(key)) return 0;
                boolean simulate = !action.execute();
                long queued = insertFluidBuffer(key, fluid.getAmount(), simulate);
                long remainder = fluid.getAmount() - queued;
                long sent = networkInsert(key, remainder, simulate);
                int accepted = (int) (queued + sent);
                if (action.execute() && accepted > 0) changed();
                return accepted;
            }

            public FluidStack drain(FluidStack fluid, FluidAction action) {
                if (kind() != MeHatches.Kind.FLUID_INPUT || data() == null || fluid.isEmpty()) return FluidStack.EMPTY;
                var key = MeKey.of(fluid);
                if (key == null) return FluidStack.EMPTY;
                long n = data.main.extractKey(key, fluid.getAmount(), !action.execute());
                if (action.execute() && n > 0) changed();
                return fluid.copyWithAmount((int) n);
            }

            public FluidStack drain(int amount, FluidAction action) {
                if (amount <= 0) return FluidStack.EMPTY;
                for (int i = 0; i < MeBuffer.TYPES; i++) {
                    var f = getFluidInTank(i);
                    if (!f.isEmpty()) return drain(f.copyWithAmount(Math.min(amount, f.getAmount())), action);
                }
                return FluidStack.EMPTY;
            }
        };
    }
}
