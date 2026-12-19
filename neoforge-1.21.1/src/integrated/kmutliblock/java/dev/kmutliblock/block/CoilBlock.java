package dev.kmutliblock.block;

import dev.kmutliblock.coil.CoilTier;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Material-tinted coil block.
 *
 * <p>The generated model uses tint index 0 for the coil layer and tint index 1
 * for the iron-frame overlay. Active coils keep the same model and blend both
 * tints with a warm glow color on the client.</p>
 */
public final class CoilBlock extends Block {
    public static final BooleanProperty ACTIVE = BlockStateProperties.LIT;
    private final String materialId;
    private final String materialSymbol;
    private final int tintColor;

    public CoilBlock(Properties properties, String materialId, String materialSymbol, int tintColor) {
        super(properties);
        this.materialId = materialId;
        this.materialSymbol = materialSymbol;
        this.tintColor = tintColor;
        this.registerDefaultState(this.stateDefinition.any().setValue(ACTIVE, false));
    }

    public String materialId() {
        return this.materialId;
    }

    public int tintColor() {
        return this.tintColor;
    }

    public int tierIndex() {
        return CoilTier.indexOf(this.materialId);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        tooltipComponents.add(Component.literal(this.materialSymbol).withStyle(ChatFormatting.YELLOW));
        tooltipComponents.add(Component.translatable(
                "tooltip.kmutliblock.coil.tier",
                this.tierIndex() + 1
        ).withStyle(ChatFormatting.GRAY));
    }
}
