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
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof Entity hatch)
            DroneMenu.open(server, hatch);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart {
        public final DispatchRules rules = new DispatchRules();

        public Entity(BlockPos pos, BlockState state) { super(ModDronePort.HATCH_ENTITY.get(), pos, state); }
        @Override public PartRole role() { return PartRole.CONFIGURATION; }
        @Override public NFVoltageTier tier() { return NFVoltageTier.EV; }
        @Override public BlockPos partPos() { return worldPosition; }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("Dispatch", rules.save());
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            if (tag.contains("Dispatch")) rules.load(tag.getCompound("Dispatch"));
        }
    }
}
