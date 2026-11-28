package net.penchancement.effect;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.penchancement.ModEnchantments;

/**
 * The bow enchantments, on the arrows a bow carrying them shoots.
 * <ul>
 * <li>Chaos: each arrow carries a random harmful effect, or a helpful one if you sneak as you shoot.</li>
 * <li>Delay: arrows stop where they are shot and hang there, hitting harder the longer they wait, for up to 3 seconds; punch
 * (left click) to send them off early, and sneak as they go to send them where you look.</li>
 * <li>Phasing: arrows fly straight, with no gravity, through blocks and past shields, for 5 seconds.</li>
 * </ul>
 */
public final class BowEffects {
    private static final String PHASING = "penchancement_phasing";
    private static final int DELAY_MAX = 60;
    private static final List<Holder<MobEffect>> HARMFUL = List.of(MobEffects.POISON, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS,
            MobEffects.BLINDNESS, MobEffects.DIG_SLOWDOWN, MobEffects.LEVITATION, MobEffects.CONFUSION, MobEffects.HUNGER, MobEffects.GLOWING,
            MobEffects.WITHER);
    private static final List<Holder<MobEffect>> HELPFUL = List.of(MobEffects.MOVEMENT_SPEED, MobEffects.REGENERATION, MobEffects.DAMAGE_BOOST,
            MobEffects.DAMAGE_RESISTANCE, MobEffects.JUMP, MobEffects.FIRE_RESISTANCE, MobEffects.ABSORPTION, MobEffects.NIGHT_VISION,
            MobEffects.SLOW_FALLING, MobEffects.WATER_BREATHING);

    private static final Map<AbstractArrow, Delayed> DELAYED = new WeakHashMap<>();

    private static final class Delayed {
        final Vec3 velocity;
        final double damage;
        final int level;
        int ticks;

        Delayed(Vec3 velocity, double damage, int level) {
            this.velocity = velocity;
            this.damage = damage;
            this.level = level;
        }
    }

    private BowEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(EntityJoinLevelEvent.class, BowEffects::onShot);
        bus.addListener(EntityTickEvent.Pre.class, BowEffects::onTick);
        bus.addListener(ProjectileImpactEvent.class, BowEffects::onImpact);
        bus.addListener(LivingShieldBlockEvent.class, event -> {
            if (event.getDamageSource().getDirectEntity() instanceof AbstractArrow arrow && arrow.getPersistentData().getBoolean(PHASING)) {
                event.setBlocked(false);
            }
        });
    }

    private static void onShot(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof AbstractArrow arrow) || arrow.tickCount > 0
                || !(arrow.getOwner() instanceof Player player) || arrow.getPersistentData().getBoolean("penchancement_seen")) {
            return;
        }
        arrow.getPersistentData().putBoolean("penchancement_seen", true);
        ItemStack bow = arrow.getWeaponItem();
        if (bow == null || bow.isEmpty()) {
            return;
        }
        int chaos = ModEnchantments.CHAOS.levelOn(bow);
        if (chaos > 0 && arrow instanceof Arrow tipped) {
            List<Holder<MobEffect>> pool = player.isShiftKeyDown() ? HELPFUL : HARMFUL;
            Holder<MobEffect> effect = pool.get(player.getRandom().nextInt(pool.size()));
            tipped.addEffect(new MobEffectInstance(effect, effect.value().isInstantenous() ? 1 : 100 * chaos, chaos - 1));
        }
        int phasing = ModEnchantments.PHASING.levelOn(bow);
        if (phasing > 0) {
            arrow.setNoGravity(true);
            arrow.getPersistentData().putBoolean(PHASING, true);
        }
        int delay = ModEnchantments.DELAY.levelOn(bow);
        if (delay > 0) {
            DELAYED.put(arrow, new Delayed(arrow.getDeltaMovement(), arrow.getBaseDamage(), delay));
            arrow.setDeltaMovement(Vec3.ZERO);
            arrow.setNoGravity(true);
        }
    }

    private static void onTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow) || arrow.level().isClientSide) {
            return;
        }
        Delayed delayed = DELAYED.get(arrow);
        if (delayed != null) {
            delayed.ticks++;
            arrow.setDeltaMovement(Vec3.ZERO);
            if (arrow.level() instanceof ServerLevel server && delayed.ticks % 5 == 0) {
                server.sendParticles(ParticleTypes.ENCHANTED_HIT, arrow.getX(), arrow.getY(), arrow.getZ(), 2, 0.05, 0.05, 0.05, 0.0);
            }
            if (delayed.ticks >= DELAY_MAX) {
                launch(arrow, delayed);
            }
        }
        if (arrow.getPersistentData().getBoolean(PHASING)) {
            if (arrow.tickCount > 100) {
                arrow.discard();
                return;
            }
            // Inside a block an arrow sticks before it can be told it hit; it flies without physics until it is out again.
            BlockPos at = arrow.blockPosition();
            boolean inBlock = !arrow.level().getBlockState(at).getCollisionShape(arrow.level(), at).isEmpty();
            arrow.setNoPhysics(inBlock);
        }
    }

    /** Phasing arrows fly on through blocks. */
    private static void onImpact(ProjectileImpactEvent event) {
        if (event.getProjectile() instanceof AbstractArrow arrow && arrow.getPersistentData().getBoolean(PHASING)
                && event.getRayTraceResult().getType() == HitResult.Type.BLOCK) {
            event.setCanceled(true);
        }
    }

    private static void launch(AbstractArrow arrow, Delayed delayed) {
        DELAYED.remove(arrow);
        arrow.setNoGravity(arrow.getPersistentData().getBoolean(PHASING));
        Vec3 velocity = delayed.velocity;
        if (arrow.getOwner() instanceof Player owner && owner.isShiftKeyDown()) {
            velocity = owner.getLookAngle().scale(delayed.velocity.length());
        }
        arrow.shoot(velocity.x, velocity.y, velocity.z, (float) velocity.length(), 0.0F);
        arrow.setBaseDamage(delayed.damage * (1.0 + 0.5 * delayed.level * Math.min(1.0, delayed.ticks / (double) DELAY_MAX)));
        arrow.level().playSound(null, arrow.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 0.8F, 1.4F);
    }

    /** Delay: the player's punch sends every one of their waiting arrows off. */
    public static void launchAll(Player player) {
        for (var entry : List.copyOf(DELAYED.entrySet())) {
            if (entry.getKey().getOwner() == player) {
                launch(entry.getKey(), entry.getValue());
            }
        }
    }

    /** For the dev tools. */
    public static boolean delayed(Entity arrow) {
        return arrow instanceof AbstractArrow a && DELAYED.containsKey(a);
    }
}
