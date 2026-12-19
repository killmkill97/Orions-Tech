package dev.oriontech.neoforge.rash;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import static dev.oriontech.neoforge.rash.RashTerrain.*;

/** Independent regional rules; null leaves the base terrain intact, AIR explicitly carves it. */
final class RashLandmarks {
    private RashLandmarks() {}
    static BlockState at(RashTerrain.Column c,int y,RashSettings s) {
        return switch(c.region.zone()) {
            case CITY -> city(c,y,s);
            case FRACTAL -> fractal(c,y);
            case DIAMOND -> diamond(c,y);
            case INTERSECTION -> intersection(c,y);
            case MOLTEN -> molten(c,y);
            case GRID -> grid(c,y);
            case AXES -> axes(c,y);
            case LAYERS -> layers(c,y);
            case INVERTED -> inverted(c,y);
            case SLICED -> sliced(c,y);
            case REPETITION -> repetition(c,y);
            case STAIRS -> stairs(c,y);
            case VOIDS -> voids(c,y);
            case WATER_WALL -> water(c,y,s);
            case GEOMETRIC -> geometric(c,y);
        };
    }
    private static BlockState city(RashTerrain.Column c,int y,RashSettings s) {
        int x=Math.floorMod(c.x,16),z=Math.floorMod(c.z,16),minimum=s.cityHeight()/2;
        int h=minimum+(int)Math.floorMod(RashTerrain.hash(0x43495459L,Math.floorDiv(c.x,16),Math.floorDiv(c.z,16))^c.landmark,s.cityHeight()-minimum+1);
        if(y<65)return null;
        if(y<65+h&&x<15&&z<15) {
            if((y-65)%4==0)return CONCRETE;
            if(x==0||x==14||z==0||z==14)return (y%4==2&&(x+z)%4==1)?GLASS:DARK;
            if(packedInterior(x,y-65,z))return CONCRETE;
            return AIR;
        }
        if(y<65+minimum&&y%8<2&&(x==15||z==15))return CONCRETE;
        return null;
    }
    /** Thick internal masses separated by one-block passages, interrupted on successive floors. */
    private static boolean packedInterior(int a,int b,int d) {
        return b%4==0||(Math.floorMod(a,6)!=5&&Math.floorMod(d,6)!=5)||
            (Math.floorMod(a,6)==5&&Math.floorMod(d,6)==5&&Math.floorMod(Math.floorDiv(a,6)+Math.floorDiv(d,6)+Math.floorDiv(b,4),3)==0);
    }
    private static BlockState fractal(RashTerrain.Column c,int y) {
        int a=Math.floorMod(c.x,243),b=y-70,d=Math.floorMod(c.z,243);
        if(b<0||b>=243)return null;
        // Keep the large fractal openings, but occupy them with a dense secondary internal scaffold.
        for(int k=81;k>=1;k/=3)if(((a/k)%3==1?1:0)+((b/k)%3==1?1:0)+((d/k)%3==1?1:0)>=2)
            return packedInterior(a,b,d)?DARK:null;
        return (b%9==0)?Blocks.QUARTZ_BLOCK.defaultBlockState():CONCRETE;
    }
    private static BlockState diamond(RashTerrain.Column c,int y) {
        int height=140+(int)Math.floorMod(c.landmark,100);
        if(y>=65&&y<65+height&&Math.abs(c.u)+Math.abs(c.v)<=13)return Blocks.DIAMOND_BLOCK.defaultBlockState();
        return null;
    }
    private static boolean shell(int a,int b,int d,int width,int height,int depth) {
        return a>=0&&a<width&&b>=0&&b<height&&d>=0&&d<depth&&(a==0||a==width-1||d==0||d==depth-1||b%8==0);
    }
    private static BlockState intersection(RashTerrain.Column c,int y) {
        int a=Math.floorMod(c.x,48),b=y-70,d=Math.floorMod(c.z,48);
        if(packedBuilding(a,b,d,44,204,44))return CONCRETE;
        if(packedBuilding(Math.floorMod(c.z+16,48),Math.floorMod(c.x,48),y-105,44,48,52))return DARK;
        if(packedBuilding(Math.floorMod(c.x+19,48),Math.floorMod(c.z,48),y-172,46,48,56))return Blocks.WHITE_CONCRETE.defaultBlockState();
        return null;
    }
    private static boolean packedBuilding(int a,int b,int d,int width,int height,int depth) {
        return a>=0&&a<width&&b>=0&&b<height&&d>=0&&d<depth&&
            (shell(a,b,d,width,height,depth)||packedInterior(a,b,d));
    }
    private static BlockState molten(RashTerrain.Column c,int y) {
        double distance=c.riverDistance;
        if(distance<13&&y>57&&y<=76) {
            if(y<61)return Blocks.SMOOTH_BASALT.defaultBlockState();
            return y<=72?SurrealRash.MOLTEN_BLOCK.get().defaultBlockState():AIR;
        }
        if(distance<17&&y>=72&&y<=76)return Blocks.SMOOTH_BASALT.defaultBlockState();
        return null;
    }
    private static BlockState grid(RashTerrain.Column c,int y) {
        if(y>=65&&y<=68&&Math.floorMod(c.x,16)<3&&Math.floorMod(c.z,16)<3)return BLACK;
        return null;
    }
    private static BlockState axes(RashTerrain.Column c,int y) {
        int a=Math.floorMod(c.x,384)-192,d=Math.floorMod(c.z,384)-192;
        if(Math.abs(d)<=2&&Math.abs(y-220)<=2)return Blocks.RED_CONCRETE.defaultBlockState();
        if(Math.abs(a)<=2&&Math.abs(y-220)<=2)return Blocks.BLUE_CONCRETE.defaultBlockState();
        if(Math.abs(a)<=2&&Math.abs(d)<=2&&y>=80)return Blocks.LIME_CONCRETE.defaultBlockState();
        if(y>=219&&y<=221&&((Math.floorMod(a,32)==0&&Math.abs(d)<=7)||(Math.floorMod(d,32)==0&&Math.abs(a)<=7)))return Blocks.SEA_LANTERN.defaultBlockState();
        return null;
    }
    private static BlockState layers(RashTerrain.Column c,int y) {
        int surface=-24+Math.floorDiv(y+48,80)*80+(c.natural-64)/3;
        if(y<=surface&&y>=surface-16)return y==surface?Blocks.MOSS_BLOCK.defaultBlockState():STONE;
        return null;
    }
    private static BlockState inverted(RashTerrain.Column c,int y) {
        double radius=c.radius,r=48;
        if(radius<r&&y>=138+radius*1.7&&y<=246) {
            if(y==246)return Blocks.GRASS_BLOCK.defaultBlockState();
            return y>242?Blocks.DIRT.defaultBlockState():STONE;
        }
        return null;
    }
    private static BlockState sliced(RashTerrain.Column c,int y) {
        if(y> -40&&(Math.floorMod(c.x,160)<18||Math.floorMod(c.z,192)<12||y>=96&&y<112))return AIR;
        return null;
    }
    private static BlockState repetition(RashTerrain.Column c,int y) {
        int a=Math.floorMod(c.x,24),d=Math.floorMod(c.z,24),b=y-65;
        if(a<23&&d<23&&b>=0&&b<72) {
            if(shell(a,b,d,23,72,23))return b%4==2&&(a+d)%4==1?GLASS:CONCRETE;
            if(packedInterior(a,b,d))return CONCRETE;
            return AIR;
        }
        return null;
    }
    private static BlockState stairs(RashTerrain.Column c,int y) {
        int a=Math.floorMod(c.x,256),d=Math.floorMod(c.z,128);
        if(d>=58&&d<=70&&y>=64+a-3&&y<=64+a)return CONCRETE;
        return null;
    }
    private static BlockState voids(RashTerrain.Column c,int y) {
        int a=Math.floorMod(c.x,256)-128,d=Math.floorMod(c.z,256)-128,b=y-112;
        if(a*a+b*b+d*d<58*58)return AIR;
        if(Math.abs(a)>76&&Math.abs(d)<32&&y>=64&&y<128)return AIR;
        return null;
    }
    private static BlockState water(RashTerrain.Column c,int y,RashSettings s) {
        int a=Math.floorMod(c.x,192),d=Math.floorMod(c.z,256);
        if(a<6&&d<224&&y>=65&&y<=65+s.wallHeight()) {
            // A transparent containment skin keeps genuine vanilla water vertical after fluid ticks.
            if(c.waterEdge||a==0||a==5||d==0||d==223||y==65||y==65+s.wallHeight())return GLASS;
            return Blocks.WATER.defaultBlockState();
        }
        return null;
    }
    private static BlockState geometric(RashTerrain.Column c,int y) {
        if(Math.floorMod(c.x,512)>320&&Math.floorMod(c.x,40)<3&&Math.floorMod(c.z,40)<3&&y>c.natural&&y<c.natural+40)return CONCRETE;
        return null;
    }
}
