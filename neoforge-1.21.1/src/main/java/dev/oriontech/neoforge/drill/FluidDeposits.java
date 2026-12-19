package dev.oriontech.neoforge.drill;

import net.minecraft.resources.ResourceLocation;
import java.util.List;

/** 광물과 별도 시드 공간을 사용하는 무한 유체 매장층. 청크를 로드하지 않는다. */
public final class FluidDeposits {
 public static final long SALT=0x32f14a9b76ce508dL;
 public static List<ResourceLocation> defaultPool(){return List.of(
  id("minecraft:water"),id("minecraft:water"),id("minecraft:water"),id("minecraft:water"),
  id("orionstech:crude_oil"),id("minecraft:lava"),id("minecraft:lava"),
  id("orionstech:salt_water"),id("orionstech:salt_water"));}
 private static ResourceLocation id(String id){return ResourceLocation.parse(id);}
 public static ResourceLocation query(long seed,int x,int z,List<ResourceLocation> pool){
  var deposit=MineralChunks.query(seed^SALT,x,z,pool);return deposit==null?null:deposit.ore();
 }
 private FluidDeposits(){}
}
