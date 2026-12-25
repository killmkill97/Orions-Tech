package dev.oriontech.neoforge.recipeeditor;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.registries.RegisterEvent;
import dev.oriontech.neoforge.machine.MachineKind;

@EventBusSubscriber(modid="orionstech", bus=EventBusSubscriber.Bus.MOD)
public final class EditorMenu extends AbstractContainerMenu {
    static final String PROJECT = System.getProperty("orionstech.recipeEditorProject");
    static final MenuType<EditorMenu> TYPE = new MenuType<>(EditorMenu::new, FeatureFlags.DEFAULT_FLAGS);
    static final int INPUT = 0, OUTPUT = 9, FLUID_IN = 19, FLUID_OUT = 23, SIZE = 28;
    final SimpleContainer samples = new SimpleContainer(SIZE);
    boolean showSlots = true;
    private int inputs=9, outputs=1, fluidInputs, fluidOutputs;
    static final int RETURN_SAMPLE=64;

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        if (!FMLEnvironment.production && PROJECT != null)
            event.register(Registries.MENU, ResourceLocation.parse("orionstech:dev_recipe_editor"), () -> TYPE);
    }

    EditorMenu(int id, Inventory inventory) {
        super(TYPE, id);
        for (int i=0; i<9; i++) sample(i, 9+i%3*18, 38+i/3*18);
        for (int i=0; i<10; i++) sample(OUTPUT+i, 105+i%5*18, 38+i/5*18);
        for (int i=0; i<FLUID_OUT-FLUID_IN; i++) {
            sample(FLUID_IN+i, 9+i*18, 101);
        }
        for (int i=0; i<SIZE-FLUID_OUT; i++) sample(FLUID_OUT+i, 105+i*18, 101);
        for (int row=0; row<3; row++) for (int col=0; col<9; col++)
            visibleSlot(inventory, 9+row*9+col, 9+col*18, 132+row*18);
        for (int col=0; col<9; col++) visibleSlot(inventory, col, 9+col*18, 189);
    }

    private void sample(int i,int x,int y) { visibleSlot(samples,i,x,y); }
    private void visibleSlot(net.minecraft.world.Container storage,int i,int x,int y) {
        addSlot(new Slot(storage,i,x,y) {
            @Override public boolean isActive() { return showSlots && (storage!=samples || hasItem() || acceptsSample(i)); }
            @Override public boolean mayPlace(ItemStack stack) {
                if(storage!=samples)return true;
                if(!acceptsSample(i))return false;
                return i<FLUID_IN || net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(stack.copyWithCount(1)).isPresent();
            }
        });
    }

    private boolean acceptsSample(int i) {
        if (i<OUTPUT) return i<inputs;
        if (i<FLUID_IN) return i-OUTPUT<outputs;
        if (i<FLUID_OUT) return i-FLUID_IN<fluidInputs;
        return i-FLUID_OUT<fluidOutputs;
    }

    @Override public boolean clickMenuButton(Player player,int index) {
        if(index>=RETURN_SAMPLE && index<RETURN_SAMPLE+SIZE){
            int slot=index-RETURN_SAMPLE;
            var stack=samples.removeItemNoUpdate(slot);
            if(!player.level().isClientSide && !stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack);
            return true;
        }
        if (index<0 || index>=RecipeForm.TYPES.size()) return false;
        String type=RecipeForm.TYPES.get(index);
        if (type.equals(RecipeForm.FURNACE) || type.equals(RecipeForm.SHAPED) || type.equals(RecipeForm.SHAPELESS)) {
            inputs=type.equals(RecipeForm.FURNACE)?1:9;
            outputs=1;
            fluidInputs=fluidOutputs=0;
        } else if (type.equals(RecipeForm.TOWER)) {
            inputs=outputs=0; fluidInputs=1; fluidOutputs=SIZE-FLUID_OUT;
        } else if (type.equals(RecipeForm.VACUUM)) {
            inputs=outputs=fluidInputs=fluidOutputs=1;
        } else if (type.equals(RecipeForm.LCR) || type.equals(RecipeForm.EBF) || type.equals(RecipeForm.TMC)) {
            inputs=OUTPUT; outputs=FLUID_IN-OUTPUT; fluidInputs=FLUID_OUT-FLUID_IN; fluidOutputs=SIZE-FLUID_OUT;
        } else {
            var kind=MachineKind.valueOf(type.toUpperCase(java.util.Locale.ROOT));
            inputs=kind.recipeItemInputs(); outputs=kind==MachineKind.ROCK_GENERATOR?1:kind.itemOutputs()==0?0:kind.itemOutputs()+5;
            fluidInputs=kind.recipeFluidInputs(); fluidOutputs=kind.fluidOutputs();
        }
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player,int i) {
        var slot=getSlot(i);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var before=stack.copy();
        if (!(i<SIZE ? moveItemStackTo(stack,SIZE,slots.size(),true) : moveItemStackTo(stack,0,SIZE,false)))
            return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        return before;
    }

    @Override public boolean stillValid(Player player) { return true; }
    @Override public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) clearContainer(player,samples);
    }
}

