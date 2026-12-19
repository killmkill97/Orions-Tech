package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.registries.DeferredItem;
import java.util.*;

/** 세대의 시작 전압 + 단계로 회로 티어를 결정한다. 같은 티어의 회로는 공통 재료다. */
public final class ModCircuits {
    public enum Generation {
        // 등록 ID는 기존 월드와 호환되게 유지한다. 표시/텍스처 세대명은 Basic/Integrated/Nano다.
        ADVANCED("advanced",PowerTier.LV), NANO("nano",PowerTier.MV), PICO("pico",PowerTier.HV);
        private final String id;private final PowerTier start;
        Generation(String id,PowerTier start){this.id=id;this.start=start;}
        public String id(){return id;}
        public PowerTier tier(int stage){if(stage<1||stage>4)throw new IllegalArgumentException("Invalid circuit stage");return PowerTier.values()[start.ordinal()+stage-1];}
    }
    public record Circuit(Generation generation,int stage,PowerTier tier,DeferredItem<Item> item){}
    public static final List<Circuit> CIRCUITS=create();
    public static final DeferredItem<Item> ADVANCED_CHIP=CIRCUITS.getFirst().item();
    public static final DeferredItem<Item> ADVANCED_MODULE=CIRCUITS.get(1).item();
    private static List<Circuit> create(){
        var result=new ArrayList<Circuit>();
        for(var generation:Generation.values())for(int stage=1;stage<=4;stage++){
            var tier=generation.tier(stage);
            DeferredItem<Item> item=ModItems.ITEMS.register(generation.id()+stage,()->new CircuitItem(tier));
            result.add(new Circuit(generation,stage,tier,item));
        }
        ModItems.ITEMS.addAlias(ResourceLocation.parse("orionstech:basic_s0_circuit"),result.getFirst().item().getId());
        return List.copyOf(result);
    }
    public static TagKey<Item> tag(PowerTier tier){return TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("c","circuits/"+tier.label().toLowerCase(Locale.ROOT)));}
    public static ProcessingRecipe.ItemInput ingredient(PowerTier tier,int count){
        // 처리 판정과 EMI 모두 리로드된 전압 태그만 사용한다.
        return new ProcessingRecipe.ItemInput(List.of(),List.of(tag(tier)),count);
    }
    private static final class CircuitItem extends Item {
        private final PowerTier tier;
        CircuitItem(PowerTier tier){super(new Properties());this.tier=tier;}
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
            var color=switch(tier){case LV->ChatFormatting.GRAY;case MV->ChatFormatting.AQUA;case HV->ChatFormatting.GOLD;case EV->ChatFormatting.DARK_PURPLE;case IV->ChatFormatting.BLUE;case LUV->ChatFormatting.LIGHT_PURPLE;};
            lines.add(Component.translatable("tooltip.orionstech.circuit.tier",tier.label()).withStyle(color));
        }
    }
    public static void initialize(){}
    private ModCircuits(){}
}
