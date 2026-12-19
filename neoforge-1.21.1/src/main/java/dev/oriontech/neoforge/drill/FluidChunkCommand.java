package dev.oriontech.neoforge.drill;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidChunkCommand {
 public static LiteralArgumentBuilder<CommandSourceStack> command(){return Commands.literal("fluid_chunk").executes(context->{
  var source=context.getSource();var level=source.getLevel();var pos=BlockPos.containing(source.getPosition());int x=pos.getX()>>4,z=pos.getZ()>>4;
  if(!level.dimension().equals(Level.OVERWORLD)){source.sendSuccess(()->Component.translatable("command.orionstech.mineral_chunk.dimension"),false);return 0;}
  var fluid=FluidDepositData.get(level).query(level.getSeed(),x,z);
  if(fluid==null){source.sendSuccess(()->Component.translatable("command.orionstech.fluid_chunk.empty",x,z),false);return 0;}
  var name=new FluidStack(BuiltInRegistries.FLUID.get(fluid),1000).getHoverName();
  source.sendSuccess(()->Component.translatable("command.orionstech.fluid_chunk.found",x,z,name),false);return 1;
 });}
 private FluidChunkCommand(){}
}
