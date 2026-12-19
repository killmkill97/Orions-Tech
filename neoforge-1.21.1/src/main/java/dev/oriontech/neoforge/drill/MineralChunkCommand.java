package dev.oriontech.neoforge.drill;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public final class MineralChunkCommand {
    public static LiteralArgumentBuilder<CommandSourceStack> command(){return Commands.literal("mineral_chunk").executes(context->{
        var source=context.getSource();var level=source.getLevel();var pos=BlockPos.containing(source.getPosition());int x=pos.getX()>>4,z=pos.getZ()>>4;
        if(!level.dimension().equals(Level.OVERWORLD)){source.sendSuccess(()->Component.translatable("command.orionstech.mineral_chunk.dimension"),false);return 0;}
        var deposit=MineralChunkData.get(level).query(level.getSeed(),x,z);
        if(deposit==null){source.sendSuccess(()->Component.translatable("command.orionstech.mineral_chunk.empty",x,z),false);return 0;}
        var item=BuiltInRegistries.ITEM.get(deposit.ore());Component name=item==Items.AIR?Component.literal(deposit.ore().toString()):item.getDescription();
        source.sendSuccess(()->Component.translatable("command.orionstech.mineral_chunk.found",x,z,name,Component.translatable(deposit.density().translation())),false);return 1;
    });}
    private MineralChunkCommand(){}
}
