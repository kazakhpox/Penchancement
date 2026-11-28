package net.penchancement.effect;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.penchancement.ModEnchantments;

/**
 * The trident enchantments.
 * <ul>
 * <li>Leech: melee hits heal you 20% of their damage per level. A thrown trident sticks in what it hits for 3 seconds,
 * draining it twice a second and healing you as much.</li>
 * <li>Warp: a thrown trident that misses and hits a block takes you there.</li>
 * </ul>
 */
public final class TridentEffects {
    private static final String LEECHING = "penchancement_leeching";
    private static final String LEECH_TICKS = "penchancement_leech_ticks";
    private static final String WARPED = "penchancement_warped";

    private TridentEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(LivingDamageEvent.Post.class, TridentEffects::leechMelee);
        bus.addListener(ProjectileImpactEvent.class, TridentEffects::onImpact);
        bus.addListener(EntityTickEvent.Post.class, TridentEffects::onTick);
    }

    private static void leechMelee(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof Player player && event.getSource().getDirectEntity() == player) {
            int level = ModEnchantments.LEECH.level(player);
            if (level > 0) {
                player.heal(event.getNewDamage() * 0.2F * level);
            }
        }
    }

    private static int levelOn(ThrownTrident trident, ModEnchantments enchantment) {
        ItemStack stack = trident.getWeaponItem();
        return stack == null ? 0 : enchantment.levelOn(stack);
    }

    private static void onImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof ThrownTrident trident) || !(trident.level() instanceof ServerLevel level)) {
            return;
        }
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity target
                && levelOn(trident, ModEnchantments.LEECH) > 0 && !trident.getPersistentData().contains(LEECHING)) {
            trident.getPersistentData().putInt(LEECHING, target.getId());
            trident.getPersistentData().putInt(LEECH_TICKS, 0);
        }
        if (event.getRayTraceResult() instanceof BlockHitResult hit && levelOn(trident, ModEnchantments.WARP) > 0
                && !trident.getPersistentData().getBoolean(WARPED) && trident.getOwner() instanceof ServerPlayer owner
                && owner.level() == level) {
            trident.getPersistentData().putBoolean(WARPED, true);
            Vec3 at = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.6));
            level.sendParticles(ParticleTypes.PORTAL, owner.getX(), owner.getY(0.5), owner.getZ(), 30, 0.3, 0.6, 0.3, 0.2);
            owner.teleportTo(level, at.x, Math.max(at.y - 0.5, hit.getBlockPos().getY() + (hit.getDirection() == net.minecraft.core.Direction.UP ? 1.0 : 0.0)),
                    at.z, owner.getYRot(), owner.getXRot());
            owner.resetFallDistance();
            level.playSound(null, owner.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.2F);
        }
    }

    /** Leech: a thrown trident held in its target, draining it. */
    private static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ThrownTrident trident) || !(trident.level() instanceof ServerLevel level)
                || !trident.getPersistentData().contains(LEECHING)) {
            return;
        }
        int ticks = trident.getPersistentData().getInt(LEECH_TICKS) + 1;
        Entity held = level.getEntity(trident.getPersistentData().getInt(LEECHING));
        if (ticks > 60 || !(held instanceof LivingEntity target) || !target.isAlive()) {
            trident.getPersistentData().remove(LEECHING);
            trident.setNoGravity(false);
            return;
        }
        trident.getPersistentData().putInt(LEECH_TICKS, ticks);
        trident.setNoGravity(true);
        trident.setDeltaMovement(Vec3.ZERO);
        trident.setPos(target.getX(), target.getY(0.6), target.getZ());
        if (ticks % 10 == 0) {
            int leech = levelOn(trident, ModEnchantments.LEECH);
            float drain = 1.0F + 0.5F * leech;
            target.invulnerableTime = 0;
            target.hurt(level.damageSources().trident(trident, trident.getOwner()), drain);
            if (trident.getOwner() instanceof LivingEntity owner) {
                owner.heal(drain);
            }
            level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, target.getX(), target.getY(0.8), target.getZ(), 3, 0.2, 0.2, 0.2, 0.0);
        }
    }

    /** For the dev tools. */
    public static boolean leeching(Entity trident) {
        return trident.getPersistentData().contains(LEECHING);
    }
}
