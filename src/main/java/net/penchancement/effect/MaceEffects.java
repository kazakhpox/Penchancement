package net.penchancement.effect;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.penchancement.ModEnchantments;

/**
 * The mace enchantments. Both have a charge: hold use with the mace for a second ({@code MovementClient}).
 * <ul>
 * <li>Meteor: a smash attack sets its target and everything near it alight and pulls them down. Charged, it launches you up,
 * burning and hurting what stands around you.</li>
 * <li>Thunderstruck: a direct hit arcs to the creatures near the target. Charged, it launches you forward to hang in the air,
 * and a punch while hanging dashes you down at what you look at, for a smash.</li>
 * </ul>
 */
public final class MaceEffects {
    private static boolean chaining;

    private MaceEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(LivingIncomingDamageEvent.class, MaceEffects::meteorSmash);
        bus.addListener(LivingDamageEvent.Post.class, MaceEffects::thunderChain);
    }

    private static Player melee(net.minecraft.world.damagesource.DamageSource source) {
        return source.getEntity() instanceof Player player && source.getDirectEntity() == player ? player : null;
    }

    private static void meteorSmash(LivingIncomingDamageEvent event) {
        Player player = melee(event.getSource());
        if (player == null || !MaceItem.canSmashAttack(player)) {
            return;
        }
        int level = ModEnchantments.METEOR.level(player);
        if (level <= 0 || !(player.level() instanceof ServerLevel server)) {
            return;
        }
        LivingEntity target = event.getEntity();
        for (LivingEntity near : server.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(3.0),
                e -> e != player && e.isAlive())) {
            near.igniteForSeconds(3.0F * level);
            Vec3 v = near.getDeltaMovement();
            near.setDeltaMovement(v.x * 0.5, -1.2, v.z * 0.5);
            near.hurtMarked = true;
        }
        server.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY(0.2), target.getZ(), 30, 1.2, 0.2, 1.2, 0.05);
    }

    private static void thunderChain(LivingDamageEvent.Post event) {
        Player player = melee(event.getSource());
        if (player == null || chaining) {
            return;
        }
        int level = ModEnchantments.THUNDERSTRUCK.level(player);
        if (level <= 0 || !(player.level() instanceof ServerLevel server)) {
            return;
        }
        LivingEntity target = event.getEntity();
        int arcs = 1 + level;
        chaining = true;
        try {
            for (LivingEntity near : server.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(5.0),
                    e -> e != player && e != target && e.isAlive())) {
                if (arcs-- <= 0) {
                    break;
                }
                near.invulnerableTime = 0;
                near.hurt(server.damageSources().playerAttack(player), 2.0F + level);
                Vec3 from = target.position().add(0, target.getBbHeight() * 0.5, 0);
                Vec3 to = near.position().add(0, near.getBbHeight() * 0.5, 0);
                for (double t = 0; t <= 1.0; t += 0.1) {
                    Vec3 at = from.lerp(to, t);
                    server.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.0);
                }
            }
        } finally {
            chaining = false;
        }
        server.playSound(null, target.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.3F, 1.8F);
    }

    /** Meteor's charge, on the server: what stands within 3 blocks burns and is hurt as the player goes up. */
    public static void meteorLaunch(ServerPlayer player) {
        int level = ModEnchantments.METEOR.level(player);
        ServerLevel server = player.serverLevel();
        for (LivingEntity near : server.getEntitiesOfClass(LivingEntity.class, new AABB(player.blockPosition()).inflate(3.0),
                e -> e != player && e.isAlive())) {
            near.hurt(server.damageSources().playerAttack(player), 2.0F + 2.0F * level);
            near.igniteForSeconds(3.0F * level);
        }
        server.sendParticles(ParticleTypes.LAVA, player.getX(), player.getY(), player.getZ(), 12, 0.6, 0.1, 0.6, 0.0);
        server.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY(), player.getZ(), 1, 0, 0, 0, 0);
        server.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** Thunderstruck's charge and dash, on the server: sparks, and the dash counts as a long fall for the smash that ends it. */
    public static void thunder(ServerPlayer player, boolean dash) {
        ServerLevel server = player.serverLevel();
        server.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY(0.5), player.getZ(), 20, 0.4, 0.6, 0.4, 0.1);
        server.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.3F, 2.0F);
        if (dash) {
            player.fallDistance = Math.max(player.fallDistance, 3.0F);
        }
    }
}
