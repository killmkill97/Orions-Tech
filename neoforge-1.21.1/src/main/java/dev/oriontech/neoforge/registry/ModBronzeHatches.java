package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.FluidHatchBlock;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import java.util.List;

/** 청동 외장과 제한된 용도를 갖는 실제 Kmutliblock 유체 해치. */
public final class ModBronzeHatches {
    public record Hatch(PartRole role,DeferredBlock<FluidHatchBlock> block,DeferredItem<BlockItem> item){}
    public static final List<Hatch> HATCHES=List.of(register("bronze_fluid_input_hatch",PartRole.FLUID_INPUT),register("bronze_fluid_output_hatch",PartRole.FLUID_OUTPUT));
    private static Hatch register(String id,PartRole role){
        var block=ModBlocks.BLOCKS.register(id,()->new FluidHatchBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),NFVoltageTier.LV,role));
        DeferredItem<BlockItem> item=ModItems.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()){
            @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag){
                super.appendHoverText(stack,context,lines,flag);
                lines.add(Component.translatable("tooltip.orionstech.bronze_hatch.allowed").withStyle(ChatFormatting.GOLD));
                lines.add(Component.translatable("tooltip.orionstech.bronze_hatch.restricted").withStyle(ChatFormatting.GRAY));
            }
        });
        return new Hatch(role,block,item);
    }
    public static boolean isBronze(Block block){return HATCHES.stream().anyMatch(h->h.block().isBound()&&h.block().get()==block);}
    public static void initialize(){}
    public static void capabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event){
        // 외부 BE 타입의 원래 validBlocks에는 OT가 등록한 블록이 포함되지 않는다.
        event.registerBlock(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
            (level,pos,state,be,side)->be instanceof dev.kmutliblock.block.entity.FluidHatchBlockEntity hatch?hatch.getFluidHandler(side):null,
            HATCHES.stream().map(h->h.block().get()).toArray(Block[]::new));
    }
    private ModBronzeHatches(){}
}
