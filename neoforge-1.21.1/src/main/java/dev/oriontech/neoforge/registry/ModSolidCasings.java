package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;
import java.util.List;
import java.util.stream.Stream;

/** 같은 회색조 텍스처를 재질 틴트와 오버레이로 확장해 사용하는 케이싱 블록. */
public final class ModSolidCasings {
    public record Casing(String id,int tint,DeferredBlock<Block> block,DeferredItem<BlockItem> item){}
    public static final Casing DRONE_CASING=register("drone_casing",0xFFFFFFFF);
    public static final Casing DRONE_LANDING_PAD=register("drone_landing_pad",0xFFFFFFFF);
    public static final Casing DRONE_BEACON=register("drone_beacon",0xFFFFFFFF);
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
            register("laser_safety_casing",0xFFFFFFFF));
    private static final List<Casing> CNC_CASINGS=List.of(
            register("cosmological_containment_casing",0xFFFFFFFF),
            register("reinforced_metric_structure_casing",0xFFFFFFFF),
            register("causal_boundary_casing",0xFFFFFFFF));
    public static final List<Casing> CNC_MODULES=List.of(
            register("proper_time_acceleration_field_generator",0xFFFFFFFF),
            register("cosmological_parameter_regulator",0xFFFFFFFF),
            register("spacetime_contraction_field_generator",0xFFFFFFFF),
            register("cnc_basement_universe_generator",0xFFFFFFFF));
    public static final List<Casing> CASINGS=Stream.of(COMMON_CASINGS,
            List.of(DRONE_CASING,DRONE_LANDING_PAD,DRONE_BEACON),CNC_CASINGS,CNC_MODULES)
            .flatMap(List::stream).toList();
    private static Casing register(String id,int tint){
        var block=ModBlocks.BLOCKS.register(id,()->new Block(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
        var item=ModItems.ITEMS.register(id,()->new BlockItem(block.get(),new Item.Properties()));
        return new Casing(id,tint,block,item);
    }
    public static void initialize(){}
    private ModSolidCasings(){}
}
