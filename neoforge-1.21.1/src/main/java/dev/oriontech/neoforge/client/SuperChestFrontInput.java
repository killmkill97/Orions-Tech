package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.superstorage.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/** Called before vanilla attack handling, so extracting never enters the mining/BreakEvent path. */
public final class SuperChestFrontInput {
    private static BlockPos held;
    private SuperChestFrontInput(){}
    public static SuperChestBlockEntity frontChest(Minecraft mc) {
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
            return null;
        return mc.level.getBlockEntity(hit.getBlockPos()) instanceof SuperChestBlockEntity chest
                && SuperChestInteractions.front(chest, hit.getDirection()) ? chest : null;
    }
    public static boolean intercept(boolean attackDown,boolean newPress){
        var mc=Minecraft.getInstance();
        if(!attackDown||mc.player==null||mc.level==null||mc.screen!=null){held=null;return false;}
        var chest = frontChest(mc);
        if(chest==null){held=null;return false;}
        if(!newPress&&chest.getBlockPos().equals(held))return true;
        if(!SuperChestInteractions.canExtract(mc.player,chest)){held=null;return false;}
        held=chest.getBlockPos();
        if(mc.gameMode!=null)mc.gameMode.stopDestroyBlock();
        PacketDistributor.sendToServer(new SuperChestInteractions.Extract(held));
        return true;
    }
}
