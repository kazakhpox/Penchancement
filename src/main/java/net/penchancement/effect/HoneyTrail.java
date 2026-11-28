package net.penchancement.effect;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.penchancement.ModEnchantments;

/**
 * Sticky: walking leaves a trail of honey that lasts 5 seconds (plus 2.5 per level above I) and slows every creature but players
 * that steps in it.
 */
public final class HoneyTrail {
    private static final Map<ServerLevel, Map<BlockPos, Long>> TRAILS = new WeakHashMap<>();
    private static final Map<Player, Vec3> LAST_POS = new WeakHashMap<>();

    private HoneyTrail() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(PlayerTickEvent.Post.class, HoneyTrail::onPlayer);
        bus.addListener(LevelTickEvent.Post.class, HoneyTrail::onLevel);
    }

    private static void onPlayer(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 2 != 0) {
            return;
        }
        Vec3 last = LAST_POS.put(player, player.position());
        int level = ModEnchantments.STICKY.level(player);
        if (level <= 0 || !player.onGround() || last == null || last.distanceToSqr(player.position()) < 0.01) {
            return;
        }
        ServerLevel world = player.serverLevel();
        long until = world.getGameTime() + 100 + 50L * (level - 1);
        TRAILS.computeIfAbsent(world, w -> new HashMap<>()).put(player.blockPosition(), until);
        world.sendParticles(ParticleTypes.LANDING_HONEY, player.getX(), player.getY() + 0.05, player.getZ(), 2, 0.2, 0.0, 0.2, 0.0);
    }

    private static void onLevel(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 5 != 0) {
            return;
        }
        Map<BlockPos, Long> trail = TRAILS.get(level);
        if (trail == null || trail.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        trail.values().removeIf(until -> until < now);
        for (BlockPos pos : trail.keySet()) {
            for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), e -> !(e instanceof Player))) {
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
            }
            if (now % 20 == 0) {
                level.sendParticles(ParticleTypes.LANDING_HONEY, pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, 1, 0.3, 0.0, 0.3, 0.0);
            }
        }
    }

    /** For the dev tools: whether this block is honeyed. */
    public static boolean honeyed(ServerLevel level, BlockPos pos) {
        Map<BlockPos, Long> trail = TRAILS.get(level);
        return trail != null && trail.containsKey(pos);
    }
}
