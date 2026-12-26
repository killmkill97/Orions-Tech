package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.TagEmiIngredient;
import dev.oriontech.neoforge.drone.DispatchRules;
import dev.oriontech.neoforge.drone.DroneScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.emi.api.widget.SlotWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.client.FluidTooltip;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModPetroleum;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.emi.emi.api.widget.Bounds;
import dev.oriontech.neoforge.client.MachineProgress;
import dev.oriontech.neoforge.client.VoltageMachineScreen;
import dev.oriontech.neoforge.client.SlotFilterClient;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.registry.ModLargeElectrolyzer;
import dev.oriontech.neoforge.machine.MachineRecipe;
import dev.oriontech.neoforge.machine.MachineRecipes;
import dev.oriontech.neoforge.OrionTechNeoForge;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

import java.util.List;

/** Kmutliblock 커스텀 처리 훅으로 실행되는 레시피의 EMI 표시. */
@EmiEntrypoint
public final class OrionTechEmiPlugin implements EmiPlugin {
    private static final EmiStack CONTROLLER = EmiStack.of(ModItems.STEAM_FURNACE_CONTROLLER_ITEM.get());
    private static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(
            ResourceLocation.fromNamespaceAndPath("orionstech", "steam_furnace"), CONTROLLER);
    private static final EmiStack BENDER = EmiStack.of(ModItems.LV_BENDER.get());
    private static final EmiStack WIREMILL = EmiStack.of(ModItems.LV_WIREMILL.get());
    private static final EmiRecipeCategory BENDER_CATEGORY = new EmiRecipeCategory(
            ResourceLocation.fromNamespaceAndPath("orionstech", "lv_bender"), BENDER);
    private static final EmiRecipeCategory WIREMILL_CATEGORY = new EmiRecipeCategory(
            ResourceLocation.fromNamespaceAndPath("orionstech", "lv_wiremill"), WIREMILL);
    private static final EmiStack BOILER = EmiStack.of(dev.oriontech.neoforge.registry.ModBoilers.ITEM.get());
    private static final EmiRecipeCategory BOILER_CATEGORY = new EmiRecipeCategory(
            ResourceLocation.fromNamespaceAndPath("orionstech", "boiler"), BOILER);
    private static final EmiStack STEEL_BOILER = EmiStack.of(dev.oriontech.neoforge.registry.ModBoilers.STEEL_ITEM.get());
    private static final EmiRecipeCategory STEEL_BOILER_CATEGORY = new EmiRecipeCategory(ResourceLocation.parse("orionstech:steel_boiler"),STEEL_BOILER);

    @Override public void initialize(dev.emi.emi.api.EmiInitRegistry registry) { AsteroidEmi.initialize(registry); }

    @Override
    public void register(EmiRegistry registry) { registry.removeRecipes(recipe->recipe instanceof dev.emi.emi.recipe.EmiCookingRecipe&&recipe.getInputs().stream().flatMap(i->i.getEmiStacks().stream()).anyMatch(stack->dev.oriontech.neoforge.recipe.MetalDustSmelting.blocked(stack.getItemStack(),true)));
        MachineFillHandler.register(registry);
        CoolantEmi.register(registry);
        registry.addGenericExclusionArea((screen, add) -> {
            var lock = SlotFilterClient.filterBounds(screen);
            if (lock != null) add.accept(new Bounds(lock.left()-1, lock.top()-1, lock.width()+2, lock.height()+2));
            var clear = SlotFilterClient.clearBounds(screen);
            if (clear != null) add.accept(new Bounds(clear.left()-1, clear.top()-1, clear.width()+2, clear.height()+2));
            if (screen instanceof VoltageMachineScreen<?> machine) {
                var panel = machine.voltageBounds();
                add.accept(new Bounds(panel.left()-1, panel.top()-1, panel.width()+2, panel.height()+2));
            }
        });
        registry.addDragDropHandler(dev.oriontech.neoforge.client.MeDeviceScreen.class,(screen,ingredient,x,y)->{for(var stack:ingredient.getEmiStacks()){if(stack.getKey() instanceof net.minecraft.world.level.material.Fluid fluid){var f=new net.neoforged.neoforge.fluids.FluidStack(fluid,1);f.applyComponents(stack.getComponentChanges());if(screen.dropGhost(dev.oriontech.neoforge.me.MeKey.of(f),x,y))return true;}else if(!stack.getItemStack().isEmpty()&&screen.dropGhost(dev.oriontech.neoforge.me.MeKey.of(stack.getItemStack()),x,y))return true;}return false;});
        registry.addGenericDragDropHandler((screen,ingredient,x,y)->{
            if(!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container))return false;
            if (screen instanceof dev.kmutliblock.client.FluidHatchScreen hatch && hatch.isOutputHatch()
                    && hatch.isMouseOverFilter(x, y)) {
                for (var stack : ingredient.getEmiStacks()) {
                    var fluid = stack.getKey() instanceof net.minecraft.world.level.material.Fluid value ? value
                            : net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(stack.getItemStack())
                                    .map(net.neoforged.neoforge.fluids.FluidStack::getFluid)
                                    .orElse(net.minecraft.world.level.material.Fluids.EMPTY);
                    if (fluid != net.minecraft.world.level.material.Fluids.EMPTY) {
                        hatch.setFilterFromRecipeViewer(fluid);
                        return true;
                    }
                }
                return false;
            }
            for(var stack:ingredient.getEmiStacks()){
                if(stack.getKey() instanceof net.minecraft.world.level.material.Fluid fluid){var ghost=new net.neoforged.neoforge.fluids.FluidStack(fluid,1);ghost.applyComponents(stack.getComponentChanges());if(dev.oriontech.neoforge.client.FluidSlotFilterClient.drop(container,ghost,x,y))return true;}
                else if(!stack.getItemStack().isEmpty()){
                    if(dev.oriontech.neoforge.client.SlotFilterClient.drop(container,stack.getItemStack(),x,y))return true;
                    var fluid=net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(stack.getItemStack()).orElse(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
                    if(dev.oriontech.neoforge.client.FluidSlotFilterClient.drop(container,fluid,x,y))return true;
                }
            }
            return false;
        });
        registry.addScreenBoundsProvider(DroneScreen.class, screen -> screen.getMenu().slots.isEmpty()
                ? Bounds.EMPTY : new Bounds(screen.getGuiLeft(), screen.getGuiTop(), screen.getXSize(), screen.getYSize()));
        registry.addDragDropHandler(DroneScreen.class, (screen, ingredient, x, y) -> {
            long amount = ingredient.getAmount();
            if (ingredient instanceof TagEmiIngredient tag) {
                boolean fluid = tag.key.registry().equals(Registries.FLUID);
                if (!fluid && !tag.key.registry().equals(Registries.ITEM)) return false;
                return screen.dropResource(new DispatchRules.Resource(fluid, tag.key.location(), true),
                        fluid && amount <= 1 ? 1000 : amount, x, y);
            }
            for (var stack : ingredient.getEmiStacks()) {
                if (stack.getKey() instanceof net.minecraft.world.level.material.Fluid fluid)
                    return screen.dropResource(new DispatchRules.Resource(true, BuiltInRegistries.FLUID.getKey(fluid)),
                            amount <= 1 ? 1000 : amount, x, y);
                if (!stack.getItemStack().isEmpty())
                    return screen.dropResource(new DispatchRules.Resource(false,
                            BuiltInRegistries.ITEM.getKey(stack.getItemStack().getItem())), amount, x, y);
            }
            return false;
        });
        // The stock editor uses ghost slots, so EMI cannot infer the container bounds.
        registry.addScreenBoundsProvider(dev.oriontech.neoforge.client.ControlScreen.class,screen->
                screen.getMenu().stock==null?dev.emi.emi.api.widget.Bounds.EMPTY:
                new dev.emi.emi.api.widget.Bounds(screen.getGuiLeft(),screen.getGuiTop(),screen.getXSize(),screen.getYSize()));
        registry.addDragDropHandler(dev.oriontech.neoforge.client.ControlScreen.class,(screen,ingredient,x,y)->{
            for(var stack:ingredient.getEmiStacks())
                if(screen.dropStock(stack.getItemStack(),stack.getKey() instanceof net.minecraft.world.level.material.Fluid f?f:null,x,y))return true;
            return false;
        });
        registry.addDragDropHandler(dev.oriontech.neoforge.client.RobotArmScreen.class,(screen,ingredient,x,y)->{
            for(var stack:ingredient.getEmiStacks()) {
                if(stack.getKey() instanceof net.minecraft.world.level.material.Fluid fluid) {
                    if(screen.dropFluid(new net.neoforged.neoforge.fluids.FluidStack(fluid,1),x,y))return true;
                } else if(!stack.getItemStack().isEmpty() && screen.dropGhost(stack.getItemStack(),x,y))return true;
            }
            return false;
        });
        registry.addDragDropHandler(dev.oriontech.neoforge.client.TrashScreen.class,(screen,ingredient,x,y)->{
            for(var stack:ingredient.getEmiStacks()){
                if(stack.getKey() instanceof net.minecraft.world.level.material.Fluid fluid){if(screen.dropFluid(new net.neoforged.neoforge.fluids.FluidStack(fluid,1),x,y))return true;}
                else if(!stack.getItemStack().isEmpty()&&screen.dropItem(stack.getItemStack(),x,y))return true;
            }
            return false;
        });
        registry.removeRecipes(recipe->{
            if(!(recipe instanceof dev.emi.emi.recipe.EmiCookingRecipe) || recipe.getId()==null || recipe.getOutputs().isEmpty())return false;
            var nativeRecipe=registry.getRecipeManager().byKey(recipe.getId()).orElse(null);
            if(nativeRecipe!=null && nativeRecipe.value() instanceof dev.oriontech.neoforge.recipe.OreCookingRecipes.Conditional ore)return !ore.enabled(true);
            var output=recipe.getOutputs().getFirst().getItemStack();
            return recipe.getInputs().stream().flatMap(i->i.getEmiStacks().stream()).anyMatch(s->!dev.oriontech.neoforge.recipe.OreCookingRecipes.permitsOutput(s.getItemStack(),output,true));
        });
        for (var product : ModPetroleum.PRODUCTS) {
            List<String> aliases = switch (product.id()) {
                case "styrene_butadiene_rubber" -> List.of("sbr");
                case "polyethylene" -> List.of("pe");
                case "polypropylene" -> List.of("pp");
                case "polytetrafluoroethylene" -> List.of("테플론", "Teflon", "PTFE");
                default -> List.of();
            };
            for (String alias : aliases) {
                var name = Component.literal(alias);
                registry.addAlias(EmiStack.of(product.fluid().get()), name);
                registry.addAlias(EmiStack.of(product.bucket().get()), name);
                if (product == ModPetroleum.SBR) {
                    registry.addAlias(EmiStack.of(ModItems.SBR_BAR.get()), name);
                    registry.addAlias(EmiStack.of(ModItems.SBR_PLATE.get()), name);
                } else if (product.id().equals("polytetrafluoroethylene")) {
                    registry.addAlias(EmiStack.of(ModItems.POLYTETRAFLUOROETHYLENE_BAR.get()), name);
                    registry.addAlias(EmiStack.of(ModItems.POLYTETRAFLUOROETHYLENE_PLATE.get()), name);
                    registry.addAlias(EmiStack.of(ModItems.POLYTETRAFLUOROETHYLENE_FOIL.get()), name);
                }
            }
        }
        registry.removeEmiStacks(stack -> stack.getId() != null
                && stack.getId().getNamespace().equals("gridengineering")
                && !OrionTechNeoForge.isAllowedGridItem(stack.getId().getPath()));
        registry.removeRecipes(recipe -> recipe.getInputs().stream().anyMatch(OrionTechEmiPlugin::isHiddenGridStack)
                || recipe.getOutputs().stream().anyMatch(OrionTechEmiPlugin::isHiddenGridStack));
        var ebfIcon=EmiStack.of(ModItems.ELECTRIC_BLAST_FURNACE_CONTROLLER.get());
        var ebfCategory=new EmiRecipeCategory(ResourceLocation.parse("orionstech:electric_blast_furnace"),ebfIcon);
        registry.addCategory(ebfCategory);registry.addWorkstation(ebfCategory,ebfIcon);
        var tmcIcon=EmiStack.of(ModItems.TMC_CONTROLLER.get());
        var tmcCategory=new EmiRecipeCategory(EbfRuntime.TMC,tmcIcon);
        registry.addCategory(tmcCategory);registry.addWorkstation(tmcCategory,tmcIcon);
        for(var display:dev.oriontech.neoforge.ebf.EbfData.displayRecipes())
            registry.addRecipe(new EbfDisplay(EbfRuntime.TMC.equals(display.recipe().multiblockId())?tmcCategory:ebfCategory,display));
        AsteroidEmi.register(registry);
        StructureEmi.register(registry);
        LargeFurnaceEmi.register(registry); TowerEmi.register(registry); LargeChemicalReactorEmi.register(registry); registerMetalForming(registry); registerLargeElectrolyzer(registry); PrecisionLaserEngraverEmi.register(registry); dev.oriontech.neoforge.compat.emi.VacuumCoolerEmi.register(registry);
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, CONTROLLER);
        for(var holder:registry.getRecipeManager().getAllRecipesFor(dev.oriontech.neoforge.registry.ModGenerators.STEAM_FURNACE_TYPE.get()))
            registry.addRecipe(new SteamFurnaceRecipeDisplay(holder.id(),holder.value()));
        registry.addCategory(COKE_CATEGORY);
        registry.addWorkstation(COKE_CATEGORY,COKE_CONTROLLER);
        for(var recipe:dev.oriontech.neoforge.coke.CokeRecipe.values())registry.addRecipe(new CokingRecipe(recipe));
        registry.addCategory(BOILER_CATEGORY);
        registry.addWorkstation(BOILER_CATEGORY, BOILER);
        registry.addRecipe(new BoilingRecipe(BOILER_CATEGORY,"boiler",dev.oriontech.neoforge.registry.ModBoilers.BOILER.get().productionRate()));
        registry.addCategory(STEEL_BOILER_CATEGORY);
        registry.addWorkstation(STEEL_BOILER_CATEGORY,STEEL_BOILER);
        registry.addRecipe(new BoilingRecipe(STEEL_BOILER_CATEGORY,"steel_boiler",dev.oriontech.neoforge.registry.ModBoilers.STEEL_BOILER.get().productionRate()));
        GeneratorEmi.register(registry);
        for(var kind:List.of(MachineKind.CIRCUIT_ASSEMBLER,MachineKind.EXTRUDER,MachineKind.EXTRACTOR,MachineKind.FLUID_SOLIDIFIER,MachineKind.LATHE,MachineKind.COMPRESSOR,MachineKind.CRUSHER,MachineKind.ELECTROLYZER,MachineKind.ASSEMBLER,MachineKind.ALLOY_SMELTER,MachineKind.CHEMICAL_REACTOR,MachineKind.MIXER,MachineKind.ORE_WASHER,MachineKind.ORE_CONCENTRATOR,MachineKind.ROCK_GENERATOR)){
            boolean hvOnly=kind==MachineKind.ORE_CONCENTRATOR; boolean mvOnly=kind==MachineKind.ORE_WASHER; var item=hvOnly?dev.oriontech.neoforge.registry.ModHvMachines.machine(kind).item().get():mvOnly?dev.oriontech.neoforge.registry.ModMvMachines.machine(kind).item().get():net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("orionstech","lv_"+kind.id()));
            var workstation=EmiStack.of(item);
            var category=new EmiRecipeCategory(ResourceLocation.fromNamespaceAndPath("orionstech",(hvOnly?"hv_":mvOnly?"mv_":"lv_")+kind.id()),workstation);
            registry.addCategory(category);registry.addWorkstation(category,workstation);
            if(!hvOnly)registry.addWorkstation(category,EmiStack.of(dev.oriontech.neoforge.registry.ModMvMachines.machine(kind).item().get()));
            if(!hvOnly)registry.addWorkstation(category,EmiStack.of(dev.oriontech.neoforge.registry.ModHvMachines.machine(kind).item().get()));
            for(var tier:dev.oriontech.neoforge.registry.ModUpperTiers.TIERS)registry.addWorkstation(category,EmiStack.of(dev.oriontech.neoforge.registry.ModUpperTiers.machine(tier,kind).item().get()));
            for(var recipe:dev.oriontech.neoforge.machine.ProcessingRecipes.forMachine(kind,registry.getRecipeManager(),true))registry.addRecipe(new ProcessingDisplay(category,kind,recipe));
        }
        var disassembler=dev.oriontech.neoforge.registry.ModUpperTiers.machine(dev.oriontech.neoforge.machine.PowerTier.EV,MachineKind.DISASSEMBLER);
        var disassembly=new EmiRecipeCategory(disassembler.item().getId(),EmiStack.of(disassembler.item().get()));
        registry.addCategory(disassembly);
        for(var tier:dev.oriontech.neoforge.registry.ModUpperTiers.TIERS)
            registry.addWorkstation(disassembly,EmiStack.of(dev.oriontech.neoforge.registry.ModUpperTiers.machine(tier,MachineKind.DISASSEMBLER).item().get()));
        for(var recipe:dev.oriontech.neoforge.machine.ProcessingRecipes.forMachine(MachineKind.DISASSEMBLER,registry.getRecipeManager(),true))
            registry.addRecipe(new ProcessingDisplay(disassembly,MachineKind.DISASSEMBLER,recipe));
        registry.addCategory(BENDER_CATEGORY);
        registry.addWorkstation(BENDER_CATEGORY, BENDER);
        registry.addWorkstation(BENDER_CATEGORY,EmiStack.of(dev.oriontech.neoforge.registry.ModMvMachines.machine(MachineKind.BENDER).item().get()));
        registry.addWorkstation(BENDER_CATEGORY,EmiStack.of(dev.oriontech.neoforge.registry.ModHvMachines.machine(MachineKind.BENDER).item().get()));
        for(var tier:dev.oriontech.neoforge.registry.ModUpperTiers.TIERS)registry.addWorkstation(BENDER_CATEGORY,EmiStack.of(dev.oriontech.neoforge.registry.ModUpperTiers.machine(tier,MachineKind.BENDER).item().get()));
        registry.addCategory(WIREMILL_CATEGORY);
        registry.addWorkstation(WIREMILL_CATEGORY, WIREMILL);
        registry.addWorkstation(WIREMILL_CATEGORY,EmiStack.of(dev.oriontech.neoforge.registry.ModMvMachines.machine(MachineKind.WIREMILL).item().get()));
        registry.addWorkstation(WIREMILL_CATEGORY,EmiStack.of(dev.oriontech.neoforge.registry.ModHvMachines.machine(MachineKind.WIREMILL).item().get()));
        for(var tier:dev.oriontech.neoforge.registry.ModUpperTiers.TIERS)registry.addWorkstation(WIREMILL_CATEGORY,EmiStack.of(dev.oriontech.neoforge.registry.ModUpperTiers.machine(tier,MachineKind.WIREMILL).item().get()));
        for (MachineRecipe recipe : MachineRecipes.forMachine(MachineKind.BENDER)) {
            registry.addRecipe(new PoweredRecipe(BENDER_CATEGORY, MachineKind.BENDER, recipe));
        }
        for(var holder:registry.getRecipeManager().getAllRecipesFor(dev.oriontech.neoforge.registry.ModGenerators.MACHINE_TYPE.get())) {var id=holder.id();var recipe=holder.value().convert("data/"+id.getNamespace()+"/"+id.getPath(),MachineKind.BENDER);if(recipe!=null)registry.addRecipe(new ProcessingDisplay(BENDER_CATEGORY,MachineKind.BENDER,recipe));}
        // 판→포일은 코드에서 동적 생성되므로 JSON 레시피와 별도로 벤더 카테고리에 연결한다.
        for (var recipe : dev.oriontech.neoforge.machine.ProcessingRecipes.forMachine(MachineKind.BENDER)) {
            if (recipe.id().endsWith("_foil")) {
                registry.addRecipe(new ProcessingDisplay(BENDER_CATEGORY, MachineKind.BENDER, recipe));
            }
        }
        for (var recipe : dev.oriontech.neoforge.machine.ProcessingRecipes.forMachine(MachineKind.WIREMILL,registry.getRecipeManager(),true)) {
            registry.addRecipe(new ProcessingDisplay(WIREMILL_CATEGORY,MachineKind.WIREMILL,recipe));
        }
    }

    private static boolean isHiddenGridStack(EmiIngredient ingredient) {
        return ingredient.getEmiStacks().stream().anyMatch(OrionTechEmiPlugin::isHiddenGridStack);
    }

    private static boolean isHiddenGridStack(EmiStack stack) {
        return stack.getId() != null && stack.getId().getNamespace().equals("gridengineering")
                && !OrionTechNeoForge.isAllowedGridItem(stack.getId().getPath());
    }

    private record EbfDisplay(EmiRecipeCategory category,dev.oriontech.neoforge.ebf.EbfData.Display display) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory(){return category;}
        @Override public ResourceLocation getId(){var id=display.recipe().id();return ResourceLocation.fromNamespaceAndPath("orionstech",(EbfRuntime.TMC.equals(display.recipe().multiblockId())?"/tmc/":"/ebf/")+id.getNamespace()+"/"+id.getPath());}
        @Override public List<EmiIngredient> getInputs(){var list=new java.util.ArrayList<EmiIngredient>();for(var input:display.recipe().itemInputs())list.add(EmiStack.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(input.itemId()),input.count()));for(var input:display.recipe().fluidInputs())list.add(EmiStack.of(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(input.fluidId()),input.amountMb()));return list;}
        @Override public List<EmiStack> getOutputs(){var list=new java.util.ArrayList<EmiStack>();for(var output:display.recipe().itemOutputs())list.add(EmiStack.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(output.itemId()),output.count()));for(var output:display.recipe().fluidOutputs())list.add(EmiStack.of(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(output.fluidId()),output.amountMb()));return list;}
        @Override public int getDisplayWidth(){return 176;}@Override public int getDisplayHeight(){return 116+Math.max(getInputs().size(),getOutputs().size())/3*18+(display.recipe().pressure()==null?0:12)+(EbfRuntime.TMC.equals(display.recipe().multiblockId())?12:0);}
        @Override public void addWidgets(WidgetHolder widgets){
            var r=display.recipe();int rows=(Math.max(getInputs().size(),getOutputs().size())+2)/3;int info=32+rows*18+8;
            widgets.addDrawable(0,0,176,getDisplayHeight(),(g,mx,my,delta)->ModGuiStyle.panel(g,0,0,176,getDisplayHeight()));
            widgets.addText(Component.translatable("emi.orionstech.ebf.coil",display.coilName()),8,8,0xFF404040,false);
            if(r.id().getNamespace().equals("orionstech") && r.id().getPath().startsWith("gas_accelerated/"))
                widgets.addText(Component.translatable("screen.orionstech.ebf.gas_on"),8,20,0xFF404040,false);
            var inputs=getInputs();
            for(int i=0;i<inputs.size();i++){
                int x=8+i%3*18, y=32+i/3*18;
                if(i<r.itemInputs().size()) widgets.addSlot(inputs.get(i),x,y);
                else {
                    var fluid=net.minecraft.core.registries.BuiltInRegistries.FLUID.get(r.fluidInputs().get(i-r.itemInputs().size()).fluidId());
                    widgets.add(new RecipeSlotWidget(inputs.get(i),x,y,true)).appendTooltip(FluidTooltip.temperature(new net.neoforged.neoforge.fluids.FluidStack(fluid,1)));
                }
            }
            var outputs=getOutputs();
            for(int i=0;i<outputs.size();i++){
                int x=112+i%3*18, y=32+i/3*18;
                if(i<r.itemOutputs().size()) widgets.addSlot(outputs.get(i),x,y).recipeContext(this);
                else {
                    var fluid=net.minecraft.core.registries.BuiltInRegistries.FLUID.get(r.fluidOutputs().get(i-r.itemOutputs().size()).fluidId());
                    widgets.add(new RecipeSlotWidget(outputs.get(i),x,y,true)).recipeContext(this).appendTooltip(FluidTooltip.temperature(new net.neoforged.neoforge.fluids.FluidStack(fluid,1)));
                }
            }
            widgets.addFillingArrow(76,33,r.durationTicks()*50);
            
            var consumption=new java.util.EnumMap<RecipeTierWidget.Tier,RecipeEnergyWidget.Usage>(RecipeTierWidget.Tier.class);
            int first=dev.oriontech.neoforge.machine.PowerTier.forRecipePower(r.energyPerTick()).ordinal();
            int extra=display.options().isEmpty()?0:display.options().getFirst().grade()-display.grade();
            for(int tier=first;tier<dev.oriontech.neoforge.machine.PowerTier.values().length;tier++){
                var cycle=EbfRuntime.cycle(r,tier,extra);
                consumption.put(RecipeTierWidget.Tier.valueOf(dev.oriontech.neoforge.machine.PowerTier.values()[tier].label()),new RecipeEnergyWidget.Usage(cycle.power(),cycle.duration()));
            }
            if (r.pressure() != null) {
                var rule = r.pressure();
                String key = rule.perSecond() == 0 ? "emi.orionstech.pressure" : "emi.orionstech.pressure_consumed";
                widgets.addText(Component.translatable(key, rule.label(), rule.perSecond())
                        .append(rule.perSecond() > 0 && EbfRuntime.TMC.equals(r.multiblockId()) ? r.parallelCosts().pressureMark() : ""), 8, info, 0xFF404040, false);
                info += 12;
            }
            var energy=widgets.add(new RecipeEnergyWidget(info,consumption));
            if (EbfRuntime.TMC.equals(r.multiblockId())) {
                widgets.addDrawable(8,info+36,160,12,(g,x,y,delta)-> {
                    double waste = r.microHuPerTick() >= 0 ? r.microHuPerTick() / 1e6
                            : energy.selectedUsage().fePerTick() * (Math.max(0, r.microHuPerFe()) / 1e6);
                    var label=Component.translatable("heat.orionstech.waste",
                            dev.oriontech.neoforge.heat.HeatScreen.fmt(waste)).append(r.parallelCosts().heatMark());
                    g.drawString(net.minecraft.client.Minecraft.getInstance().font,label,0,0,0xff404040,false);
                });
            }
            if(display.options().size()>1) widgets.addTooltip((x,y)->display.options().stream().map(coil->{
                var cycle=EbfRuntime.cycle(r,energy.selectedTier().ordinal(),coil.grade()-display.grade());
                var name=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(coil.block()).getName();
                var line=Component.translatable("emi.orionstech.ebf.coil_usage",name,cycle.duration(),cycle.power(),cycle.power()*cycle.duration());
                return net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(line.getVisualOrderText());
            }).toList(),8,6,160,12);
        }
    }
    /** 연료별 증기량은 예열/잔열에 따라 달라지므로 고정 연료→증기 비율을 만들지 않는다. */
    record BoilingRecipe(EmiRecipeCategory category, String id, int rate) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory() { return category; }
        @Override public ResourceLocation getId() { return ResourceLocation.fromNamespaceAndPath("orionstech", "/"+id+"/water_to_steam"); }
        @Override public List<EmiIngredient> getInputs() { return List.of(EmiStack.of(net.minecraft.world.level.material.Fluids.WATER,
                rate)); }
        @Override public List<EmiStack> getOutputs() { return List.of(EmiStack.of(dev.oriontech.neoforge.registry.ModFluids.STEAM.get(),
                rate)); }
        @Override public int getDisplayWidth() { return 170; }
        @Override public int getDisplayHeight() { return 96; }
        @Override public void addWidgets(WidgetHolder widgets) {
            widgets.addDrawable(0, 0, 170, 96, (graphics, mouseX, mouseY, delta) -> {
                ModGuiStyle.panel(graphics, 0, 0, 170, 96);
                ModGuiStyle.fluidSlot(graphics, 17, 25); ModGuiStyle.fluidSlot(graphics, 137, 25);
            });
            widgets.addSlot(getInputs().getFirst(), 16, 24).drawBack(false).appendTooltip(FluidTooltip.temperature(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1)));
            widgets.addFillingArrow(80, 25, 1000);
            widgets.addSlot(getOutputs().getFirst(), 136, 24).drawBack(false).recipeContext(this).appendTooltip(FluidTooltip.temperature(new net.neoforged.neoforge.fluids.FluidStack(dev.oriontech.neoforge.registry.ModFluids.STEAM.get(),1)));
            widgets.addText(Component.translatable("emi.orionstech.boiler.heat"), 8, 8, 0xFF404040, false);
            widgets.addText(Component.translatable("emi.orionstech.boiler.rate", rate), 8, 48, 0xFF404040, false);
            widgets.addText(Component.translatable("emi.orionstech.boiler.fuel"), 8, 62, 0xFF404040, false);
            widgets.add(new RecipeTierWidget(134, 76, java.util.Map.of(RecipeTierWidget.Tier.ST,
                    Component.translatable("emi.orionstech.boiler.production", rate))));
        }
    }

    private static void registerLargeElectrolyzer(EmiRegistry registry) {
        var icon = EmiStack.of(ModLargeElectrolyzer.ITEM.get());
        var category = new EmiRecipeCategory(ModLargeElectrolyzer.ID, icon);
        registry.addCategory(category);
        registry.addWorkstation(category, icon);
        var kind = MachineKind.ELECTROLYZER;
        for (var source : dev.oriontech.neoforge.machine.ProcessingRecipes.forMachine(kind, registry.getRecipeManager(), true)) {
            var entry = dev.oriontech.neoforge.multiblock.InheritedMachineRecipes.electrolyzer(source);
            registry.addRecipe(new ProcessingDisplay(category, kind, source, entry));
        }
    }

    private static void registerMetalForming(EmiRegistry registry) {
        var icon = EmiStack.of(dev.oriontech.neoforge.registry.ModMetalForming.ITEM.get());
        var category = new EmiRecipeCategory(dev.oriontech.neoforge.registry.ModMetalForming.ID, icon);
        registry.addCategory(category);
        registry.addWorkstation(category, icon);
        for (var mode : dev.oriontech.neoforge.multiblock.MetalForming.MODES) {
            for (var source : dev.oriontech.neoforge.machine.ProcessingRecipes.forMachine(mode, registry.getRecipeManager(), true)) {
                var entry = dev.oriontech.neoforge.multiblock.InheritedMachineRecipes.forming(source, mode);
                registry.addRecipe(new ProcessingDisplay(category, mode, source, entry));
            }
        }
    }

    private static final class NonConsumedSlot extends SlotWidget {
        NonConsumedSlot(EmiIngredient ingredient, int x, int y) {
            super(ingredient, x, y);
        }

        @Override public void drawOverlay(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            super.drawOverlay(graphics, mouseX, mouseY, delta);
            var bounds = getBounds();
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(bounds.x() + 1, bounds.y() + bounds.height() - 6, 250);
            pose.scale(0.5F, 0.5F, 1);
            graphics.drawString(Minecraft.getInstance().font, "NC", 0, 0, 0xFFFF0000, false);
            pose.popPose();
        }
    }

    record ProcessingDisplay(EmiRecipeCategory category, MachineKind kind, ProcessingRecipe recipe,
                             MultiblockRecipe inheritedRecipe) implements EmiRecipe {
        ProcessingDisplay(EmiRecipeCategory category, MachineKind kind, ProcessingRecipe recipe) {
            this(category, kind, recipe, null);
        }

        RecipeEnergyWidget.Usage usage(int tier) {
            if (inheritedRecipe != null) {
                int speed = RecipeMultiblockOverclockRuntime.speed(inheritedRecipe, tier);
                return new RecipeEnergyWidget.Usage(RecipeMultiblockOverclockRuntime.power(inheritedRecipe, tier),
                        RecipeMultiblockOverclockRuntime.effectiveDuration(inheritedRecipe, 1, speed));
            }
            int steps = kind == MachineKind.DISASSEMBLER ? 0 : tier - recipe.tier().ordinal();
            return new RecipeEnergyWidget.Usage((long)recipe.fePerTick() << (2 * steps), Math.ceilDiv(recipe.duration(), 1 << steps));
        }
        private dev.oriontech.neoforge.machine.MachineLayout layout() {
            if (kind == MachineKind.ROCK_GENERATOR)
                return new dev.oriontech.neoforge.machine.MachineLayout(kind, recipe.itemsIn().size(), 1,
                        recipe.fluidIngredients().size(), 0);
            if (inheritedRecipe == null) return new dev.oriontech.neoforge.machine.MachineLayout(kind);
            return new dev.oriontech.neoforge.machine.MachineLayout(kind,
                    Math.max(kind.itemInputs(), recipe.itemsIn().size()),
                    Math.max(kind.itemOutputs(), recipe.itemsOut().size() + recipe.chanceOutputs().size()),
                    Math.max(kind.fluidInputs(), recipe.fluidIngredients().size()),
                    Math.max(kind.fluidOutputs(), recipe.fluidsOut().size() + recipe.chanceFluids().size()));
        }
        @Override public EmiRecipeCategory getCategory(){return category;}
        @Override public ResourceLocation getId(){if (inheritedRecipe != null) return inheritedRecipe.id().withPrefix("/"); return ResourceLocation.fromNamespaceAndPath("orionstech","/processing/"+kind.id()+"/"+recipe.id());}
        @Override public List<EmiIngredient> getInputs(){
            var inputs=new java.util.ArrayList<EmiIngredient>();
            for(var input:recipe.itemsIn()){
                var alternatives=new java.util.ArrayList<EmiIngredient>();
                for(var tag:input.tags())alternatives.add(EmiIngredient.of(tag));
                for(var item:input.options())alternatives.add(EmiStack.of(item));
                var ingredient=EmiIngredient.of(alternatives,input.count());
                if(!input.consumed())for(var stack:ingredient.getEmiStacks())stack.setRemainder(stack.copy());
                inputs.add(ingredient);
            }
            for(var fluid:recipe.fluidIngredients()){
                var ingredient=fluid.tag()==null?EmiStack.of(fluid.exact().getFluid(),fluid.amount()):EmiIngredient.of(fluid.tag(),fluid.amount());
                if(!fluid.consumed())for(var stack:ingredient.getEmiStacks())stack.setRemainder(stack.copy());
                inputs.add(ingredient);
            }
            return inputs;
        }
        @Override public List<EmiStack> getOutputs(){
            var outputs=new java.util.ArrayList<EmiStack>();for(var item:recipe.itemsOut())outputs.add(EmiStack.of(item));
            for(var fluid:recipe.fluidsOut())outputs.add(EmiStack.of(fluid.getFluid(),fluid.getAmount()));for(var chance:recipe.chanceOutputs()){
                var stack=EmiStack.of(chance.stack());if(!chance.chanceProfile().tierAware())stack.setChance((float)chance.chance());outputs.add(stack);
            }for(var fluid:recipe.chanceFluids())outputs.add(EmiStack.of(fluid.stack().getFluid(),fluid.stack().getAmount()).setChance((float)fluid.chance()));
            return outputs;
        }
        @Override public int getDisplayWidth(){return 176;}
        private boolean forming() {
            return inheritedRecipe != null && dev.oriontech.neoforge.registry.ModMetalForming.ID.equals(inheritedRecipe.multiblockId());
        }
        @Override public int getDisplayHeight(){return layout().infoY()+48+(inheritedRecipe == null ? 0 : forming() ? 24 : 12)+(recipe.chanceOutputs().isEmpty()?0:14)+((Math.max(0,recipe.itemsOut().size()+recipe.chanceOutputs().size()-layout().itemOutputs())+7)/8)*20;}
        private static SlotWidget addInput(WidgetHolder widgets, EmiIngredient stack,
                dev.oriontech.neoforge.machine.MachineLayout.Point point, boolean retained) {
            int x = point.x() - 1, y = point.y() - 1;
            var slot = retained ? widgets.add(new NonConsumedSlot(stack, x, y)) : widgets.addSlot(stack, x, y);
            return slot.drawBack(false);
        }

        private void addItemOutput(WidgetHolder widgets,EmiStack stack,int index){
            var layout=layout();
            if(index<layout.itemOutputs()){
                var p=layout.item(layout.itemInputs()+index);
                widgets.addSlot(stack,p.x()-1,p.y()-1).drawBack(false).recipeContext(this);
            }else{
                int extra=index-layout.itemOutputs();
                widgets.addSlot(stack,8+(extra%8)*20,layout.infoY()+48+(extra/8)*20).recipeContext(this);
            }
        }
        @Override public void addWidgets(WidgetHolder widgets){
            var layout=layout();var inputs=getInputs();var outputs=getOutputs();
            widgets.addDrawable(0,0,176,getDisplayHeight(),(g,mx,my,delta)->{
                ModGuiStyle.panel(g,0,0,176,getDisplayHeight());
                for(int i=0;i<layout.itemSlots();i++){var point=layout.item(i);ModGuiStyle.slot(g,point.x(),point.y());}
                for(int i=0;i<layout.fluidSlots();i++){var point=layout.fluid(i);ModGuiStyle.fluidSlot(g,point.x(),point.y());}
            });
            boolean environment = kind == MachineKind.ROCK_GENERATOR;
            var hint = Component.translatable("screen.orionstech.rock_generator.hint");
            widgets.addText(Component.translatable(environment ? "screen.orionstech.rock_generator.adjacent" : "screen.orionstech.machine.input"),20,16,0xFF404040,false);
            widgets.addText(Component.translatable("screen.orionstech.machine.output"),116,16,0xFF404040,false);
            for(int i=0;i<recipe.itemsIn().size();i++){
                var p=layout.item(i);
                var slot=addInput(widgets, inputs.get(i), p, !environment && !recipe.itemsIn().get(i).consumed());
                if(environment)slot.appendTooltip(hint);
            }
            for(int i=0;i<recipe.fluidIngredients().size();i++){
                var p=layout.fluid(i);var fluid=recipe.fluidIngredients().get(i);
                var slot=addInput(widgets, inputs.get(recipe.itemsIn().size()+i), p, !environment && !fluid.consumed());
                if(fluid.tag()==null)slot.appendTooltip(FluidTooltip.temperature(fluid.exact()));
                if(environment)slot.appendTooltip(hint);
            }
            for(int i=0;i<recipe.itemsOut().size();i++)addItemOutput(widgets,outputs.get(i),i);
            for(int i=0;i<recipe.fluidsOut().size();i++){var p=layout.fluid(layout.fluidInputs()+i);widgets.addSlot(outputs.get(recipe.itemsOut().size()+i),p.x()-1,p.y()-1).drawBack(false).recipeContext(this).appendTooltip(FluidTooltip.temperature(recipe.fluidsOut().get(i)));}
            for(int i=0;i<recipe.chanceOutputs().size();i++){
                int outputListIndex=recipe.itemsOut().size()+recipe.fluidsOut().size()+i;
                int itemOutputSlot=recipe.itemsOut().size()+i;
                addItemOutput(widgets,outputs.get(outputListIndex),itemOutputSlot);
            }
            for(int i=0;i<recipe.chanceFluids().size();i++){
                var p=layout.fluid(layout.fluidInputs()+recipe.fluidsOut().size()+i);
                widgets.addSlot(outputs.get(outputs.size()-recipe.chanceFluids().size()+i),p.x()-1,p.y()-1).drawBack(false).recipeContext(this);
            }

            
            var consumption=new java.util.EnumMap<RecipeTierWidget.Tier,RecipeEnergyWidget.Usage>(RecipeTierWidget.Tier.class);

            int lastTier=kind==MachineKind.DISASSEMBLER?dev.oriontech.neoforge.registry.ModUpperTiers.TIERS.getLast().ordinal():dev.oriontech.neoforge.machine.PowerTier.values().length-1;
            for(int tier=recipe.tier().ordinal();tier<=lastTier;tier++){
                consumption.put(RecipeTierWidget.Tier.valueOf(dev.oriontech.neoforge.machine.PowerTier.values()[tier].label()),
                        usage(tier));
            }
            if (forming()) {
                widgets.addText(Component.translatable("container.orionstech." + kind.id()), 8, getDisplayHeight()-24, 0xFF404040, false);
                widgets.addText(Component.translatable("emi.orionstech.forming.stats",
                        inheritedRecipe.parallelCosts().pressureMark(), inheritedRecipe.parallelCosts().heatMark()), 8, getDisplayHeight()-12, 0xFF404040, false);
            } else if (inheritedRecipe != null && ModLargeElectrolyzer.ID.equals(inheritedRecipe.multiblockId())) {
                widgets.addText(Component.translatable("emi.orionstech.large_electrolyzer.heat",
                        ModLargeElectrolyzer.HEAT_PER_TICK), 8, getDisplayHeight()-12, 0xFF404040, false);
            } else if (inheritedRecipe != null)
                widgets.addText(Component.translatable("emi.orionstech.lcr.base_coil"), 8, getDisplayHeight()-12, 0xFF404040, false);
            var energyWidget=new RecipeEnergyWidget(layout.infoY(),consumption);widgets.add(energyWidget);
            if (inheritedRecipe == null) {
                addMachineProgress(widgets, kind, layout.arrowX(), layout.arrowY(), energyWidget);
            } else {
                var arrows = new java.util.HashMap<RecipeEnergyWidget.Usage, dev.emi.emi.api.widget.FillingArrowWidget>();
                for (var usage : consumption.values())
                    arrows.put(usage, new dev.emi.emi.api.widget.FillingArrowWidget(0, 0, (int)Math.min(Integer.MAX_VALUE, usage.ticks()*50L)));
                widgets.addDrawable(layout.arrowX(), layout.arrowY(), 24, 17,
                        (g, x, y, delta) -> arrows.get(energyWidget.selectedUsage()).render(g, x, y, delta));
            }
            if(!recipe.chanceOutputs().isEmpty())widgets.add(new RecipeChanceSummaryWidget(layout.infoY()+43,recipe.chanceOutputs(),energyWidget));
        }
    }

    private static void addMachineProgress(WidgetHolder widgets, MachineKind kind, int x, int y, RecipeEnergyWidget energy) {
        widgets.addDrawable(x, y, 24, 16, (g, mx, my, delta) -> {
            long duration = Math.max(1L, energy.selectedUsage().ticks() * 50L);
            MachineProgress.draw(g, kind, 0, 0, net.minecraft.Util.getMillis() % duration, duration);
        });
    }

    record PoweredRecipe(EmiRecipeCategory category, MachineKind machine, MachineRecipe recipe) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory() { return category; }
        @Override public ResourceLocation getId() {
            String input = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(recipe.input()).getPath();
            return ResourceLocation.fromNamespaceAndPath("orionstech", "/" + machine.id() + "/" + input);
        }
        @Override public List<EmiIngredient> getInputs() { return List.of(EmiStack.of(recipe.input())); }
        @Override public List<EmiStack> getOutputs() { return List.of(EmiStack.of(recipe.output(), recipe.outputCount())); }
        @Override public int getDisplayWidth() { return 170; }
        @Override public int getDisplayHeight() { return 106; }
        @Override public void addWidgets(WidgetHolder widgets) {
            widgets.addDrawable(0, 0, 170, 106, (graphics, mouseX, mouseY, delta) -> {
                ModGuiStyle.panel(graphics, 0, 0, 170, 106);
                ModGuiStyle.slot(graphics, 17, 29);
                ModGuiStyle.slot(graphics, 137, 29);
            });
            widgets.addSlot(getInputs().getFirst(), 16, 28).drawBack(false);
            widgets.addSlot(getOutputs().getFirst(), 136, 28).drawBack(false).recipeContext(this);
            
            RecipeTierWidget.Tier tier = RecipeTierWidget.Tier.valueOf(recipe.tier().label());
            var energy = new RecipeEnergyWidget(58, java.util.Map.of(tier,
                    new RecipeEnergyWidget.Usage(recipe.fePerTick(),recipe.duration())));
            widgets.add(energy);
            addMachineProgress(widgets, machine, 80, 29, energy);
        }
    }

    private static final class SteamFurnaceRecipeDisplay implements EmiRecipe {
        private final ResourceLocation id;
        private final dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe recipe;
        private final List<EmiIngredient> inputs;
        private SteamFurnaceRecipeDisplay(ResourceLocation id,dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe recipe){
            this.id=id;this.recipe=recipe;
            inputs=recipe.itemInputs().stream().map(input->EmiIngredient.of(input.items().stream()
                    .map(item->EmiStack.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(item))).toList(),input.count())).toList();
        }
        private List<EmiStack> outputs(){return List.of(EmiStack.of(recipe.itemOutput().stack()));}

        @Override
        public EmiRecipeCategory getCategory() { return CATEGORY; }

        @Override
        public ResourceLocation getId() { return id; }

        @Override
        public List<EmiIngredient> getInputs() { return inputs; }

        @Override
        public List<EmiStack> getOutputs() { return outputs(); }

        @Override
        public int getDisplayWidth() { return 170; }

        @Override
        public int getDisplayHeight() { return 100; }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addDrawable(0, 0, 170, 100, (graphics, mouseX, mouseY, delta) -> {
                ModGuiStyle.panel(graphics, 0, 0, 170, 100);
                ModGuiStyle.slot(graphics, 9, 25);
                ModGuiStyle.slot(graphics, 29, 25);
                ModGuiStyle.slot(graphics, 137, 25);
            });
            widgets.addText(Component.translatable("screen.orionstech.steam_furnace.inputs"), 8, 8, 0x404040, false);
            widgets.addText(Component.translatable("screen.orionstech.steam_furnace.outputs"), 130, 8, 0x404040, false);
            for (int index = 0; index < inputs.size(); index++) {
                widgets.addSlot(inputs.get(index), 8 + index * 20, 24).drawBack(false);
            }
            widgets.addFillingArrow(86, 25, recipe.durationTicks()*50);
            widgets.addSlot(outputs().getFirst(), 136, 24).drawBack(false).recipeContext(this);
            widgets.addText(Component.translatable("emi.orionstech.coke_oven.time",recipe.durationTicks()/20), 8, 53, 0x404040, false);
            widgets.addText(Component.translatable("emi.orionstech.steam_furnace.total",recipe.durationTicks()*recipe.steamPerTick()),8,66,0x404040,false);
            widgets.add(new RecipeTierWidget(134, 78, java.util.Map.of(
                    RecipeTierWidget.Tier.ST, Component.translatable("emi.orionstech.steam_furnace.steam",recipe.steamPerTick()))));
        }
    }
    private static final EmiStack COKE_CONTROLLER=EmiStack.of(ModItems.COKE_OVEN_CONTROLLER.get());
    private static final EmiRecipeCategory COKE_CATEGORY=new EmiRecipeCategory(ResourceLocation.parse("orionstech:coke_oven"),COKE_CONTROLLER);
    private record CokingRecipe(dev.oriontech.neoforge.coke.CokeRecipe recipe) implements EmiRecipe{
        @Override public EmiRecipeCategory getCategory(){return COKE_CATEGORY;}
        @Override public ResourceLocation getId(){return ResourceLocation.parse("orionstech:/coke_oven/"+recipe.name().toLowerCase(java.util.Locale.ROOT));}
        @Override public List<EmiIngredient> getInputs(){return List.of(recipe==dev.oriontech.neoforge.coke.CokeRecipe.LOGS?EmiIngredient.of(net.minecraft.tags.ItemTags.LOGS):EmiStack.of(Items.COAL));}
        @Override public List<EmiStack> getOutputs(){
            var item=EmiStack.of(recipe.output());
            return recipe.fluidAmount==0?List.of(item):List.of(item,EmiStack.of(recipe.fluidOutput().getFluid(),recipe.fluidAmount));
        }
        @Override public int getDisplayWidth(){return 170;}@Override public int getDisplayHeight(){return 82;}
        @Override public void addWidgets(WidgetHolder widgets){
            widgets.addDrawable(0,0,170,82,(g,mx,my,delta)->{ModGuiStyle.panel(g,0,0,170,82);ModGuiStyle.slot(g,17,29);ModGuiStyle.slot(g,115,29);if(recipe.fluidAmount>0)ModGuiStyle.fluidSlot(g,141,29);});
            widgets.addSlot(getInputs().getFirst(),16,28).drawBack(false);widgets.addFillingArrow(64,29,recipe.ticks*50);
            widgets.addSlot(getOutputs().get(0),114,28).drawBack(false).recipeContext(this);
            if(recipe.fluidAmount>0)widgets.addSlot(getOutputs().get(1),140,28).drawBack(false).recipeContext(this).appendTooltip(FluidTooltip.temperature(recipe.fluidOutput()));
            widgets.addText(Component.translatable("emi.orionstech.coke_oven.time",recipe.ticks/20),8,55,0xFF404040,false);
        }
    }
}











