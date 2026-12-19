package dev.oriontech.neoforge.registry;

import dev.gridengineering.block.*;
import dev.gridengineering.item.WireBlockItem;
import dev.oriontech.neoforge.wire.CupronickelWireBlock;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import java.util.*;

public final class ModWires {
    public record SilverWire(WireGauge gauge,WireCoating coating,DeferredBlock<dev.oriontech.neoforge.wire.SilverWireBlock> block,DeferredItem<WireBlockItem> item){}
    public static final List<SilverWire> SILVER_WIRES=silverWires();
    private static List<SilverWire> silverWires(){
        var result=new ArrayList<SilverWire>();
        for(var gauge:WireGauge.values())for(var coating:WireCoating.values()){
            String id=coating.idPrefix()+"silver_wire"+gauge.suffix();
            var block=ModBlocks.BLOCKS.register(id,()->new dev.oriontech.neoforge.wire.SilverWireBlock(BlockBehaviour.Properties.of().strength(.5F).sound(SoundType.METAL).noOcclusion(),gauge,coating));
            var item=ModItems.ITEMS.register(id,()->new WireBlockItem(block.get(),new Item.Properties()));result.add(new SilverWire(gauge,coating,block,item));
        }return List.copyOf(result);
    }
    public record Wire(WireGauge gauge,WireCoating coating,DeferredBlock<CupronickelWireBlock> block,DeferredItem<WireBlockItem> item){}
    public static final List<Wire> WIRES=create();
    private static List<Wire> create(){
        var result=new ArrayList<Wire>();
        for(var gauge:WireGauge.values())for(var coating:WireCoating.values()){
            String id=coating.idPrefix()+"cupronickel_wire"+gauge.suffix();
            var block=ModBlocks.BLOCKS.register(id,()->new CupronickelWireBlock(BlockBehaviour.Properties.of().strength(.5F).sound(SoundType.METAL).noOcclusion(),gauge,coating));
            var item=ModItems.ITEMS.register(id,()->new WireBlockItem(block.get(),new Item.Properties()));
            result.add(new Wire(gauge,coating,block,item));
        }
        return List.copyOf(result);
    }
    public static Wire bare(WireGauge gauge){return WIRES.stream().filter(w->w.gauge()==gauge&&w.coating()==WireCoating.BARE).findFirst().orElseThrow();}
    public static void initialize(){}
    private ModWires(){}
}
