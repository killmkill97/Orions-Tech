package dev.oriontech.neoforge.drill;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** 인벤토리 없이 탐사 모드 전환과 서버 지도 갱신을 제공한다. */
public final class VeinFinderMenu extends AbstractContainerMenu {
    private final InteractionHand hand;
    private VeinFinderData survey;
    private final java.util.UUID session;
    private final Player owner;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    public VeinFinderMenu(int id,Inventory inv,RegistryFriendlyByteBuf buffer){this(id,inv,buffer.readEnum(InteractionHand.class),buffer.readUUID(),VeinFinderData.read(buffer));}
    public VeinFinderMenu(int id,Inventory inv,InteractionHand hand,java.util.UUID session,VeinFinderData survey){
        super(ModMenus.VEIN_FINDER.get(),id);this.hand=hand;this.survey=survey;this.session=session;owner=inv==null?null:inv.player;
        dimension=owner!=null?owner.level().dimension():survey.overworld()?net.minecraft.world.level.Level.OVERWORLD:null;
    }
    public VeinFinderData survey(){return survey;}
    public boolean receive(java.util.UUID token,VeinFinderData update){if(!session.equals(token))return false;survey=update;return true;}
    public boolean refreshSurvey(net.minecraft.server.level.ServerLevel level,net.minecraft.core.BlockPos pos){
        if(java.util.Objects.equals(dimension,level.dimension())&&survey.centerX()==(pos.getX()>>4)&&survey.centerZ()==(pos.getZ()>>4))return false;
        survey=VeinFinderData.scan(level,pos,survey.fluids());dimension=level.dimension();return true;
    }
    @Override public void broadcastChanges(){
        super.broadcastChanges();
        if(owner instanceof net.minecraft.server.level.ServerPlayer player&&player.containerMenu==this&&stillValid(player)&&refreshSurvey(player.serverLevel(),player.blockPosition()))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,new VeinFinderSync(containerId,session,survey));
    }
    @Override public boolean clickMenuButton(Player player,int button){
        if(button!=0||player.containerMenu!=this||!stillValid(player)||!(player instanceof net.minecraft.server.level.ServerPlayer server))return false;
        survey=VeinFinderData.scan(server.serverLevel(),player.blockPosition(),!survey.fluids());dimension=server.level().dimension();
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(server,new VeinFinderSync(containerId,session,survey));return true;
    }
    @Override public boolean stillValid(Player player){return player.getItemInHand(hand).is(ModItems.VEIN_FINDER.get());}
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}


