package dev.oriontech.neoforge.rash;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

public final class RashChunkGenerator extends ChunkGenerator {
    public static final MapCodec<RashChunkGenerator> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        Biome.CODEC.fieldOf("biome").forGetter(g->g.biome),
        RashSettings.CODEC.forGetter(g->g.settings)
    ).apply(i,RashChunkGenerator::new));
    private final Holder<Biome> biome;
    private final RashSettings settings;
    private volatile RashTerrain terrain;
    public RashChunkGenerator(Holder<Biome> biome,RashSettings settings){super(new FixedBiomeSource(biome));this.biome=biome;this.settings=settings;}
    @Override protected MapCodec<? extends ChunkGenerator> codec(){return CODEC;}
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures,RandomState random,long seed){
        terrain=new RashTerrain(seed,settings);
        return ChunkGeneratorStructureState.createForFlat(random,seed,biomeSource,Stream.empty());
    }
    private RashTerrain terrain(){var result=terrain;if(result==null)throw new IllegalStateException("Surreal Rash seed has not been initialized by createState");return result;}
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,RandomState random,StructureManager structures,ChunkAccess chunk){
        var sampler=terrain();var pos=new BlockPos.MutableBlockPos();var origin=chunk.getPos();
        var surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var ocean=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        int min=Math.max(getMinY(),chunk.getMinBuildHeight()),max=Math.min(320,chunk.getMaxBuildHeight());
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            var column=sampler.column(origin.getMinBlockX()+x,origin.getMinBlockZ()+z);
            for(int y=min;y<max;y++){
                BlockState state=column.at(y);if(state.isAir())continue;
                pos.set(column.x,y,column.z);chunk.setBlockState(pos,state,false);
                surface.update(x,y,z,state);ocean.update(x,y,z,state);
                // Only exposed liquid surfaces need initial neighbour processing. No adjacent chunks are read.
                if(!state.getFluidState().isEmpty()&&column.at(y+1).getFluidState().isEmpty())chunk.markPosForPostprocessing(pos);
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor height,RandomState random){
        var column=terrain().column(x,z);
        for(int y=Math.min(319,height.getMaxBuildHeight()-1);y>=Math.max(-64,height.getMinBuildHeight());y--)if(type.isOpaque().test(column.at(y)))return y+1;
        return height.getMinBuildHeight();
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor height,RandomState random){
        BlockState[] states=new BlockState[height.getHeight()];var column=terrain().column(x,z);
        for(int i=0;i<states.length;i++)states[i]=column.at(i+height.getMinBuildHeight());
        return new NoiseColumn(height.getMinBuildHeight(),states);
    }
    @Override public void addDebugScreenInfo(List<String> info,RandomState random,BlockPos pos){var r=terrain().region(pos.getX(),pos.getZ());info.add("Surreal Rash: "+r.zone()+" ["+r.x()+", "+r.z()+"]");}
    @Override public void applyCarvers(WorldGenRegion region,long seed,RandomState random,BiomeManager biomes,StructureManager structures,ChunkAccess chunk,GenerationStep.Carving carving){}
    @Override public void buildSurface(WorldGenRegion region,StructureManager structures,RandomState random,ChunkAccess chunk){}
    @Override public void spawnOriginalMobs(WorldGenRegion region){}
    @Override public int getGenDepth(){return 384;}
    @Override public int getMinY(){return -64;}
    @Override public int getSeaLevel(){return 72;}
}
