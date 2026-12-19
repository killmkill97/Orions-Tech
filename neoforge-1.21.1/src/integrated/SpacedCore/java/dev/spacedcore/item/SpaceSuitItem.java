package dev.spacedcore.item;

import dev.spacedcore.registry.NFContent;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidActionResult;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import net.neoforged.neoforge.fluids.FluidUtil;

/**
 * A spacesuit armor piece.  The chest plate exposes the oxygen capability;
 * the other three pieces are ordinary armor and cannot store fluid.
 */
public final class SpaceSuitItem extends ArmorItem {
    public static final int OXYGEN_CAPACITY = 16_000;
    private final int oxygenCapacity;

    public SpaceSuitItem(Holder<ArmorMaterial> material, Type type, Item.Properties properties) {
        this(material, type, properties, OXYGEN_CAPACITY);
    }

    public SpaceSuitItem(Holder<ArmorMaterial> material, Type type, Item.Properties properties, int oxygenCapacity) {
        super(material, type, properties.stacksTo(1));
        this.oxygenCapacity = Math.max(0, oxygenCapacity);
    }

    public int oxygenCapacity() {
        return this.oxygenCapacity;
    }

    /**
     * Space suits deliberately have no durability component, but still need to
     * participate in the normal enchanting-table and anvil flow as armor.
     */
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    /** Creates the standard item fluid capability for this stack. */
    public IFluidHandlerItem fluidHandler(ItemStack stack) {
        boolean oxygenTank = getType() == Type.CHESTPLATE;
        return new FluidHandlerItemStack(
                NFContent.SPACE_SUIT_OXYGEN,
                stack,
                oxygenTank ? this.oxygenCapacity : 0
        ) {
            @Override
            public boolean canFillFluidType(FluidStack fluid) {
                return oxygenTank && fluid.is(NFContent.OXYGEN_GAS.fluid().get());
            }

            @Override
            public boolean canDrainFluidType(FluidStack fluid) {
                return oxygenTank && fluid.is(NFContent.OXYGEN_GAS.fluid().get());
            }
        };
    }

    /** Allows the worn piece to be filled or emptied by any adjacent fluid handler. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        var blockHandler = FluidUtil.getFluidHandler(
                context.getLevel(), context.getClickedPos(), context.getClickedFace()
        );
        if (blockHandler.isPresent() && context.getPlayer() != null) {
            ItemStack held = context.getItemInHand();
            FluidActionResult result = FluidUtil.tryFillContainer(
                    held, blockHandler.get(), Integer.MAX_VALUE, context.getPlayer(), true
            );
            if (!result.isSuccess()) {
                result = FluidUtil.tryEmptyContainer(
                        held, blockHandler.get(), Integer.MAX_VALUE, context.getPlayer(), true
                );
            }
            if (result.isSuccess()) {
                context.getPlayer().setItemInHand(context.getHand(), result.getResult());
                return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
            }
        }
        return super.useOn(context);
    }

    /** Returns the oxygen amount stored by this suit piece. */
    public static int oxygenAmount(ItemStack stack) {
        if (!(stack.getItem() instanceof SpaceSuitItem suit) || suit.getType() != Type.CHESTPLATE) {
            return 0;
        }
        SimpleFluidContent content = stack.getOrDefault(NFContent.SPACE_SUIT_OXYGEN, SimpleFluidContent.EMPTY);
        return content.is(NFContent.OXYGEN_GAS.fluid().get()) ? content.getAmount() : 0;
    }

    /** Drains oxygen directly for the life-support tick without capability churn. */
    public static int drainOxygen(ItemStack stack, int amount) {
        if (amount <= 0 || !(stack.getItem() instanceof SpaceSuitItem)) {
            return 0;
        }
        SpaceSuitItem suit = (SpaceSuitItem) stack.getItem();
        FluidStack drained = suit.fluidHandler(stack).drain(amount, IFluidHandler.FluidAction.EXECUTE);
        return drained.getAmount();
    }

    /** Fills the chest plate's oxygen tank directly from a life-support source. */
    public static int fillOxygen(ItemStack stack, int amount) {
        if (amount <= 0 || !(stack.getItem() instanceof SpaceSuitItem suit)
                || suit.getType() != Type.CHESTPLATE) {
            return 0;
        }
        FluidStack oxygen = new FluidStack(NFContent.OXYGEN_GAS.fluid().get(), amount);
        return suit.fluidHandler(stack).fill(oxygen, IFluidHandler.FluidAction.EXECUTE);
    }

    /** Transfers oxygen from a tank into a new chestplate stack for the block interaction. */
    public static ItemStack fillFromTank(ItemStack chest, IFluidHandler source) {
        if (source == null || !(chest.getItem() instanceof SpaceSuitItem suit)
                || suit.getType() != Type.CHESTPLATE) {
            return ItemStack.EMPTY;
        }
        int stored = oxygenAmount(chest);
        int remaining = suit.oxygenCapacity() - stored;
        if (remaining <= 0) {
            return ItemStack.EMPTY;
        }
        FluidStack request = new FluidStack(NFContent.OXYGEN_GAS.fluid().get(), remaining);
        FluidStack available = source.drain(request, IFluidHandler.FluidAction.SIMULATE);
        if (!available.is(request.getFluid()) || available.getAmount() <= 0) {
            return ItemStack.EMPTY;
        }
        FluidStack extracted = source.drain(
                request.copyWithAmount(Math.min(remaining, available.getAmount())),
                IFluidHandler.FluidAction.EXECUTE);
        if (!extracted.is(request.getFluid()) || extracted.getAmount() <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack filled = chest.copy();
        filled.set(NFContent.SPACE_SUIT_OXYGEN,
                SimpleFluidContent.copyOf(request.copyWithAmount(stored + Math.min(remaining, extracted.getAmount()))));
        return filled;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        if (getType() == Type.CHESTPLATE) {
            tooltipComponents.add(Component.translatable(
                    "tooltip.spaced_core.space_suit.oxygen",
                    oxygenAmount(stack),
                    this.oxygenCapacity
            ).withStyle(ChatFormatting.AQUA));
        }
    }
}
