package dev.oriontech.neoforge.drone;

import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.voltage.NFVoltageTier;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.oriontech.neoforge.registry.ModDronePort;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import dev.oriontech.neoforge.substation.block.SubstationBatteryBlock;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

public final class ConfigurationHatch extends BaseEntityBlock {
    public ConfigurationHatch(Properties properties){
        super(properties.isRedstoneConductor((s,l,p)->false));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
    }
    @Override protected MapCodec<ConfigurationHatch> codec(){return simpleCodec(ConfigurationHatch::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        return defaultBlockState().setValue(FACING,ctx.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return s.rotate(m.getRotation(s.getValue(FACING)));}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Entity(p,s);}
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Entity hatch) {
            Containers.dropContents(level, pos, hatch.upgrade);
            hatch.batteryChanged();
        }
        super.onRemove(state, level, pos, next, moving);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof Entity hatch)
            DroneMenu.open(server, hatch);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart {
        public final DispatchRules rules = new DispatchRules();
        final SimpleContainer upgrade = new SimpleContainer(1);
        private BlockPos controller;

        void bind(BlockPos pos) {
            if (pos.equals(controller)) return;
            controller = pos.immutable();
            setChanged();
        }

        boolean locked() {
            if (controller == null || !(level instanceof ServerLevel server)) return false;
            if (!server.hasChunkAt(controller)) return true;
            var port = DronePort.find(server, controller);
            return port != null && port.away();
        }

        void batteryChanged() {
            setChanged();
            if (controller == null || !(level instanceof ServerLevel server)) return;
            var port = DronePort.find(server, controller);
            if (port != null) port.resize(this);
        }

        static boolean battery(ItemStack stack) {
            return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof SubstationBatteryBlock;
        }

        public long capacity() {
            var stack = upgrade.getItem(0);
            if (!battery(stack)) return 0;
            var block = (SubstationBatteryBlock)((BlockItem)stack.getItem()).getBlock();
            return block.capacity() > Long.MAX_VALUE / stack.getCount() ? Long.MAX_VALUE : block.capacity() * stack.getCount();
        }

        public Entity(BlockPos pos, BlockState state) { super(ModDronePort.HATCH_ENTITY.get(), pos, state); }
        @Override public PartRole role() { return PartRole.CONFIGURATION; }
        @Override public NFVoltageTier tier() { return NFVoltageTier.EV; }
        @Override public BlockPos partPos() { return worldPosition; }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("Dispatch", rules.save());
            if (!upgrade.isEmpty()) tag.put("Upgrade", upgrade.getItem(0).save(registries));
            if (controller != null) tag.putLong("DroneController", controller.asLong());
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            if (tag.contains("Dispatch")) rules.load(tag.getCompound("Dispatch"));
            controller = tag.contains("DroneController") ? BlockPos.of(tag.getLong("DroneController")) : null;
            var stack = ItemStack.parseOptional(registries, tag.getCompound("Upgrade"));
            upgrade.setItem(0, battery(stack) ? stack.copyWithCount(Math.min(64, stack.getCount())) : ItemStack.EMPTY);
        }
    }
}
