package dev.oriontech.neoforge.drill;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class VeinFinderItem extends Item {
    public VeinFinderItem(Properties properties){super(properties);}
    private static void open(Level level,Player player,InteractionHand hand){
        if(player instanceof ServerPlayer server){var result=VeinFinderData.scan((ServerLevel)level,player.blockPosition());var session=java.util.UUID.randomUUID();
            server.openMenu(new SimpleMenuProvider((id,inv,p)->new VeinFinderMenu(id,inv,hand,session,result),Component.translatable("item.orionstech.vein_finder")),buffer->{buffer.writeEnum(hand);buffer.writeUUID(session);result.write(buffer);});
        }
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){open(level,player,hand);return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);}
    @Override public InteractionResult useOn(UseOnContext context){if(context.getPlayer()==null)return InteractionResult.PASS;open(context.getLevel(),context.getPlayer(),context.getHand());return InteractionResult.sidedSuccess(context.getLevel().isClientSide);}
}
