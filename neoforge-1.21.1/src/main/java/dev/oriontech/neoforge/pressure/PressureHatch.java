package dev.oriontech.neoforge.pressure;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.kmutliblock.multiblock.*;
import dev.kmutliblock.voltage.NFVoltageTier;
import dev.oriontech.neoforge.machine.MachineDestruction;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;

public final class PressureHatch extends DirectionalBlock implements EntityBlock {
    private final MapCodec<PressureHatch> codec;
    public final NFVoltageTier tier;
    public final PartRole role;
    public final int rating;

    public PressureHatch(Properties properties,NFVoltageTier tier,PartRole role,int rating) {
        super(properties);
        this.tier=tier;
        this.role=role;
        this.rating=rating;
        codec=simpleCodec(p->new PressureHatch(p,tier,role,rating));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
    }
    @Override protected MapCodec<PressureHatch> codec() { return codec; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING,ctx.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state,Rotation r) { return state.setValue(FACING,r.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state,Mirror m) { return state.rotate(m.getRotation(state.getValue(FACING))); }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Entity(pos,state); }
    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.orionstech.pressure.rating",rating).withStyle(ChatFormatting.GRAY));
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Entity hatch) player.openMenu(hatch);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart,MenuProvider {
        private int pressure;
        public Entity(BlockPos pos,BlockState state) { super(Pressure.ENTITY.get(),pos,state); }
        private PressureHatch hatch() { return (PressureHatch)getBlockState().getBlock(); }
        @Override public PartRole role() { return hatch().role; }
        @Override public NFVoltageTier tier() { return hatch().tier; }
        @Override public BlockPos partPos() { return worldPosition; }
        public int rating() { return hatch().rating; }
        public int stored() { return pressure; }

        /** Machine side only. The pipe network is bidirectional for both roles. */
        public boolean consume(int amount,boolean simulate) {
            if (!(level instanceof ServerLevel server) || isRemoved() || role()!=PartRole.PRESSURE_INPUT
                    || amount<=0 || pressure<amount) return false;
            if (!simulate) {
                commit(pressure-amount);
                PressureNetworks.wake(server,worldPosition);
            }
            return true;
        }
        public void produce(int amount) {
            if (!(level instanceof ServerLevel server) || isRemoved() || role()!=PartRole.PRESSURE_OUTPUT || amount<=0) return;
            commit((int)Math.min((long)pressure+amount,rating()+1L));
            checkRating();
            if (!isRemoved()) PressureNetworks.wake(server,worldPosition);
        }
        void commit(int value) {
            if (value==pressure) return;
            pressure=value;
            setChanged();
        }
        void checkRating() {
            if (!isRemoved() && pressure>rating()) MachineDestruction.destroy(this);
        }
        @Override public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel server) PressureNetworks.hatchChanged(server,worldPosition);
        }
        @Override public void setRemoved() {
            if (level instanceof ServerLevel server) PressureNetworks.changed(server,worldPosition);
            super.setRemoved();
        }
        @Override public void setBlockState(BlockState state) {
            boolean rotated=state.is(getBlockState().getBlock()) && state!=getBlockState();
            super.setBlockState(state);
            if (rotated && level instanceof ServerLevel server) PressureNetworks.hatchChanged(server,worldPosition);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            pressure=Math.clamp(tag.getInt("PressureMilliPu"),0,rating());
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putInt("PressureMilliPu",pressure);
        }
        @Override public Component getDisplayName() { return hatch().getName(); }
        @Override public AbstractContainerMenu createMenu(int id,Inventory inventory,Player player) {
            return new PressureMenu(id,this);
        }
    }
}
