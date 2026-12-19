package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.*;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** 면 좌표는 웜홀 고유 좌표계에서 정의한다. 모서리의 서로 다른 면을 합치지 않는다. */
public record WormholeFrame(BlockPos center, Direction front, int size) {
    public enum Face {
        FRONT(0xFF4444), BACK(0xFF9900), LEFT(0xAA55FF), RIGHT(0x4488FF), TOP(0x44FF66), BOTTOM(0xFFFF44);
        public final int color;
        Face(int color){this.color=color;}
    }
    public record Port(Face face,int u,int v) {}
    public WormholeFrame {
        center=center.immutable();
        if(front.getAxis()==Direction.Axis.Y||size<1||size>5||(size&1)==0)throw new IllegalArgumentException("Invalid wormhole frame");
    }
    public int radius(){return size/2;}
    public Direction normal(Face f){return switch(f){case FRONT->front;case BACK->front.getOpposite();case LEFT->front.getCounterClockWise();case RIGHT->front.getClockWise();case TOP->Direction.UP;case BOTTOM->Direction.DOWN;};}
    public Direction horizontal(Face f){return switch(f){case FRONT,TOP,BOTTOM->front.getClockWise();case BACK->front.getCounterClockWise();case LEFT->front;case RIGHT->front.getOpposite();};}
    public Direction vertical(Face f){return switch(f){case TOP->front.getOpposite();case BOTTOM->front;default->Direction.UP;};}
    public BlockPos surface(Port p){
        if(p.u<0||p.u>=size||p.v<0||p.v>=size)throw new IllegalArgumentException("Invalid wormhole port");
        return center.relative(normal(p.face),radius()).relative(horizontal(p.face),p.u-radius()).relative(vertical(p.face),p.v-radius());
    }
    public BlockPos outside(Port p){return surface(p).relative(normal(p.face));}
    public Port port(BlockPos surface,Direction outward){
        for(var face:Face.values())if(normal(face)==outward){
            var delta=surface.subtract(center);var n=normal(face);var h=horizontal(face);var v=vertical(face);
            if(dot(delta,n)!=radius())return null;
            int u=dot(delta,h)+radius(),w=dot(delta,v)+radius();
            return u>=0&&u<size&&w>=0&&w<size?new Port(face,u,w):null;
        }
        return null;
    }
    private static int dot(BlockPos p,Direction d){return p.getX()*d.getStepX()+p.getY()*d.getStepY()+p.getZ()*d.getStepZ();}
    public List<Port> ports(){var ports=new ArrayList<Port>(6*size*size);for(var f:Face.values())for(int u=0;u<size;u++)for(int v=0;v<size;v++)ports.add(new Port(f,u,v));return List.copyOf(ports);}
    public Vec3 local(Vec3 worldVector){var right=front.getClockWise();return new Vec3(worldVector.x*right.getStepX()+worldVector.z*right.getStepZ(),worldVector.y,worldVector.x*front.getStepX()+worldVector.z*front.getStepZ());}
    public Vec3 world(Vec3 localVector){var right=front.getCounterClockWise();return new Vec3(localVector.x*right.getStepX()+localVector.z*front.getStepX(),localVector.y,localVector.x*right.getStepZ()+localVector.z*front.getStepZ());}
    public Vec3 transformVector(Vec3 vector,WormholeFrame target){return target.world(local(vector));}
}
