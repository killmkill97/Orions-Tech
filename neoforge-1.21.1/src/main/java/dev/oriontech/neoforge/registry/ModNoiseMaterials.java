package dev.oriontech.neoforge.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.neoforged.neoforge.registries.*;

/** 레시피 없는 특수 재료 프로토타입. 일반 저장 블록 자동 조합 목록에 넣지 않는다. */
public final class ModNoiseMaterials {
    public static final DeferredBlock<NoiseBlock> BLOCK=ModBlocks.BLOCKS.register("magmatter_block",()->new NoiseBlock(BlockBehaviour.Properties.of().strength(3,6).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> ITEM=ModItems.ITEMS.register("magmatter_block",()->new BlockItem(BLOCK.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<NoiseBlockEntity>> ENTITY=ModBlocks.BLOCK_ENTITIES.register("noise_material",()->BlockEntityType.Builder.of(NoiseBlockEntity::new,BLOCK.get(),ModFrames.MAGMATTER.block().get()).build(null));
    public static final class NoiseBlock extends BaseEntityBlock {
        public NoiseBlock(Properties properties){super(properties.emissiveRendering((state,level,pos)->true));}
        @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(NoiseBlock::new);}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new NoiseBlockEntity(pos,state);}
        @Override public RenderShape getRenderShape(BlockState state){return RenderShape.ENTITYBLOCK_ANIMATED;}
    }
    public static final class NoiseFrameBlock extends dev.oriontech.neoforge.block.MetalFrameBlock implements EntityBlock {
        public NoiseFrameBlock(Properties properties){super(properties.emissiveRendering((state,level,pos)->true));}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new NoiseBlockEntity(pos,state);}
        @Override public RenderShape getRenderShape(BlockState state){return RenderShape.ENTITYBLOCK_ANIMATED;}
    }
    /** 저장/서버 틱/네트워크 데이터가 없는 가벼운 렌더 앵커. */
    public static final class NoiseBlockEntity extends BlockEntity {
        public NoiseBlockEntity(BlockPos pos,BlockState state){super(ENTITY.get(),pos,state);}
    }
    public static void initialize(){}
    private ModNoiseMaterials(){}
}
