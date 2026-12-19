package dev.oriontech.neoforge.suspensor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.*;

/** 원래 스텝 높이를 덮어쓰지 않고 장치 소유의 임시 속성 수정자만 관리한다. */
public final class SuspensorStepAssist {
    public static final ResourceLocation ID=ResourceLocation.parse("orionstech:suspensor_step_assist");
    private SuspensorStepAssist(){}
    public static void update(AttributeInstance attribute,boolean enabled,int selected){
        if(attribute==null)return;
        int height=Math.clamp(selected,0,4);
        double addition=enabled&&height>0?Math.max(0,height-attribute.getBaseValue()):0;
        var previous=attribute.getModifier(ID);
        if(addition==0){if(previous!=null)attribute.removeModifier(ID);return;}
        if(previous==null||previous.amount()!=addition)attribute.addOrUpdateTransientModifier(new AttributeModifier(ID,addition,AttributeModifier.Operation.ADD_VALUE));
    }
}
