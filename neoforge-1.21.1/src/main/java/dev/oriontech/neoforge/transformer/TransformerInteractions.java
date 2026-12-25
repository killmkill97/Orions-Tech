package dev.oriontech.neoforge.transformer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.InteractionResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 일반 렌치는 출력면, 웅크린 렌치는 모드. 설정 동작은 도구 내구도를 소모하지 않는다. */
public final class TransformerInteractions {
 private static final TagKey<Item> WRENCH=TagKey.create(Registries.ITEM,ResourceLocation.parse("c:tools/wrench")),WRENCHES=TagKey.create(Registries.ITEM,ResourceLocation.parse("c:wrenches")),OT_WRENCH=TagKey.create(Registries.ITEM,ResourceLocation.parse("orionstech:tools/wrench"));
 public static void interact(PlayerInteractEvent.RightClickBlock e){
  var device=e.getLevel().getBlockEntity(e.getPos());
  if(!(device instanceof TransformerBlockEntity) && !(device instanceof dev.oriontech.neoforge.diode.DiodeBlockEntity)
          && !(device instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity)
          && !(device instanceof dev.oriontech.neoforge.grid.GridController.Node))return;
  var player=e.getEntity();var held=player.getItemInHand(e.getHand());
  if(held.is(WRENCH)||held.is(WRENCHES)||held.is(OT_WRENCH)){
   if(device instanceof dev.oriontech.neoforge.grid.GridController.Node && !player.isShiftKeyDown())return;
   if(player.isSpectator()||!player.mayBuild()||!player.mayUseItemAt(e.getPos(),e.getFace(),held))return;
   e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
   if(!e.getLevel().isClientSide){
    if(device instanceof dev.oriontech.neoforge.grid.GridController.Node node){
     node.toggle(e.getFace());
     player.displayClientMessage(Component.translatable(node.inputFace(e.getFace()) ?
             "message.orionstech.grid_controller.input" : "message.orionstech.grid_controller.output"),true);
     return;
    }
    if(device instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity buffer){
     buffer.setCurrentStep(buffer.currentStep()+(player.isShiftKeyDown()?-1:1));
     player.displayClientMessage(Component.translatable("message.orionstech.battery_buffer.limit",buffer.amps()),true);
     return;
    }
    if(device instanceof dev.oriontech.neoforge.diode.DiodeBlockEntity diode){
     diode.adjust(player.isShiftKeyDown());
     player.displayClientMessage(Component.translatable("message.orionstech.diode.output",diode.getOutputAmps()),true);
     return;
    }
    var be=(TransformerBlockEntity)device;
    if(player.isShiftKeyDown()){be.toggleMode();player.displayClientMessage(Component.translatable(be.stepUp()?"message.orionstech.transformer.up":"message.orionstech.transformer.down"),true);}
    else if(!be.setOutput(e.getHitVec().getDirection()))player.displayClientMessage(Component.translatable("message.orionstech.transformer.same_face"),true);
    else player.displayClientMessage(Component.translatable("message.orionstech.generator.output",Component.translatable("direction.orionstech."+be.output().getName())),true);
   }return;
  }
  if(!(device instanceof TransformerBlockEntity be))return;
  if(!dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(e)){e.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);return;}
  e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
  if(player instanceof ServerPlayer server)server.openMenu(be,b->b.writeBlockPos(e.getPos()));
 }
 private TransformerInteractions(){}
}

