package dev.oriontech.neoforge.block;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import java.util.Optional;

/** 발 높이 주변의 옆면만 검사한다. 블록 틱/청크 로딩/전체 프레임 탐색은 없다. */
public final class FrameClimbing {
    private static final double REACH=0.02;
    public static Optional<BlockPos> touchingFrame(BlockGetter level,AABB body){
        for(int y=Mth.floor(body.minY+0.001);y<=Mth.floor(Math.min(body.maxY,body.minY+0.9)-0.001);y++)
            for(int x=Mth.floor(body.minX-REACH);x<=Mth.floor(body.maxX+REACH);x++)
                for(int z=Mth.floor(body.minZ-REACH);z<=Mth.floor(body.maxZ+REACH);z++){
                    boolean xFace=(Math.abs(x-body.maxX)<=REACH||Math.abs(x+1-body.minX)<=REACH)&&z<body.maxZ&&z+1>body.minZ;
                    boolean zFace=(Math.abs(z-body.maxZ)<=REACH||Math.abs(z+1-body.minZ)<=REACH)&&x<body.maxX&&x+1>body.minX;
                    if(!xFace&&!zFace)continue;
                    var pos=new BlockPos(x,y,z);
                    if(level instanceof Level world&&!world.hasChunkAt(pos))continue;
                    if(level.getBlockState(pos).getBlock() instanceof MetalFrameBlock)return Optional.of(pos);
                }
        return Optional.empty();
    }
    private FrameClimbing(){}
}
