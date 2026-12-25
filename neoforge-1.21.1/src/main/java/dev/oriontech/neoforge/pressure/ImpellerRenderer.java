package dev.oriontech.neoforge.pressure;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.client.CasingCamouflageModel;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.*;

/** The real blocks retain their hitboxes and drops. Only the chunk mesh is replaced while assembled. */
public final class ImpellerRenderer implements BlockEntityRenderer<ApiMachineControllerBlockEntity> {
    private static final Map<BlockPos,BlockPos> ROTORS=new ConcurrentHashMap<>();
    private static final Map<ApiMachineControllerBlockEntity,Assembly> ASSEMBLIES=new WeakHashMap<>();
    private static final ModelProperty<Boolean> HIDDEN=new ModelProperty<>();
    private final net.minecraft.client.renderer.block.BlockRenderDispatcher dispatcher;

    public ImpellerRenderer(BlockEntityRendererProvider.Context context) { dispatcher=context.getBlockRenderDispatcher(); }

    public static final class Model extends BakedModelWrapper<BakedModel> {
        public Model(BakedModel model) { super(model); }
        @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data) {
            if (!(level instanceof CasingCamouflageModel.Preview) && ROTORS.containsKey(pos))
                return data.derive().with(HIDDEN,true).build();
            return super.getModelData(level,pos,state,data);
        }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type) {
            return data.has(HIDDEN)?List.of():super.getQuads(state,side,random,data,type);
        }
    }

    private static final class Assembly {
        final Direction axis;
        final List<BlockPos> parts=new ArrayList<>(17);
        double last, speed, phase;
        Assembly(BlockPos origin,Direction axis,double now) {
            this.axis=axis;
            last=now;
            for (int z=2;z<=6;z++) {
                var center=origin.relative(axis,z);
                parts.add(center);
                if (z%2==0) {
                    parts.add(center.above());
                    parts.add(center.below());
                    parts.add(center.relative(axis.getClockWise()));
                    parts.add(center.relative(axis.getCounterClockWise()));
                }
            }
        }

        float angle(double now,boolean running) {
            double dt=Math.max(0,now-last);
            last=now;
            double next=Math.clamp(speed+dt/(running?200.0:-100.0),0.0,1.0);
            // Integrate smoothstep exactly, including the constant-speed part of a long frame.
            double ticks=(integral(next)-integral(speed))*(running?200:-100);
            if (running && next==1) ticks+=Math.max(0,dt-(1-speed)*200);
            speed=next;
            phase=(phase+ticks*16/20)%1;
            return (float)(phase*360);
        }
        private static double integral(double x) { return x*x*x*(1-0.5*x); }
    }

    // Account for state changes between visible frames, including time spent outside the frustum.
    public static void transition(ApiMachineControllerBlockEntity owner,boolean wasRunning) {
        var assembly=ASSEMBLIES.get(owner);
        if (assembly!=null) assembly.angle(owner.getLevel().getGameTime(),wasRunning);
    }

    public static void update(ApiMachineControllerBlockEntity owner,boolean formed) {
        var origin=owner.getBlockPos();
        var axis=formed?owner.getBlockState().getValue(MachineControllerBlock.FACING).getOpposite():null;
        var old=ASSEMBLIES.get(owner);
        if (old!=null && formed && old.axis==axis) return;
        if (old!=null) {
            ASSEMBLIES.remove(owner);
            for (var pos:old.parts) if (ROTORS.remove(pos,origin)) dirty(pos);
        }
        if (formed) {
            var rotor=new Assembly(origin,axis,owner.getLevel().getGameTime());
            ASSEMBLIES.put(owner,rotor);
            for (var pos:rotor.parts) {
                ROTORS.put(pos,origin);
                dirty(pos);
            }
        }
    }
    private static void dirty(BlockPos pos) {
        if (Minecraft.getInstance().level==null) return;
        Minecraft.getInstance().levelRenderer.setSectionDirty(pos.getX()>>4,pos.getY()>>4,pos.getZ()>>4);
    }
    @Override public AABB getRenderBoundingBox(ApiMachineControllerBlockEntity owner) {
        return new AABB(owner.getBlockPos()).inflate(7);
    }
    @Override public void render(ApiMachineControllerBlockEntity owner,float partial,PoseStack pose,
            MultiBufferSource buffers,int light,int overlay) {
        var rotor=ASSEMBLIES.get(owner);
        if (rotor==null || !owner.isFormed()) return;
        var level=owner.getLevel();
        float angle=rotor.angle((double)level.getGameTime()+partial,owner.getBlockState().getValue(MachineControllerBlock.ACTIVE));
        var origin=owner.getBlockPos();
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose((rotor.axis.getAxis()==Direction.Axis.X?Axis.XP:Axis.ZP)
                .rotationDegrees(angle*rotor.axis.getAxisDirection().getStep()));
        for (var pos:rotor.parts) {
            var state=level.getBlockState(pos);
            if (!(dispatcher.getBlockModel(state) instanceof Model)) continue;
            pose.pushPose();
            pose.translate(pos.getX()-origin.getX()-.5,pos.getY()-origin.getY()-.5,pos.getZ()-origin.getZ()-.5);
            dispatcher.renderSingleBlock(state,pose,buffers,LevelRenderer.getLightColor(level,pos),overlay,ModelData.EMPTY,null);
            pose.popPose();
        }
        pose.popPose();
    }
}
