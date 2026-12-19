package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import java.util.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.*;
import org.jetbrains.annotations.Nullable;

/** Six shared baked face quads, emitted only while rebuilding the machine's chunk mesh. */
public final class MachineModuleModel extends BakedModelWrapper<BakedModel> {
    public static final ModelResourceLocation MODEL=ModelResourceLocation.standalone(ResourceLocation.parse("orionstech:block/me_module_faces"));
    private static final ModelProperty<Integer> FACES=new ModelProperty<>();
    public static final ModelResourceLocation REDSTONE=ModelResourceLocation.standalone(ResourceLocation.parse("orionstech:block/redstone_module_faces"));
    private final BakedModel overlay,redstone;
    public MachineModuleModel(BakedModel base,BakedModel overlay,BakedModel redstone){super(base);this.overlay=overlay;this.redstone=redstone;}
    @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data){
        var base=super.getModelData(level,pos,state,data);
        var host=level.getBlockEntity(pos);
        if(!(host instanceof dev.oriontech.neoforge.redstone.ControlHost ports))return base;
        var module=host instanceof SingleMachineBlockEntity machine?machine.module():null;
        int mask=0;
        for(var side:Direction.values()){
            if(module!=null && module.attached(side))mask|=1<<side.ordinal();
            if(ports.control(side)!=null)mask|=1<<(side.ordinal()+6);
        }
        return mask==0?base:base.derive().with(FACES,mask).build();
    }
    @Override public List<BakedQuad> getQuads(@Nullable BlockState state,@Nullable Direction side,RandomSource random,ModelData data,@Nullable RenderType layer){
        var base=super.getQuads(state,side,random,data,layer);
        var mask=data.get(FACES);
        if(mask==null || side==null || (mask&(65<<side.ordinal()))==0 || layer!=null && layer!=RenderType.cutout())return base;
        var result=new ArrayList<>(base);
        var face=(mask&(1<<side.ordinal()))!=0?overlay:redstone;
        result.addAll(face.getQuads(null,side,random));
        return result;
    }
    @Override public net.neoforged.neoforge.client.ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data){
        var base=super.getRenderTypes(state,random,data);
        return data.has(FACES)?net.neoforged.neoforge.client.ChunkRenderTypeSet.union(base,net.neoforged.neoforge.client.ChunkRenderTypeSet.of(RenderType.cutout())):base;
    }
}
