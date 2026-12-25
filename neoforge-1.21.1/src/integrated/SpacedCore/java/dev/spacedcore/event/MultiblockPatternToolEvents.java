package dev.spacedcore.event;

import dev.spacedcore.item.MultiblockAreaSelectorItem;
import dev.spacedcore.item.MultiblockConnectedSelectorItem;
import dev.spacedcore.item.MultiblockPatternToolItem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class MultiblockPatternToolEvents {
    private static final Map<RecentUseKey, Long> RECENT_BLOCK_USES = new HashMap<>();

    private MultiblockPatternToolEvents() {
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().isSpectator()) return;
        boolean handled = handleBlockUse(
                event.getEntity(),
                event.getHand(),
                event.getLevel(),
                event.getPos()
        );
        if (!handled) {
            return;
        }

        rememberBlockUse(event.getEntity(), event.getHand(), event.getLevel().isClientSide(), event.getLevel().getGameTime());

        if (event.getLevel().isClientSide()) {
            return;
        }

        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        event.setCanceled(true);
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity().isSpectator()) return;
        BlockHitResult blockHitResult = lookedBlockHit(event.getEntity(), event.getLevel());
        if (blockHitResult != null) {
            if (wasBlockUseThisTick(event.getEntity(), event.getHand(), event.getLevel().isClientSide(), event.getLevel().getGameTime())) {
                return;
            }

            boolean handled = handleBlockUse(
                    event.getEntity(),
                    event.getHand(),
                    event.getLevel(),
                    blockHitResult.getBlockPos()
            );
            if (!handled) {
                return;
            }

            rememberBlockUse(event.getEntity(), event.getHand(), event.getLevel().isClientSide(), event.getLevel().getGameTime());
            if (event.getLevel().isClientSide()) {
                return;
            }

            event.setCancellationResult(InteractionResult.sidedSuccess(false));
            event.setCanceled(true);
            return;
        }

        boolean handled = MultiblockPatternToolItem.handleRightClickAir(
                event.getEntity(),
                event.getHand(),
                event.getLevel()
        ) || MultiblockAreaSelectorItem.handleRightClickAir(
                event.getEntity(),
                event.getHand(),
                event.getLevel()
        ) || MultiblockConnectedSelectorItem.handleRightClickAir(
                event.getEntity(),
                event.getHand(),
                event.getLevel()
        );
        if (!handled) {
            return;
        }

        if (event.getLevel().isClientSide()) {
            return;
        }

        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        event.setCanceled(true);
    }

    private static boolean handleBlockUse(
            Player player,
            InteractionHand hand,
            net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos
    ) {
        return MultiblockPatternToolItem.handleRightClickBlock(
                player,
                hand,
                level,
                pos
        ) || MultiblockAreaSelectorItem.handleRightClickBlock(
                player,
                hand,
                level,
                pos
        ) || MultiblockConnectedSelectorItem.handleRightClickBlock(
                player,
                hand,
                level,
                pos
        );
    }

    private static BlockHitResult lookedBlockHit(Player player, net.minecraft.world.level.Level level) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.x * player.blockInteractionRange(), look.y * player.blockInteractionRange(), look.z * player.blockInteractionRange());
        HitResult hitResult = level.clip(new ClipContext(
                eye,
                end,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                player
        ));
        return hitResult.getType() == HitResult.Type.BLOCK ? (BlockHitResult) hitResult : null;
    }

    private static void rememberBlockUse(Player player, InteractionHand hand, boolean clientSide, long gameTime) {
        RECENT_BLOCK_USES.put(new RecentUseKey(player.getUUID(), hand, clientSide), gameTime);
    }

    private static boolean wasBlockUseThisTick(Player player, InteractionHand hand, boolean clientSide, long gameTime) {
        Long lastUseTime = RECENT_BLOCK_USES.get(new RecentUseKey(player.getUUID(), hand, clientSide));
        return lastUseTime != null && gameTime - lastUseTime <= 1L;
    }

    private record RecentUseKey(UUID playerId, InteractionHand hand, boolean clientSide) {
    }
}
