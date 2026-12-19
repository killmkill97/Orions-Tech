package dev.oriontech.neoforge.client;
import dev.oriontech.neoforge.transformer.TransformerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.core.Direction;
public final class TransformerScreen extends AbstractContainerScreen<TransformerMenu>{
 public TransformerScreen(TransformerMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=300;imageHeight=164;}
 protected void renderBg(GuiGraphics g,float p,int mx,int my){ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);}
 protected void renderLabels(GuiGraphics g,int mx,int my){
  int color=0xFF404040;g.drawString(font,title,10,9,color,false);
  g.drawString(font,Component.translatable(menu.value(0)>0?"message.orionstech.transformer.up":"message.orionstech.transformer.down"),10,30,color,false);
  var input=Component.translatable("direction.orionstech."+Direction.from3DDataValue((int)menu.value(1)).getName());var output=Component.translatable("direction.orionstech."+Direction.from3DDataValue((int)menu.value(2)).getName());
  g.drawString(font,Component.translatable("screen.orionstech.transformer.input",input,menu.value(3),menu.value(5)),10,49,color,false);
  g.drawString(font,Component.translatable("screen.orionstech.transformer.output",output,menu.value(4),menu.value(6)),10,67,color,false);
  g.drawString(font,Component.translatable("screen.orionstech.generator.energy",menu.value(7),menu.value(8)),10,85,color,false);
  g.drawString(font,Component.translatable("screen.orionstech.transformer.flow",menu.value(9),menu.value(10)),10,103,color,false);
  g.drawString(font,Component.translatable(menu.value(11)>0?"screen.orionstech.transformer.adjacent":"screen.orionstech.transformer.hint"),10,123,color,false);
 }
}
