package net.penchancement.effect;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.penchancement.ModEnchantments;

/**
 * The tool enchantments: on breaking a block, unless sneaking, more blocks go with it. Each extra block is broken as the player
 * would break it (drops, experience, the tool's wear, other mods' say), so the tool wears and levels up in Penchant per block.
 * <ul>
 * <li>Burrowing (pickaxe, shovel): the eight blocks around it, in the plane of the face you mined.</li>
 * <li>Extracting (pickaxe): the ore's whole vein, up to 8 blocks per level.</li>
 * <li>Lumberjack (axe): the whole trunk, up to 32 logs per level.</li>
 * </ul>
 */
public final class ToolEffects {
    /** Set while this class breaks blocks itself, so those breaks do not set off more. */
    private static boolean breaking;

    private ToolEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(BlockEvent.BreakEvent.class, ToolEffects::onBreak);
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (breaking || !(event.getPlayer() instanceof ServerPlayer player) || player.isShiftKeyDown()
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos origin = event.getPos();
        BlockState state = event.getState();
        List<BlockPos> more = List.of();
        if (ModEnchantments.BURROWING.level(player) > 0) {
            more = burrow(player, level, origin, state);
        } else if (ModEnchantments.EXTRACTING.level(player) > 0 && state.is(Tags.Blocks.ORES)) {
            more = connected(level, origin, other -> other.is(state.getBlock()), 8 * ModEnchantments.EXTRACTING.level(player), false);
        } else if (ModEnchantments.LUMBERJACK.level(player) > 0 && state.is(BlockTags.LOGS)) {
            more = connected(level, origin, other -> other.is(BlockTags.LOGS), 32 * ModEnchantments.LUMBERJACK.level(player), true);
        }
        if (more.isEmpty()) {
            return;
        }
        ItemStack tool = player.getMainHandItem();
        breaking = true;
        try {
            for (BlockPos pos : more) {
                if (tool.isEmpty() || player.getMainHandItem() != tool) {
                    break;
                }
                player.gameMode.destroyBlock(pos);
            }
        } finally {
            breaking = false;
        }
    }

    /** The eight neighbours of the mined block in the plane of the face the player is looking at, that this tool mines as well. */
    private static List<BlockPos> burrow(ServerPlayer player, ServerLevel level, BlockPos origin, BlockState state) {
        Vec3 eye = player.getEyePosition();
        Vec3 reach = eye.add(player.getLookAngle().scale(player.blockInteractionRange() + 1.0));
        BlockHitResult hit = level.clip(new ClipContext(eye, reach, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        Direction.Axis axis = hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(origin)
                ? hit.getDirection().getAxis() : Direction.Axis.Y;
        float hardness = state.getDestroySpeed(level, origin);
        ItemStack tool = player.getMainHandItem();
        List<BlockPos> out = new ArrayList<>();
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) {
                    continue;
                }
                BlockPos pos = switch (axis) {
                    case X -> origin.offset(0, a, b);
                    case Y -> origin.offset(a, 0, b);
                    case Z -> origin.offset(a, b, 0);
                };
                BlockState other = level.getBlockState(pos);
                float otherHardness = other.getDestroySpeed(level, pos);
                if (!other.isAir() && otherHardness >= 0 && otherHardness <= hardness + 1.5F && tool.isCorrectToolForDrops(other)) {
                    out.add(pos);
                }
            }
        }
        return out;
    }

    /** Blocks touching the origin (edges and corners too) that match, breadth first, up to {@code limit}; never below it if {@code upward}. */
    private static List<BlockPos> connected(ServerLevel level, BlockPos origin, java.util.function.Predicate<BlockState> match, int limit, boolean upward) {
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(origin);
        queue.add(origin);
        while (!queue.isEmpty() && out.size() < limit) {
            BlockPos at = queue.poll();
            for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (out.size() >= limit) {
                    break;
                }
                if ((upward && next.getY() < origin.getY()) || seen.contains(next)) {
                    continue;
                }
                BlockPos fixed = next.immutable();
                seen.add(fixed);
                if (match.test(level.getBlockState(fixed))) {
                    out.add(fixed);
                    queue.add(fixed);
                }
            }
        }
        return out;
    }
}
