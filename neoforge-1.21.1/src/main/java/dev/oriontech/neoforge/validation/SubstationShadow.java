package dev.oriontech.neoforge.validation;

import dev.oriontech.neoforge.substation.Substation;
import dev.oriontech.neoforge.substation.SubstationStructure;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.substation.block.SubstationBatteryBlock;
import dev.oriontech.neoforge.substation.block.SubstationControllerBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.UUID;

/** Read-only candidate for comparisons against SubstationStructure.scan in an isolated loaded world. */
public final class SubstationShadow {
    private SubstationShadow() {}
    public static final boolean ENABLED=!ShadowValidation.DISABLED && Boolean.getBoolean("orionstech.validation.shadowSubstations");
    private static final PowerTier[] TIERS=PowerTier.values();
    public record Outcome(ShadowValidation.State state,int size,long batteries,long fuses,long inputs,long outputs,long capacity) {}
    public static final class Station implements AutoCloseable {
        private final ShadowValidation.Handle[] edges=new ShadowValidation.Handle[4],cubes=new ShadowValidation.Handle[4];
        private ShadowValidation.Handle root;
        private final Direction facing;
        private final BlockPos anchor;
        private boolean changed=true;
        private long differences;
        public long differences() { return differences; }
        private SubstationStructure.Result compared;
        public Station(ServerLevel level,BlockPos anchor,Direction facing) {
            this.facing=facing;
            this.anchor=anchor.immutable();
            UUID id=UUID.randomUUID();
            try {
                for(int i=0;i<4;i++) {
                    int size=5+i*2;
                    if(anchor.getY()+size>level.getMaxBuildHeight()) break;
                    BlockPos edge=SubstationStructure.sizeMarker(BlockPos.ZERO,facing,size);
                    var cell=Shapes.box(new Bounds(edge.getX(),edge.getY(),edge.getZ(),edge.getX(),edge.getY(),edge.getZ()));
                    var selector=new ValidationPlan("substation/edge/2/"+size+"/"+facing,
                            List.of(new ValidationPlan.Layer(cell,(s,b)->SubstationStructure.shellPart(s).fits(true)?0:-1,false)),List.of());
                    if(root==null) root=edges[i]=ShadowValidation.install(level,anchor,id,selector,null);
                    else edges[i]=root.component(selector,null);
                    cubes[i]=root.component(candidate(size,facing),null);
                    edges[i].shadowChanged=()->changed=true;
                    cubes[i].shadowChanged=edges[i].shadowChanged;
                }
            } catch(RuntimeException ex) {
                close();
                throw ex;
            }
        }
        /** Same first-frame precedence as the legacy scanner. Unknown earlier candidates block publication. */
        public Outcome outcome() {
            for(int i=0;i<4 && edges[i]!=null;i++) {
                var edge=edges[i].state();
                if(edge==ShadowValidation.State.INVALID) continue;
                if(edge!=ShadowValidation.State.VALID) return empty(edge);
                var cube=cubes[i];
                if(cube.state()!=ShadowValidation.State.VALID) return empty(cube.state());
                long batteries=0,capacity=0;
                for(var tier:TIERS) {
                    long count=cube.count(tier==PowerTier.LV?0:3+tier.ordinal());
                    batteries+=count;
                    if(count>0) {
                        long unit=SubstationBatteryBlock.capacity(tier);
                        capacity+=unit>(Long.MAX_VALUE-capacity)/count ? Long.MAX_VALUE-capacity : unit*count;
                    }
                }
                return new Outcome(cube.state(),5+i*2,batteries,cube.count(1),cube.count(2),cube.count(3),capacity);
            }
            return empty(ShadowValidation.State.INVALID);
        }
        private Outcome empty(ShadowValidation.State state) { return new Outcome(state,0,0,0,0,0,0); }
        /** Compares the legacy result already obtained by the machine. No legacy scan or commit is invoked. */
        public void compare(SubstationStructure.Result legacy) {
            if(!changed && compared==legacy) return;
            compared=legacy;
            changed=false;
            Outcome result=outcome();
            if(result.state()!=ShadowValidation.State.VALID && result.state()!=ShadowValidation.State.INVALID) return;
            boolean matches=legacy.size()==result.size() && legacy.capacity()==result.capacity()
                    && legacy.batteries()==result.batteries() && legacy.fuses()==result.fuses();
            if(matches && result.size()>0) {
                var cube=cubes[(result.size()-5)/2];
                var order=java.util.Comparator.<BlockPos>comparingInt(pos -> along(pos,facing.getOpposite()))
                        .thenComparingInt(BlockPos::getY).thenComparingInt(pos -> along(pos,facing.getClockWise()));
                var inputs=cube.positions(2); inputs.sort(order);
                var outputs=cube.positions(3); outputs.sort(order);
                matches=inputs.equals(legacy.inputs()) && outputs.equals(legacy.outputs());
            }
            if(!matches) {
                differences++;
                com.mojang.logging.LogUtils.getLogger().warn("Substation shadow differs at {}: shadow={}, legacy={}",anchor,result,legacy);
            }
        }
        private static int along(BlockPos pos,Direction direction) {
            return pos.getX()*direction.getStepX()+pos.getZ()*direction.getStepZ();
        }
        public void onDefinitionReload(Runnable action) { if(root!=null) root.onDefinitionReload(action); }
        @Override public void close() { if(root!=null) root.close(); }
    }
    public static ValidationPlan candidate(int size,Direction facing) {
        if(size<5 || size>11 || (size&1)==0 || facing.getAxis().isVertical())
            throw new IllegalArgumentException("substation candidate");
        return Candidates.DEFINITIONS[facing.get2DDataValue()][(size-5)/2];
    }
    private static final class Candidates {
        static final ValidationPlan[][] DEFINITIONS=new ValidationPlan[4][4];
        static {
            for(var direction:Direction.Plane.HORIZONTAL) for(int i=0;i<4;i++)
                DEFINITIONS[direction.get2DDataValue()][i]=build(5+i*2,direction);
        }
    }
    private static ValidationPlan build(int size,Direction facing) {
        int n=size-1;
        Bounds cube=new Bounds(0,0,0,n,n,n);
        List<ValidationPlan.Layer> layers=new ArrayList<>();
        for(int boundaries=0;boundaries<3;boundaries++) {
            int target=boundaries;
            Shape geom=Shapes.formula(cube,(x,y,z) -> {
                int faces=(x==0||x==n ? 1:0)+(y==0||y==n ? 1:0)+(z==0||z==n ? 1:0);
                return Math.min(2,faces)==target;
            });
            geom=Shapes.move(geom,-size/2,0,0);
            geom=switch(facing) {
                case NORTH -> geom;
                case SOUTH -> Shapes.orient(geom,-1,2,-3);
                case EAST -> Shapes.orient(geom,-3,2,1);
                case WEST -> Shapes.orient(geom,3,2,-1);
                default -> throw new IllegalArgumentException();
            };
            ValidationPlan.Rule rule=switch(target) {
                case 0 -> (s,be) -> s.getBlock() instanceof SubstationBatteryBlock battery ? (battery.tier()==PowerTier.LV?1:4+battery.tier().ordinal()) :
                        s.is(Substation.FUSE.get()) ? 2 : s.isAir() ? 0 : -1;
                default -> (s,be) -> {
                    var part=SubstationStructure.shellPart(s);
                    if(!part.fits(target==2)) return -1;
                    return switch(part) {
                        case INPUT -> 3;
                        case OUTPUT -> 4;
                        default -> 0;
                    };
                };
            };
            layers.add(new ValidationPlan.Layer(geom,rule,false));
        }
        layers.add(new ValidationPlan.Layer(Shapes.box(new Bounds(0,0,0,0,0,0)),
                (s,be) -> s.is(Substation.CONTROLLER.get()) && s.getValue(SubstationControllerBlock.FACING)==facing ? 0:-1,false));
        var limits=new ArrayList<ValidationPlan.Limit>();
        for(int i=0;i<TIERS.length+3;i++) limits.add(new ValidationPlan.Limit(0,Long.MAX_VALUE,i==2 || i==3));
        return new ValidationPlan("substation/3/"+size+"/"+facing,layers,limits);
    }
}
