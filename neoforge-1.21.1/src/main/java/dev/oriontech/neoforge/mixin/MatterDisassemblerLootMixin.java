package dev.oriontech.neoforge.mixin;

import org.spongepowered.asm.mixin.injection.Redirect;
import dev.oriontech.neoforge.disassembler.MatterDisassemblerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.List;

@Mixin(Block.class)
public abstract class MatterDisassemblerLootMixin {
    // 드롭 생성 단계만 바꿔 doTileDrops, NeoForge 드롭 이벤트와 취소 처리를 유지한다.
    @Redirect(method="dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private static List<ItemStack> orionstech$originalBlock(BlockState state,ServerLevel level,BlockPos pos,
            BlockEntity be,Entity breaker,ItemStack tool){
        if(!MatterDisassemblerRuntime.preserve(breaker,tool,state))
            return Block.getDrops(state,level,pos,be,breaker,tool);
        var item=state.getBlock().asItem();
        if(be!=null){
            // 셜커 상자·탱크·기계가 자체적으로 부여한 컴포넌트와 별도 내용물 드롭은 그대로 둔다.
            var drops=Block.getDrops(state,level,pos,be,breaker,tool);
            if(drops.stream().anyMatch(stack->stack.is(item)))return drops;
        }
        return List.of(new ItemStack(item));
    }
}
