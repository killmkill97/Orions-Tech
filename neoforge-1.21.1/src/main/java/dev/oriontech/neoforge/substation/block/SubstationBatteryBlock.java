package dev.oriontech.neoforge.substation.block;

import dev.oriontech.neoforge.machine.PowerTier;
import dev.gridengineering.config.BatteryConfig;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class SubstationBatteryBlock extends Block {
    private final PowerTier tier;

    public SubstationBatteryBlock(BlockBehaviour.Properties properties, PowerTier tier) {
        super(properties);
        this.tier = tier;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        NumberFormat format = NumberFormat.getIntegerInstance(Locale.ROOT);
        tooltipComponents.add(
                Component.translatable(
                        "tooltip.orionstech.substation.capacity",
                        format.format(this.capacity())
                ).withStyle(ChatFormatting.GRAY)
        );
    }

    public long capacity() {
        return capacity(tier);
    }

    public PowerTier tier() { return tier; }

    public static long capacity(PowerTier tier) {
        long scaledVoltage = tier.voltage() * 64L;
        long multiplier = BatteryConfig.capacityVoltageMultiplier();
        return scaledVoltage > Long.MAX_VALUE / multiplier ? Long.MAX_VALUE : scaledVoltage * multiplier;
    }
}
