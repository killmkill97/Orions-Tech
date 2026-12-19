package dev.oriontech.neoforge.voidfluidstorage;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import java.util.*;

public final class VoidFluidStorage {
    public static final DeferredBlock<StorageBlock> BLOCK=ModBlocks.BLOCKS.register("void_bubble_fluid_storage",()->new StorageBlock(Block.Properties.of().strength(4,12).noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.BLOCK)));
    public static final DeferredItem<BlockItem> ITEM=ModItems.ITEMS.register("void_bubble_fluid_storage",()->new StorageItem(BLOCK.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Entity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("void_bubble_fluid_storage",()->BlockEntityType.Builder.of(Entity::new,BLOCK.get()).build(null));
    public static void initialize(IEventBus bus){bus.addListener(VoidFluidStorage::capabilities);bus.addListener(FluidStoragePackets::register);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(VoidFluidStorage::interact);}
    private static void capabilities(RegisterCapabilitiesEvent event){event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,ENTITY.get(),(be,side)->be.handler);FluidStorageAe2.register(event);}
    public static UUID itemId(ItemStack stack){var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();return tag.hasUUID("StorageId")?tag.getUUID("StorageId"):null;}
    public static ItemStack item(UUID id){var stack=new ItemStack(ITEM.get());if(id!=null){var tag=new CompoundTag();tag.putUUID("StorageId",id);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));}return stack;}
    public static void interact(PlayerInteractEvent.RightClickBlock event){
        if(!(event.getLevel().getBlockEntity(event.getPos()) instanceof Entity be))return;
        if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
        event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
        if(event.getEntity() instanceof ServerPlayer player){
            if(be.inventory()==null){player.displayClientMessage(Component.translatable("message.orionstech.storage.duplicate"),true);return;}
            if(!dev.oriontech.neoforge.voidstorage.StorageWireSafety.canCarry(player,ItemStack.EMPTY)){player.displayClientMessage(Component.translatable("message.orionstech.storage.unsafe_inventory"),false);return;}
            UUID session=UUID.randomUUID();
            player.openMenu(new SimpleMenuProvider((id,inv,p)->{var menu=new VoidFluidStorageMenu(id,inv,be.getBlockPos(),session);menu.viewer(player);return menu;},Component.translatable("block.orionstech.void_bubble_fluid_storage")),b->{b.writeBlockPos(be.getBlockPos());b.writeUUID(session);});
        }
    }
    public static final class StorageItem extends BlockItem {
        @Override public int getMaxStackSize(ItemStack stack){
            return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains("StorageId")?1:super.getMaxStackSize(stack);
        }
        StorageItem(Block block,Properties props){super(block,props);}
        @Override public InteractionResult place(BlockPlaceContext context){
            var id=itemId(context.getItemInHand());
            if(context.getLevel() instanceof ServerLevel level&&id!=null&&!VoidFluidStorageData.Anchors.get(level).available(id,level.dimension().location().toString(),context.getClickedPos())){
                if(context.getPlayer()!=null)context.getPlayer().displayClientMessage(Component.translatable("message.orionstech.storage.duplicate"),true);return InteractionResult.FAIL;
            }
            return super.place(context);
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flags){lines.add(Component.translatable("tooltip.orionstech.fluid_storage.lore1"));lines.add(Component.translatable("tooltip.orionstech.fluid_storage.lore2"));lines.add(Component.translatable("tooltip.orionstech.fluid_storage.capacity"));var id=itemId(stack);if(id!=null)lines.add(Component.literal(id.toString()).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));}
    }
    public static final class StorageBlock extends BaseEntityBlock {
        StorageBlock(Properties props){super(props);}
        @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(StorageBlock::new);}
        @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Entity(pos,state);}
        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity player,ItemStack stack){if(level.getBlockEntity(pos) instanceof Entity be)be.bind(itemId(stack));}
        @Override public List<ItemStack> getDrops(BlockState state,LootParams.Builder params){var be=params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);return List.of(item(be instanceof Entity e?e.id:null));}
        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean piston){
            if(!state.is(replacement.getBlock())&&level instanceof ServerLevel server&&level.getBlockEntity(pos) instanceof Entity be&&be.id!=null)VoidFluidStorageData.Anchors.get(server).release(be.id,level.dimension().location().toString(),pos);
            super.onRemove(state,level,pos,replacement,piston);
        }
    }
    public static final class Entity extends BlockEntity {
        private static final Set<Entity> CLIENT=Collections.newSetFromMap(new WeakHashMap<>());
        public static Set<Entity> clientInstances(){return Collections.unmodifiableSet(CLIENT);}
        private UUID id;private boolean claimed;
        private VoidFluidInventory cached;
        public final VoidFluidHandler handler=new VoidFluidHandler(this::inventory);
        public Entity(BlockPos pos,BlockState state){super(ENTITY.get(),pos,state);}
        public UUID id(){return id;}
        public void bind(UUID requested){
            if(!(level instanceof ServerLevel server))return;
            // onLoad may precede setPlacedBy. Release only our temporary allocation.
            if(id!=null&&claimed)VoidFluidStorageData.Anchors.get(server).release(id,level.dimension().location().toString(),worldPosition);
            id=requested==null?UUID.randomUUID():requested;cached=null;
            claimed=VoidFluidStorageData.Anchors.get(server).claim(id,level.dimension().location().toString(),worldPosition);setChanged();
        }
        public VoidFluidInventory inventory(){
            if(!(level instanceof ServerLevel server)||isRemoved()||!claimed||id==null)return null;
            if(cached==null)cached=VoidFluidStorageData.get(server,id).inventory;return cached;
        }
        @Override public void onLoad(){super.onLoad();if(level!=null&&level.isClientSide)CLIENT.add(this);else if(level instanceof ServerLevel server){if(id==null)id=UUID.randomUUID();claimed=VoidFluidStorageData.Anchors.get(server).claim(id,level.dimension().location().toString(),worldPosition);setChanged();}}
        @Override public void setRemoved(){CLIENT.remove(this);cached=null;super.setRemoved();}
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.saveAdditional(tag,lookup);if(id!=null)tag.putUUID("StorageId",id);}
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.loadAdditional(tag,lookup);id=tag.hasUUID("StorageId")?tag.getUUID("StorageId"):null;claimed=false;cached=null;}
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return new CompoundTag();}
    }
}

