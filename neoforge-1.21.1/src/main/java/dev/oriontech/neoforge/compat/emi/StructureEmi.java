package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiFavorite;
import dev.emi.emi.runtime.EmiFavorites;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.screen.WidgetGroup;
import dev.kmutliblock.registry.ApiContent;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.multiblock.StructureSync;
import dev.oriontech.neoforge.multiblock.StructureSync.Plan;
import dev.oriontech.neoforge.substation.Substation;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

final class StructureEmi implements EmiRecipe {
    private final EmiRecipeCategory category;
    private final List<Plan> plans;
    private final List<Block> tiers;
    private StructureWidget preview;

    StructureEmi(EmiRecipeCategory category,List<Plan> plans,List<Block> tiers){
        this.category=category;
        this.plans=plans;
        this.tiers=tiers;
    }
    List<Plan> plans(){return plans;}
    List<Block> tiers(){return tiers;}

    private EmiFavorite favorite(){
        for(var f:EmiFavorites.favorites)
            if(f.getRecipe()!=null && getId().equals(f.getRecipe().getId())) return f;
        return null;
    }

    boolean bookmarked(){return favorite()!=null;}

    void toggleBookmark(int variant,int tier){
        var current=favorite();
        if(current==null){
            StructureBookmarks.save(this,variant,tier);
            preview=null;
            EmiFavorites.addFavorite(getOutputs().getFirst(),this);
        }else EmiFavorites.addFavorite(current);
        EmiScreenManager.repopulatePanels(SidebarType.FAVORITES);
    }
    static final int WIDTH=176;

    static void register(EmiRegistry registry) {
        var data=StructureSync.client;
        if(data.plans().isEmpty()) return;
        var icon=EmiStack.of(ApiContent.MULTIBLOCK_CONSTRUCTION_TERMINAL.get());
        var category=new EmiRecipeCategory(ResourceLocation.parse("orionstech:multiblock_structure"),icon);
        registry.addCategory(category);
        registry.addWorkstation(category,icon);
        var machines=new LinkedHashMap<ResourceLocation,List<Plan>>();
        for(var plan:data.plans()) machines.computeIfAbsent(plan.id(),k->new ArrayList<>()).add(plan);
        for(var plans:machines.values()) {
            var palette=plans.getFirst().palette();
            List<Block> tiers=List.of();
            if(palette.contains(Substation.lvBattery()))
                tiers=Arrays.stream(PowerTier.values()).map(Substation::battery).toList();
            else if (dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID.equals(plans.getFirst().id()))
                tiers = dev.oriontech.neoforge.registry.ModRotors.HOLDERS.values().stream().map(h -> (Block)h.get()).toList();
            else if(!data.coils().isEmpty() && palette.contains(data.coils().getFirst()))
                tiers=data.coils();
            registry.addRecipe(new StructureEmi(category,List.copyOf(plans),tiers));
        }
    }

    @Override public EmiRecipeCategory getCategory(){return category;}
    @Override public ResourceLocation getId(){return plans.getFirst().id().withPrefix("/multiblock_structure/");}
    @Override public List<EmiStack> getOutputs(){return List.of(EmiStack.of(plans.getFirst().controller()));}
    @Override public List<EmiIngredient> getInputs(){
        var materials=new LinkedHashSet<Block>();
        for(var p:plans) materials.addAll(p.palette());
        materials.addAll(tiers);
        materials.remove(Blocks.AIR);
        materials.remove(Block.byItem(plans.getFirst().controller().getItem()));
        return materials.stream().filter(b->b.asItem()!=net.minecraft.world.item.Items.AIR)
                .<EmiIngredient>map(EmiStack::of).toList();
    }
    @Override public boolean supportsRecipeTree(){return false;}
    @Override public boolean hideCraftable(){return true;}
    @Override public int getDisplayWidth(){return WIDTH;}
    @Override public int getDisplayHeight(){
        int screen=net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int available=Math.min(dev.emi.emi.config.EmiConfig.maximumRecipeScreenHeight,
                screen-52-dev.emi.emi.config.EmiConfig.verticalMargin);
        return Math.clamp(available-70,96,184);
    }
    @Override public void addWidgets(WidgetHolder holder){
        if(holder instanceof WidgetGroup) {
            if(bookmarked()) holder.add(new StructureWidget(this,holder.getHeight(),false,
                    StructureBookmarks.variant(this),StructureBookmarks.tier(this)));
            else holder.add(new StructureWidget(this,holder.getHeight()));
        }
        else {
            // EMI rebuilds its tooltip holder every frame. Reuse the complete, non-interactive view.
            if(preview==null || preview.getBounds().height()!=holder.getHeight())
                preview=new StructureWidget(this,holder.getHeight(),true,
                        StructureBookmarks.variant(this),StructureBookmarks.tier(this));
            holder.add(preview);
        }
        holder.addSlot(getOutputs().getFirst(),4,3).recipeContext(this);
    }
}
