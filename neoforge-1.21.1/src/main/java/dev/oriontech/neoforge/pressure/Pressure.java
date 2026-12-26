package dev.oriontech.neoforge.pressure;

import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.voltage.NFVoltageTier;
import dev.oriontech.neoforge.registry.*;
import java.util.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;

public final class Pressure {
    private static final int EV_SMALL_RATING=4000;
    public static final DeferredBlock<PressurePipe> PIPE=ModBlocks.BLOCKS.register("chromoly_steel_pipe",()->new PressurePipe(25));
    public static final DeferredItem<BlockItem> PIPE_ITEM=ModItems.ITEMS.register("chromoly_steel_pipe",
            () -> new dev.oriontech.neoforge.pipe.PipePlacementItem(PIPE.get()));
    public record Port(NFVoltageTier tier,String size,PartRole role,DeferredBlock<PressureHatch> block,DeferredItem<BlockItem> item) {}
    public static final List<Port> PORTS=registerPorts();
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<PressureHatch.Entity>> ENTITY=
            ModBlocks.BLOCK_ENTITIES.register("pressure_hatch",()->BlockEntityType.Builder.of(PressureHatch.Entity::new,
                    PORTS.stream().map(port->port.block.get()).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<PressureMenu>> MENU=ModMenus.MENUS.register("pressure_hatch",
            ()->new MenuType<>((id,inventory)->new PressureMenu(id,null),FeatureFlags.DEFAULT_FLAGS));

    private Pressure() {}
    public static void initialize() {}
    public static String format(int amount) {
        return Integer.toString(amount);
    }
    private static List<Port> registerPorts() {
        List<Port> ports=new ArrayList<>();
        for (var tier:List.of(NFVoltageTier.EV)) {
            int base=EV_SMALL_RATING << (tier.ordinal()-NFVoltageTier.EV.ordinal());
            for (var size:List.of("small","medium","large")) {
                int rating=base;
                for (var role:List.of(PartRole.PRESSURE_INPUT,PartRole.PRESSURE_OUTPUT)) {
                    String id=role.id()+"_hatch_"+tier.id()+"_"+size;
                    var block=ModBlocks.BLOCKS.register(id,()->new PressureHatch(BlockBehaviour.Properties.of()
                            .strength(3.5F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),tier,role,rating));
                    ports.add(new Port(tier,size,role,block,ModItems.ITEMS.registerSimpleBlockItem(id,block)));
                }
                base*=4;
            }
        }
        return List.copyOf(ports);
    }
}
