package dev.oriontech.neoforge.drill;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import java.util.*;

/** 우클릭 당시의 읽기 전용9×9 결과. 월드 시드를 클라이언트에 보내지 않는다. */
public record VeinFinderData(int centerX,int centerZ,boolean supported,List<Cell> cells,boolean fluids) {
    public VeinFinderData(int x,int z,boolean supported,List<Cell> cells){this(x,z,supported,cells,false);}
    public static final int RADIUS=4,SIDE=RADIUS*2+1,COUNT=SIDE*SIDE;
    public record Cell(ResourceLocation ore,MineralChunks.Density density){
        public Cell {if((ore==null)!=(density==null))throw new IllegalArgumentException("Incomplete mineral cell");}
        public boolean present(){return ore!=null;}
    }
    public VeinFinderData {cells=List.copyOf(cells);if(cells.size()!=COUNT)throw new IllegalArgumentException("Expected81 cells");}
    public static VeinFinderData scan(ServerLevel level,BlockPos pos){
        return scan(level,pos,false);
    }
    public static VeinFinderData scan(ServerLevel level,BlockPos pos,boolean fluids){
        int x=pos.getX()>>4,z=pos.getZ()>>4;boolean enabled=fluids?level.dimension().equals(Level.OVERWORLD):MineralChunkData.supports(level);
        var data=enabled&&!fluids?MineralChunkData.get(level):null;var fluidData=enabled&&fluids?FluidDepositData.get(level):null;var cells=new ArrayList<Cell>(COUNT);
        for(int dz=-RADIUS;dz<=RADIUS;dz++)for(int dx=-RADIUS;dx<=RADIUS;dx++){
            if(fluids){var fluid=fluidData==null?null:fluidData.query(level.getSeed(),x+dx,z+dz);cells.add(fluid==null?new Cell(null,null):new Cell(fluid,MineralChunks.Density.LOW));continue;}
            var deposit=data==null?null:data.query(level.getSeed(),x+dx,z+dz);cells.add(deposit==null?new Cell(null,null):new Cell(deposit.ore(),deposit.density()));
        }return new VeinFinderData(x,z,enabled,cells,fluids);
    }
    public int chunkX(int index){return centerX+index%SIDE-RADIUS;}
    public int chunkZ(int index){return centerZ+index/SIDE-RADIUS;}
    public void write(FriendlyByteBuf buffer){
        buffer.writeInt(centerX);buffer.writeInt(centerZ);buffer.writeBoolean(supported);buffer.writeBoolean(fluids);
        for(var cell:cells){buffer.writeBoolean(cell.present());if(cell.present()){buffer.writeResourceLocation(cell.ore());buffer.writeVarInt(cell.density().ordinal());}}
    }
    public static VeinFinderData read(FriendlyByteBuf buffer){
        int x=buffer.readInt(),z=buffer.readInt();boolean supported=buffer.readBoolean();boolean fluids=buffer.readBoolean();var cells=new ArrayList<Cell>(COUNT);
        for(int i=0;i<COUNT;i++){
            if(!buffer.readBoolean()){cells.add(new Cell(null,null));continue;}
            var ore=buffer.readResourceLocation();int density=buffer.readVarInt();if(density<0||density>=MineralChunks.Density.values().length)throw new IllegalArgumentException("Invalid mineral density");
            cells.add(new Cell(ore,MineralChunks.Density.values()[density]));
        }return new VeinFinderData(x,z,supported,cells,fluids);
    }
}

