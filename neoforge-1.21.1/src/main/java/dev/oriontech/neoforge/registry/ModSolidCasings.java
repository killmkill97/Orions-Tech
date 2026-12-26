package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.material.MetalTints;
import dev.oriontech.neoforge.block.LargeMotorBlock;
import dev.oriontech.neoforge.multiblock.ActiveCasingBlock;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;
import java.util.List;
import java.util.stream.Stream;

/** 같은 회색조 텍스처를 재질 틴트와 오버레이로 확장해 사용하는 케이싱 블록. */
public final class ModSolidCasings {
    public record Casing(String id,int tint,int accent,DeferredBlock<Block> block,DeferredItem<BlockItem> item){
        public int color(int index){return index==1?accent:tint;}
    }
    public static final Casing DRONE_CASING=register("drone_casing",0xFFFFFFFF);
    public static final Casing DRONE_LANDING_PAD=register("drone_landing_pad",0xFFFFFFFF);
    public static final Casing DRONE_BEACON=register("drone_beacon",0xFFFFFFFF);
    public static final Casing PRESSURE_RESISTANT_GLASS=register("pressure_resistant_glass",MetalTints.CHROMOLY_STEEL,
            ()->new TransparentBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(1.5F,6F).requiresCorrectToolForDrops()));
    public static final Casing HIGH_STRESS_GLASS=register("high_stress_glass",0xFFFFFFFF,
            ()->new TransparentBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(1.5F,6F).requiresCorrectToolForDrops()));
    public static final Casing ELECTROLYTIC_CELL=register("electrolytic_cell",0xFFFFFFFF,ActiveCasingBlock::new);
    static final List<Casing> COMMON_CASINGS=List.of(
            register("steel_solid_casing",MetalTints.STEEL),
            register("corrosion_resistant_aluminum_casing",MetalTints.ALUMINUM),
            register("aluminum_solid_casing",MetalTints.ALUMINUM),
            register("aluminum_pipe_casing",MetalTints.ALUMINUM),
            register("chemical_reaction_casing",0xFFFFFFFF),
            register("chemical_reaction_pipe_casing",0xFFFFFFFF),
            register("basement_universe_expandable_ontologically_oriented_casing",0xFFFFFFFF),
            register("ontological_expander",0xFFFFFFFF),
            register("ontological_sustainer",0xFFFFFFFF),
            register("basement_universe_generator",0xFFFFFFFF),
            register("field_stabilizer",0xFFFFFFFF),
            register("basement_universal_near_absolute_zero_hyperoptical_cooling_unit",0xFFFFFFFF),
            register("cryoproof_casing",0xFFFFFFFF),
            register("high_temperature_casing",MetalTints.INCONEL_718),
            register("heat_vent",MetalTints.INCONEL_718,ActiveCasingBlock::new),
            register("inconel_718_air_intake",MetalTints.INCONEL_718,ActiveCasingBlock::new),
            register("pressurizer",MetalTints.INCONEL_718),
            register("pressure_resistant_casing",MetalTints.CHROMOLY_STEEL),
            register("compression_chamber",MetalTints.CHROMOLY_STEEL,ActiveCasingBlock::new),
            register("chromoly_steel_air_intake",MetalTints.CHROMOLY_STEEL,ActiveCasingBlock::new),
            layered("turbine_casing",MetalTints.STAINLESS_STEEL,MetalTints.MAGNALIUM,Block::new),
            layered("turbine_gearbox_casing",MetalTints.STAINLESS_STEEL,MetalTints.MAGNALIUM,ActiveCasingBlock::new),
            layered("combustion_casing",MetalTints.TITANIUM,MetalTints.NICKEL_ALUMINIDE,Block::new),
            layered("combustion_gearbox_casing",MetalTints.TITANIUM,MetalTints.NICKEL_ALUMINIDE,ActiveCasingBlock::new),
            layered("titanium_air_intake",MetalTints.TITANIUM,MetalTints.NICKEL_ALUMINIDE,ActiveCasingBlock::new),
            register("high_stress_casing",0xFFFFFFFF),
            register("precision_motion_casing",0xFFFFFFFF),
            register("optical_sensor",0xFFFFFFFF),
            register("radio_reflector",0xFFFFFFFF),
            register("deep_space_transceiver",0xFFFFFFFF),
            register("computing_casing",0xFFFFFFFF),
            register("advanced_computing_casing",0xFFFFFFFF),
            register("computing_heat_vent",0xFFFFFFFF),
            register("data_storage",0xFFFFFFFF),
            register("metal_forming_gearbox_casing",0xFFFFFFFF,ActiveCasingBlock::new),
            register("integrated_metal_manipulation_casing",0xFFFFFFFF,ActiveCasingBlock::new),
            register("laser_safety_casing",0xFFFFFFFF));
    private static final List<Casing> MOTOR_PARTS=List.of(
            register("large_motor",0xFFFFFFFF,LargeMotorBlock::new),
            register("impeller_shaft",MetalTints.CHROMOLY_STEEL,properties->new Block(properties.noOcclusion())),
            register("impeller_blade",MetalTints.TITANIUM,properties->new Block(properties.noOcclusion())));
    private static final List<Casing> CNC_CASINGS=List.of(
            register("cosmological_containment_casing",0xFFFFFFFF),
            register("reinforced_metric_structure_casing",0xFFFFFFFF),
            register("causal_boundary_casing",0xFFFFFFFF));
    public static final List<Casing> CNC_MODULES=List.of(
            register("proper_time_acceleration_field_generator",0xFFFFFFFF),
            register("cosmological_parameter_regulator",0xFFFFFFFF),
            register("spacetime_contraction_field_generator",0xFFFFFFFF),
            register("cnc_basement_universe_generator",0xFFFFFFFF));
    public static final List<Casing> CASINGS=Stream.of(COMMON_CASINGS,List.of(PRESSURE_RESISTANT_GLASS,HIGH_STRESS_GLASS,ELECTROLYTIC_CELL),MOTOR_PARTS,
            List.of(DRONE_CASING,DRONE_LANDING_PAD,DRONE_BEACON),CNC_CASINGS,CNC_MODULES)
            .flatMap(List::stream).toList();
    private static Casing register(String id,int tint){
        return register(id,tint,Block::new);
    }
    private static Casing register(String id,int tint,java.util.function.Function<BlockBehaviour.Properties,Block> factory){
        return layered(id,tint,tint,factory);
    }
    private static Casing layered(String id,int tint,int accent,java.util.function.Function<BlockBehaviour.Properties,Block> factory){
        return register(id,tint,accent,()->factory.apply(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    }
    private static Casing register(String id,int tint,java.util.function.Supplier<Block> factory){
        return register(id,tint,tint,factory);
    }
    private static Casing register(String id,int tint,int accent,java.util.function.Supplier<Block> factory){
        var block=ModBlocks.BLOCKS.register(id,factory);
        var item=ModItems.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()));
        return new Casing(id,tint,accent,block,item);
    }
    public static void initialize(){}
    private ModSolidCasings(){}
}
