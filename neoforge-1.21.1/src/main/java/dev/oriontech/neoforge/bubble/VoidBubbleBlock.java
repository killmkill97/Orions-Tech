package dev.oriontech.neoforge.bubble;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import java.util.*;

public final class VoidBubbleBlock extends BaseEntityBlock {
    public static final MapCodec<VoidBubbleBlock> CODEC=simpleCodec(VoidBubbleBlock::new);
    public VoidBubbleBlock(Properties properties) {super(properties);}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.INVISIBLE;}
    // Keep the normal outline shape so the invisible entrance remains targetable, but never collide with it.
    @Override public int getLightBlock(BlockState state,BlockGetter level,BlockPos pos){return 0;}
    @Override public boolean propagatesSkylightDown(BlockState state,BlockGetter level,BlockPos pos){return true;}
    @Override public float getShadeBrightness(BlockState state,BlockGetter level,BlockPos pos){return 1.0F;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new VoidBubbleBlockEntity(pos,state);}
    public static UUID itemId(ItemStack stack) {
        CompoundTag t=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return t.hasUUID("BubbleId")?t.getUUID("BubbleId"):null;
    }
    private static void putId(ItemStack stack,UUID id) {
        if(id==null)return;
        CompoundTag t=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        t.putUUID("BubbleId",id);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(t));
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        super.setPlacedBy(level,pos,state,placer,stack);
        if(level.dimension().equals(BubbleRuntime.DIMENSION))return;
        if(level instanceof ServerLevel server&&level.getBlockEntity(pos) instanceof VoidBubbleBlockEntity bubble) {
            try {var entry=BubbleSavedData.get(server).bind(itemId(stack),level.dimension().location(),pos);bubble.bind(entry.id);}
            catch(IllegalArgumentException full) {
                if(placer instanceof net.minecraft.server.level.ServerPlayer player)
                    player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.orionstech.bubble.limit"));
            }
        }
    }
    @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder loot) {
        List<ItemStack> drops=super.getDrops(state,loot);
        if(loot.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof VoidBubbleBlockEntity bubble)
            for(ItemStack stack:drops)if(stack.is(asItem()))putId(stack,bubble.id());
        return drops;
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moved) {
        if(!state.is(next.getBlock())&&level instanceof ServerLevel server
                &&level.getBlockEntity(pos) instanceof VoidBubbleBlockEntity bubble&&bubble.id()!=null)
            BubbleSavedData.get(server).unbind(bubble.id(),level.dimension().location(),pos);
        super.onRemove(state,level,pos,next,moved);
    }
}
