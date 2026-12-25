package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.item.MultiblockConstructionTerminalItem;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import dev.oriontech.neoforge.distillation.TowerRuntime;
import dev.oriontech.neoforge.ebf.EbfData;
import dev.oriontech.neoforge.substation.Substation;
import dev.oriontech.neoforge.substation.SubstationStructure;
import dev.spacedcore.multiblock.ObservatoryConstruction;
import dev.spacedcore.registry.NFContent;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 서버에서 건설 예시와 위치별 허용 부품을 전송한다. 클라이언트 월드와 청크에는 접근하지 않는다. */
public record StructureSync(List<Plan> plans, List<Block> coils) implements CustomPacketPayload {
    private static final Type<StructureSync> TYPE = new Type<>(ResourceLocation.parse("orionstech:structure_view"));
    private static final int MAX_CELLS = 65536;
    private static final int MAX_PLANS = 512;
    private static final int MAX_TOTAL_CELLS = 512 * 1024;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static java.lang.ref.WeakReference<net.minecraft.world.item.crafting.RecipeManager> source =
            new java.lang.ref.WeakReference<>(null);
    private static StructureSync cached;
    private static final StreamCodec<RegistryFriendlyByteBuf,List<Block>> BLOCKS =
            ByteBufCodecs.registry(Registries.BLOCK).apply(ByteBufCodecs.list(256));
    public static volatile StructureSync client = new StructureSync(List.of(),List.of());

    /** One entry per placement rule, shared by every cell with the same example and alternatives. */
    public record Choices(int minimum, List<List<Block>> groups) {
        static final Choices FIXED = new Choices(-1, List.of());
        private static final StreamCodec<RegistryFriendlyByteBuf,Choices> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Choices::minimum, BLOCKS.apply(ByteBufCodecs.list(256)), Choices::groups, Choices::new);
    }

    public record Materials(Block casing, List<Block> blocks, List<Choices> choices) {
        private static final StreamCodec<RegistryFriendlyByteBuf,Materials> CODEC = StreamCodec.composite(
                ByteBufCodecs.registry(Registries.BLOCK),Materials::casing, BLOCKS,Materials::blocks,
                Choices.CODEC.apply(ByteBufCodecs.list(256)), Materials::choices, Materials::new);
    }

    public record Plan(ResourceLocation id, String variant, ItemStack controller, BlockPos size,
                       Materials materials, byte[] cells) {
        private static final StreamCodec<RegistryFriendlyByteBuf,Plan> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Plan::id, ByteBufCodecs.STRING_UTF8, Plan::variant,
                ItemStack.STREAM_CODEC, Plan::controller, BlockPos.STREAM_CODEC, Plan::size,
                Materials.CODEC, Plan::materials, ByteBufCodecs.byteArray(MAX_CELLS), Plan::cells, Plan::new);

        public Plan {
            if (size.getX()<1 || size.getY()<1 || size.getZ()<1
                    || (long)size.getX()*size.getY()*size.getZ()!=cells.length)
                throw new IllegalArgumentException("Invalid structure dimensions");
            if (materials.blocks.size()!=materials.choices.size()) throw new IllegalArgumentException("Invalid structure rules");
            for (byte cell : cells) if (Byte.toUnsignedInt(cell)>=materials.blocks.size())
                throw new IllegalArgumentException("Invalid structure palette");
        }

        public List<Block> palette() { return materials.blocks; }

        public Choices choices(BlockPos pos) {
            int index=(pos.getY()*size.getZ()+pos.getZ())*size.getX()+pos.getX();
            return materials.choices.get(Byte.toUnsignedInt(cells[index]));
        }

        private void set(int x, int y, int z, Block block, Choices choices) {
            var palette=palette();
            int index = 0;
            while (index<palette.size() && (palette.get(index)!=block || !materials.choices.get(index).equals(choices))) index++;
            if (index==palette.size()) {
                palette.add(block);
                materials.choices.add(choices);
            }
            cells[(y*size.getZ()+z)*size.getX()+x]=(byte)index;
        }

        private void controllerAt(BlockPos pos) {
            set(pos.getX(),pos.getY(),pos.getZ(),((BlockItem)controller.getItem()).getBlock(),Choices.FIXED);
        }
    }

    private static final StreamCodec<RegistryFriendlyByteBuf,StructureSync> CODEC = StreamCodec.composite(
            Plan.CODEC.apply(ByteBufCodecs.list(MAX_PLANS)), StructureSync::plans, BLOCKS, StructureSync::coils, StructureSync::new);

    @Override public Type<StructureSync> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE,CODEC,(packet,ctx)->ctx.enqueueWork(()->{
            client=packet;
            if (ModList.get().isLoaded("emi")) dev.oriontech.neoforge.compat.emi.EbfEmiRefresh.refresh();
        }));
    }

    public static void sync(OnDatapackSyncEvent event) {
        var manager=event.getPlayerList().getServer().getRecipeManager();
        if (event.getPlayer()==null || source.get()!=manager || cached==null) {
            cached=collect();
            source=new java.lang.ref.WeakReference<>(manager);
        }
        event.getRelevantPlayers().forEach(player->PacketDistributor.sendToPlayer(player,cached));
    }

    private static StructureSync collect() {
        var plans = new ArrayList<Plan>();
        var coilTag = TagKey.create(Registries.BLOCK, ResourceLocation.parse("orionstech:ebf_coils"));
        var coils = BuiltInRegistries.BLOCK.stream().filter(b -> b.defaultBlockState().is(coilTag))
                .filter(b -> grade(b)>0).sorted(Comparator.comparingInt(StructureSync::grade)).limit(256).toList();
        var catalog = new StructureChoices();
        addStation(plans,3,Substation.ACTIVE_TRANSFORMER.get(),catalog);
        for (int size=5;size<=SubstationStructure.MAX_SIZE;size+=2)
            addStation(plans,size,Substation.CONTROLLER.get(),catalog);
        addObservatory(plans,NFContent.OBSERVATORY_ID,NFContent.OBSERVATORY.get());
        addObservatory(plans,NFContent.CELESTIAL_CONTROL_TOWER_ID,NFContent.CELESTIAL_CONTROL_TOWER.get());
        int remaining=MAX_TOTAL_CELLS-plans.stream().mapToInt(p->p.cells.length).sum();
        for (var definition : MultiblockDefinitions.all()) {
            var id=definition.id();
            if (id.equals(ApiContent.TEST_MULTIBLOCK_ID)) continue;
            var controller=ApiContent.controllerStack(id);
            if (!(controller.getItem() instanceof BlockItem)) continue;
            for (var structure : definition.structures().values()) {
                long volume=(long)structure.width()*structure.height()*structure.depth();
                var offset=structure.controllerOffset();
                if (volume>MAX_CELLS || volume>remaining || plans.size()>=MAX_PLANS
                        || !inside(offset,structure.width(),structure.height(),structure.depth())) {
                    LOGGER.warn("Skipping unsupported structure preview {} / {}",id,structure.id());
                    continue;
                }
                Block casing=structure.casing()==null?Blocks.AIR:BuiltInRegistries.BLOCK.get(structure.casing());
                var plan=empty(id,structure.id(),controller,casing,structure.width(),structure.height(),structure.depth());
                var choices=catalog.rules(id,structure,casing);
                var result=MultiblockConstructionTerminalItem.plan(structure.controllerOffset(),Direction.NORTH,
                        definition,structure,pos->false,(pos,state)->{
                            int x=pos.getX(), y=pos.getY(), z=pos.getZ();
                            Block block=state.getBlock();
                            // 증류탑의 중간층마다 출력 해치 한 개를 놓는 예시.
                            if (id.equals(TowerRuntime.ID) && x==1 && z==0 && structure.keyAt(x,y,z)=='A')
                                block=ApiContent.fluidOutputHatch(NFVoltageTier.LV).get();
                            if (!coils.isEmpty() && state.is(coilTag)) block=coils.getFirst();
                            plan.set(x,y,z,block,choices.getOrDefault(structure.keyAt(x,y,z),Choices.FIXED));
                        });
                if (result.errorKey()!=null || plan.palette().size()>255) continue;
                plan.controllerAt(structure.controllerOffset());
                plans.add(plan);
                remaining-=plan.cells.length;
            }
        }
        return new StructureSync(List.copyOf(plans),coils);
    }

    private static boolean inside(BlockPos pos,int width,int height,int depth) {
        return pos.getX()>=0 && pos.getX()<width && pos.getY()>=0 && pos.getY()<height
                && pos.getZ()>=0 && pos.getZ()<depth;
    }

    private static int grade(Block block) { return EbfData.grade(BuiltInRegistries.BLOCK.getKey(block)); }

    private static Plan empty(ResourceLocation id,String variant,ItemStack controller,Block casing,int w,int h,int d) {
        var materials=new Materials(casing,new ArrayList<>(List.of(Blocks.AIR)),new ArrayList<>(List.of(Choices.FIXED)));
        return new Plan(id,variant,controller,new BlockPos(w,h,d),materials,new byte[w*h*d]);
    }

    private static void addStation(List<Plan> plans,int size,Block controller,StructureChoices catalog) {
        Block casing=size==3?Substation.HIGH_CURRENT_CASING.get():Substation.CASING.get();
        var plan=empty(BuiltInRegistries.BLOCK.getKey(controller),"size_"+size,new ItemStack(controller),casing,size,size,size);
        var rules=catalog.station(size);
        for(int y=0;y<size;y++) for(int z=0;z<size;z++) for(int x=0;x<size;x++) {
            int edges=(x==0||x==size-1?1:0)+(y==0||y==size-1?1:0)+(z==0||z==size-1?1:0);
            plan.set(x,y,z,SubstationStructure.starterBlock(size,x,y,z,Direction.NORTH).getBlock(),rules.get(Math.min(edges,2)));
        }
        plan.controllerAt(new BlockPos(size/2,size==3?1:0,0));
        plans.add(plan);
    }

    private static void addObservatory(List<Plan> plans, ResourceLocation id, Block controller) {
        dev.spacedcore.multiblock.MultiblockDefinitions.get(id).ifPresent(s->{
            if ((long)s.width()*s.height()*s.depth()>MAX_CELLS
                    || !inside(s.controllerOffset(),s.width(),s.height(),s.depth())) return;
            var plan=empty(id,"main",new ItemStack(controller),NFContent.ASTRONOMICAL_CASING.get(),s.width(),s.height(),s.depth());
            var choices=StructureChoices.observatory(s);
            if (!ObservatoryConstruction.plan(s,s.controllerOffset(),Direction.NORTH,
                    (pos,block)->plan.set(pos.getX(),pos.getY(),pos.getZ(),block,
                            choices.getOrDefault(s.keyAt(pos.getX(),pos.getY(),pos.getZ()),Choices.FIXED)))) return;
            plan.controllerAt(s.controllerOffset());
            if (plan.palette().size()<=256) plans.add(plan);
        });
    }
}
