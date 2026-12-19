package dev.oriontech.neoforge.substation.block.entity;

import dev.gridengineering.battery.CoolantDefinitions;
import dev.gridengineering.battery.CoolantDefinition;
import dev.oriontech.neoforge.substation.Substation;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Small coolant tank exposed through NeoForge's fluid capability.
 */
public final class SubstationCoolantPortBlockEntity extends BlockEntity {
    private static final String FLUID_TAG = "Fluid";
    private static final String AMOUNT_TAG = "Amount";
    private static final String CHEMICAL_TAG = "Chemical";
    private static final String CHEMICAL_AMOUNT_TAG = "ChemicalAmount";
    private static final int CAPACITY = 4_000;
    private static final long CHEMICAL_CAPACITY = 4_000L;

    private FluidStack fluid = FluidStack.EMPTY;
    private ResourceLocation chemicalId;
    private long chemicalAmount;
    private final IFluidHandler fluidHandler = new CoolantTank();

    public SubstationCoolantPortBlockEntity(BlockPos pos, BlockState state) {
        super(state.is(Substation.CHEMICAL_COOLANT_PORT.get())
                ? Substation.CHEMICAL_COOLANT_PORT_BLOCK_ENTITY.get()
                : Substation.FLUID_COOLANT_PORT_BLOCK_ENTITY.get(), pos, state);
    }

    public IFluidHandler getFluidHandler() {
        return this.fluidHandler;
    }

    public boolean acceptsFluid() {
        return this.getBlockState().is(Substation.FLUID_COOLANT_PORT.get());
    }

    public boolean acceptsChemical() {
        return this.getBlockState().is(Substation.CHEMICAL_COOLANT_PORT.get());
    }

    public FluidStack storedFluid() {
        return this.acceptsFluid() ? this.fluid.copy() : FluidStack.EMPTY;
    }

    public ResourceLocation storedChemicalId() {
        return this.acceptsChemical() && this.hasStoredChemical() ? this.chemicalId : null;
    }

    public long storedChemicalAmount() {
        return this.acceptsChemical() && this.hasStoredChemical() ? this.chemicalAmount : 0L;
    }

    public long chemicalCapacity() {
        return CHEMICAL_CAPACITY;
    }

    public boolean hasStoredChemical() {
        return this.chemicalId != null && this.chemicalAmount > 0L;
    }

    public Optional<CoolantDefinition> storedChemicalDefinition() {
        return this.acceptsChemical() && this.hasStoredChemical()
                ? CoolantDefinitions.getChemical(this.chemicalId)
                : Optional.empty();
    }

    public boolean canAcceptChemical(ResourceLocation chemicalId) {
        return chemicalId != null
                && this.acceptsChemical()
                && this.fluid.isEmpty()
                && (!this.hasStoredChemical() || this.chemicalId.equals(chemicalId))
                && CoolantDefinitions.getChemical(chemicalId).isPresent();
    }

    public long fillChemical(ResourceLocation chemicalId, long amount, boolean execute) {
        if (amount <= 0L || !this.canAcceptChemical(chemicalId)) {
            return 0L;
        }

        long space = CHEMICAL_CAPACITY - this.storedChemicalAmount();
        long filled = Math.min(space, amount);
        if (filled <= 0L) {
            return 0L;
        }

        if (execute) {
            this.chemicalId = chemicalId;
            this.chemicalAmount = Math.addExact(this.storedChemicalAmount(), filled);
            this.setChanged();
        }
        return filled;
    }

    public long drainChemical(ResourceLocation chemicalId, long amount, boolean execute) {
        if (amount <= 0L
                || !this.hasStoredChemical()
                || !this.chemicalId.equals(chemicalId)
                || this.chemicalAmount < amount) {
            return 0L;
        }

        long drained = Math.min(amount, this.chemicalAmount);
        if (execute) {
            this.chemicalAmount -= drained;
            if (this.chemicalAmount <= 0L) {
                this.chemicalId = null;
                this.chemicalAmount = 0L;
            }
            this.setChanged();
        }
        return drained;
    }

    public boolean drainCoolant(Fluid fluid, int amount, boolean execute) {
        if (!this.acceptsFluid()
                || amount <= 0
                || this.fluid.isEmpty()
                || !this.fluid.is(fluid)
                || this.fluid.getAmount() < amount) {
            return false;
        }
        if (execute) {
            this.fluid.shrink(amount);
            if (this.fluid.getAmount() <= 0) {
                this.fluid = FluidStack.EMPTY;
            }
            this.setChanged();
        }
        return true;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.fluid = FluidStack.EMPTY;
        this.chemicalId = null;
        this.chemicalAmount = 0L;

        if (tag.contains(FLUID_TAG) && tag.contains(AMOUNT_TAG)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(FLUID_TAG));
            if (id != null) {
                Fluid loadedFluid = BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
                int amount = Math.max(0, Math.min(CAPACITY, tag.getInt(AMOUNT_TAG)));
                if (loadedFluid != Fluids.EMPTY && amount > 0) {
                    this.fluid = new FluidStack(loadedFluid, amount);
                }
            }
        }

        if (this.fluid.isEmpty() && tag.contains(CHEMICAL_TAG) && tag.contains(CHEMICAL_AMOUNT_TAG)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(CHEMICAL_TAG));
            long amount = Math.max(0L, Math.min(CHEMICAL_CAPACITY, tag.getLong(CHEMICAL_AMOUNT_TAG)));
            if (id != null && amount > 0L) {
                this.chemicalId = id;
                this.chemicalAmount = amount;
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.fluid.isEmpty()) {
            tag.putString(FLUID_TAG, BuiltInRegistries.FLUID.getKey(this.fluid.getFluid()).toString());
            tag.putInt(AMOUNT_TAG, this.fluid.getAmount());
        }
        if (this.hasStoredChemical()) {
            tag.putString(CHEMICAL_TAG, this.chemicalId.toString());
            tag.putLong(CHEMICAL_AMOUNT_TAG, this.chemicalAmount);
        }
    }

    private final class CoolantTank implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? SubstationCoolantPortBlockEntity.this.fluid.copy() : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? CAPACITY : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0
                    && SubstationCoolantPortBlockEntity.this.acceptsFluid()
                    && !stack.isEmpty()
                    && !SubstationCoolantPortBlockEntity.this.hasStoredChemical()
                    && CoolantDefinitions.get(stack.getFluid()).isPresent();
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !this.isFluidValid(0, resource)) {
                return 0;
            }

            FluidStack stored = SubstationCoolantPortBlockEntity.this.fluid;
            if (!stored.isEmpty() && !stored.is(resource.getFluid())) {
                return 0;
            }

            int space = CAPACITY - (stored.isEmpty() ? 0 : stored.getAmount());
            int filled = Math.min(space, resource.getAmount());
            if (filled <= 0) {
                return 0;
            }

            if (action.execute()) {
                if (stored.isEmpty()) {
                    SubstationCoolantPortBlockEntity.this.fluid = resource.copyWithAmount(filled);
                } else {
                    stored.grow(filled);
                }
                SubstationCoolantPortBlockEntity.this.setChanged();
            }
            return filled;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidStack stored = SubstationCoolantPortBlockEntity.this.fluid;
            if (resource.isEmpty() || stored.isEmpty() || !stored.is(resource.getFluid())) {
                return FluidStack.EMPTY;
            }
            return this.drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            FluidStack stored = SubstationCoolantPortBlockEntity.this.fluid;
            if (maxDrain <= 0 || stored.isEmpty()) {
                return FluidStack.EMPTY;
            }

            int drained = Math.min(maxDrain, stored.getAmount());
            FluidStack result = stored.copyWithAmount(drained);
            if (action.execute()) {
                stored.shrink(drained);
                if (stored.getAmount() <= 0) {
                    SubstationCoolantPortBlockEntity.this.fluid = FluidStack.EMPTY;
                }
                SubstationCoolantPortBlockEntity.this.setChanged();
            }
            return result;
        }
    }
}
