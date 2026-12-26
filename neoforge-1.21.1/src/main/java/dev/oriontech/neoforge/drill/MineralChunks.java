package dev.oriontech.neoforge.drill;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import java.util.*;

/** 청크를 로드하지 않는 결정론적 비인접 광물 분포. 영역 경계 밖 여유분도 함께 계산한다. */
public final class MineralChunks {
    private static final int TILE=32,ROUNDS=6,HALO=ROUNDS*2,SIDE=TILE+HALO*2;
    private record Key(long seed,int x,int z){}
    private static final Map<Key,boolean[]> CACHE=new LinkedHashMap<>(128,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Key,boolean[]> entry){return size()>128;}
    };
    public enum Density {
        LOW(4,16),MEDIUM(8,24),HIGH(16,32),ULTRA(32,64);
        public final int min,max;
        Density(int min,int max){this.min=min;this.max=max;}
        public String translation(){return "mineral.orionstech.density."+name().toLowerCase(Locale.ROOT);}
        public int roll(RandomSource random,boolean large){int amount=min+random.nextInt(max-min+1);return large?amount+amount/2:amount;}
    }
    public record Deposit(ResourceLocation ore,Density density){}
    public static List<ResourceLocation> defaultOres(){
        var result=new ArrayList<ResourceLocation>();
        for(String ore:List.of("coal","copper","iron","gold","redstone","lapis","diamond","emerald"))result.add(ResourceLocation.withDefaultNamespace(ore+"_ore"));
        // 희귀 광맥은 같은 확률로 무한 채굴하는 기본 광물 청크에서 제외한다.
        for(var ore:ModOres.ORES)if(ore.veins()>0 && ore.rarity()==1)result.add(ore.stone().getId());
        result.add(ModSulfurOre.STONE.getId());result.add(dev.oriontech.neoforge.registry.ModNeodymium.ORE.getId());return List.copyOf(result);
    }
    private static long mix(long n){n=(n^(n>>>30))*0xbf58476d1ce4e5b9L;n=(n^(n>>>27))*0x94d049bb133111ebL;return n^(n>>>31);}
    private static long hash(long seed,long x,long z,long salt){return mix(seed^mix(x+0x9e3779b97f4a7c15L)^Long.rotateLeft(mix(z+salt),27)^salt);}
    public static Density density(long value){int roll=(int)Long.remainderUnsigned(value,7);return roll<4?Density.LOW:roll<6?Density.MEDIUM:Density.HIGH;}
    private static Density density(long value, int abundance) {
        if (abundance == 3) {
            int roll = (int) Long.remainderUnsigned(value, 10);
            return roll < 1 ? Density.LOW : roll < 4 ? Density.MEDIUM : roll < 9 ? Density.HIGH : Density.ULTRA;
        }
        if (abundance == 2) {
            int roll = (int) Long.remainderUnsigned(value, 4);
            return roll == 0 ? Density.LOW : roll < 3 ? Density.MEDIUM : Density.HIGH;
        }
        return density(value);
    }
    public static Deposit query(long seed,int x,int z,List<ResourceLocation> ores){
        return query(seed,x,z,ores,Map.of());
    }
    static Deposit query(long seed,int x,int z,List<ResourceLocation> ores,Map<ResourceLocation,Integer> abundance){
        if(ores.isEmpty())throw new IllegalArgumentException("Empty mineral pool");
        var key=new Key(seed,Math.floorDiv(x,TILE),Math.floorDiv(z,TILE));boolean[] tile;
        synchronized(CACHE){tile=CACHE.computeIfAbsent(key,MineralChunks::build);}
        if(!tile[Math.floorMod(z,TILE)*TILE+Math.floorMod(x,TILE)])return null;
        long ore=hash(seed,x,z,0x510e527fade682d1L),grade=hash(seed,x,z,0x1f83d9abfb41bd6bL);
        var selected = ores.get((int)Long.remainderUnsigned(ore,ores.size()));
        return new Deposit(selected,density(grade,abundance.getOrDefault(selected,1)));
    }
    private static boolean[] build(Key key){
        int count=SIDE*SIDE;var eligible=new boolean[count];Arrays.fill(eligible,true);var selected=new boolean[count];var winners=new boolean[count];var ranks=new long[count];
        long originX=(long)key.x*TILE-HALO,originZ=(long)key.z*TILE-HALO;
        // 여섯 번의 병렬 국소 선택. 이전 승자의 주변8칸은 다음 단계에서도 후보가 아니다.
        for(int round=0;round<ROUNDS;round++){
            Arrays.fill(winners,false);
            for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++)ranks[z*SIDE+x]=hash(key.seed,originX+x,originZ+z,0x6a09e667f3bcc909L+round);
            for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++){
                int index=z*SIDE+x;if(!eligible[index])continue;boolean win=true;
                for(int dz=-1;dz<=1&&win;dz++)for(int dx=-1;dx<=1;dx++){
                    int xx=x+dx,zz=z+dz;if(xx<0||xx>=SIDE||zz<0||zz>=SIDE||(dx==0&&dz==0))continue;
                    int neighbor=zz*SIDE+xx;if(!eligible[neighbor])continue;
                    int order=Long.compareUnsigned(ranks[neighbor],ranks[index]);if(order<0||order==0&&neighbor<index){win=false;break;}
                }
                winners[index]=win;
            }
            for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++)if(winners[z*SIDE+x]){
                selected[z*SIDE+x]=true;
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(x+dx>=0&&x+dx<SIDE&&z+dz>=0&&z+dz<SIDE)eligible[(z+dz)*SIDE+x+dx]=false;
            }
        }
        var tile=new boolean[TILE*TILE];for(int z=0;z<TILE;z++)System.arraycopy(selected,(z+HALO)*SIDE+HALO,tile,z*TILE,TILE);return tile;
    }
    private MineralChunks(){}
}

