package dev.oriontech.neoforge.validation;

import dev.kmutliblock.block.CoilBlock;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.multiblock.*;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Base K pattern only. Machine-specific formation callbacks never run here.
 * Unsupported custom role providers and coil sets remain UNKNOWN. */
public final class KPatternShadow {
    private static final PartRole[] ROLES=PartRole.values();
    private static final NFVoltageTier[] TIERS=NFVoltageTier.values();
    private KPatternShadow() {}
    public static long projection(BlockEntity be) {
        if(be==null) return -2;
        if(!(be instanceof MultiblockPart part)) return -1;
        if(!be.getClass().getPackageName().equals("dev.kmutliblock.block.entity")) return -2;
        return part.isAvailableForMultiblock() ? (long)part.tier().ordinal()*ROLES.length+part.role().ordinal() : -1;
    }
    public static ValidationPlan compile(StructureDefinition pattern,Direction facing,String version) {
        return compile(pattern,facing,version,null);
    }

    /** The owning BE already verifies its block and orientation. Its lit flag must not invalidate itself. */
    static ValidationPlan compileAnchored(StructureDefinition pattern,Direction facing,String version) {
        var origin=pattern.controllerOffset();
        if(!pattern.replaceableKeys().isEmpty()) throw new IllegalArgumentException("Fixed pattern required");
        if(origin.getX()<0 || origin.getX()>=pattern.width() || origin.getY()<0 || origin.getY()>=pattern.height()
                || origin.getZ()<0 || origin.getZ()>=pattern.depth()) throw new IllegalArgumentException("Invalid controller offset");
        // Fixed diagrams share one set of row masks per orientation, independent of world position.
        var first=MultiblockValidator.toWorldPos(BlockPos.ZERO,facing,origin,0,0,0);
        var last=MultiblockValidator.toWorldPos(BlockPos.ZERO,facing,origin,
                pattern.width()-1,pattern.height()-1,pattern.depth()-1);
        var bounds=new Bounds(Math.min(first.getX(),last.getX()),first.getY(),Math.min(first.getZ(),last.getZ()),
                Math.max(first.getX(),last.getX()),last.getY(),Math.max(first.getZ(),last.getZ()));
        var masks=new HashMap<Character,FixedRows>();
        int depth=bounds.z1()-bounds.z0()+1;
        if(bounds.x1()-bounds.x0()<Long.SIZE && (long)depth*pattern.height()*pattern.keys().size()<=65536) {
            pattern.keys().forEach((key,rule)->{
                if(!rule.controller()) masks.put(key,new FixedRows(bounds,depth,new long[depth*pattern.height()]));
            });
        }
        var right=facing.getClockWise();
        for(int y=0;y<pattern.height();y++) for(int z=0;z<pattern.depth();z++) {
            String row=pattern.layers().get(y).get(z);
            for(int x=0;x<row.length();x++) {
                char symbol=row.charAt(x);
                boolean anchor=x==origin.getX() && y==origin.getY() && z==origin.getZ();
                if(symbol==' ' && !anchor) continue;
                KeyDefinition key=pattern.keys().get(symbol);
                if(key==null || key.controller()!=anchor) throw new IllegalArgumentException("Invalid controller or key");
                if(!anchor && !masks.isEmpty()) {
                    int dx=x-origin.getX(), dz=z-origin.getZ();
                    int col=dx*right.getStepX()-dz*facing.getStepX()-bounds.x0();
                    int rowZ=dx*right.getStepZ()-dz*facing.getStepZ()-bounds.z0();
                    masks.get(symbol).bits[y*depth+rowZ]|=1L<<col;
                }
            }
        }
        return compile(pattern,facing,version,masks);
    }

    private record FixedRows(Bounds bounds,int depth,long[] bits) implements Shape {
        @Override public boolean contains(int x,int y,int z) {
            return bounds.contains(x,y,z) && (bits[(y-bounds.y0())*depth+z-bounds.z0()] & (1L<<(x-bounds.x0())))!=0;
        }
        @Override public int row(int x,int y,int z) {
            if(y<bounds.y0() || y>bounds.y1() || z<bounds.z0() || z>bounds.z1()
                    || (long)x+15<bounds.x0() || x>bounds.x1()) return 0;
            long mask=bits[(y-bounds.y0())*depth+z-bounds.z0()];
            int start=x-bounds.x0();
            return (int)(start<0 ? mask<<-start : mask>>>start)&0xffff;
        }
    }

    private static ValidationPlan compile(StructureDefinition pattern,Direction facing,String version,
            Map<Character,FixedRows> masks) {
        boolean anchored=masks!=null;
        var limits=new ArrayList<ValidationPlan.Limit>();
        var roles=new EnumMap<PartRole,Integer>(PartRole.class);
        for(PartRole role:ROLES) {
            limits.add(new ValidationPlan.Limit(pattern.minimumParts().getOrDefault(role,0),
                    pattern.maximumParts().getOrDefault(role,Integer.MAX_VALUE)));
            roles.put(role,limits.size());
        }
        var layers=new ArrayList<ValidationPlan.Layer>();
        for(var entry:pattern.keys().entrySet()) {
            char symbol=entry.getKey();
            if(symbol==' ') continue;
            KeyDefinition key=entry.getValue();
            if(anchored && key.controller()) continue;
            Shape shape=anchored ? masks.get(symbol) : null;
            if(shape==null) {
                shape=Shapes.pattern(pattern.layers(),symbol);
                var offset=pattern.controllerOffset();
                shape=Shapes.move(shape,-offset.getX(),-offset.getY(),-offset.getZ());
                shape=switch(facing) {
                    case NORTH -> shape; case SOUTH -> Shapes.orient(shape,-1,2,-3);
                    case EAST -> Shapes.orient(shape,-3,2,1); case WEST -> Shapes.orient(shape,3,2,-1);
                    default -> throw new IllegalArgumentException("Horizontal front required");
                };
            }
            boolean replaceable=pattern.replaceableKeys().contains(symbol);
            Set<PartRole> allowed=pattern.keyAllowedParts().getOrDefault(symbol,pattern.allowedParts());
            VoltageTierRange range=pattern.keyVoltageRanges().get(symbol);
            int minimum=pattern.minimumBlocks().getOrDefault(symbol,0);
            if(minimum>0) limits.add(new ValidationPlan.Limit(minimum,Long.MAX_VALUE));
            int counter=minimum>0 ? limits.size() : 0;
            layers.add(new ValidationPlan.Layer(shape,(s,be) -> {
                if(key.air()) return s.isAir()?0:-1;
                if(key.controller()) return s.getBlock() instanceof MachineControllerBlock?0:-1;
                if(replaceable && !allowed.isEmpty() && s.getBlock() instanceof dev.oriontech.neoforge.redstone.ControlHatch)return 0;
                if(replaceable && s.hasBlockEntity()) {
                    if(be==-2) return -2;
                    if(be>=0) {
                        PartRole role=ROLES[(int)(be%ROLES.length)];
                        if(allowed.contains(role)) return range==null || range.contains(TIERS[(int)(be/ROLES.length)])
                                ? roles.get(role) : -1;
                    }
                }
                if(!key.matchesFacing(s)) return -1;
                if(!anchored && s.getBlock() instanceof CoilBlock) return -2;
                if(key.blocks().contains(BuiltInRegistries.BLOCK.getKey(s.getBlock()))) return counter;
                for(var tag:key.tags()) if(s.is(tag)) return counter;
                return -1;
            },replaceable));
        }
        return new ValidationPlan(version,layers,limits);
    }
}
