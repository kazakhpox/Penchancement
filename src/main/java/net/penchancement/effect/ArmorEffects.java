package net.penchancement.effect;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.penchancement.ModEnchantments;
import net.penchancement.Penchancement;

/**
 * The armour enchantments that are not about getting about.
 * <ul>
 * <li>Adrenaline (chestplate): the more health you are missing, the faster you move and the less damage you take.</li>
 * <li>Wardenspine (chestplate): whoever strikes you in melee is hurt and blinded; a blow from behind does much less.</li>
 * <li>E-Speed (boots): sprinting fills the E-Meter in 3 seconds, and the fuller it is the faster you run; with it full, hold
 * jump in the air to float while it drains ({@code MovementClient}).</li>
 * </ul>
 */
public final class ArmorEffects {
    private static final ResourceLocation ADRENALINE_SPEED = Penchancement.id("adrenaline_speed");
    private static final ResourceLocation E_SPEED = Penchancement.id("e_speed");
    /** Ticks of sprinting that fill the E-Meter. */
    public static final int E_METER_FULL = 60;
    private static final Map<Player, Integer> METERS = new WeakHashMap<>();

    private ArmorEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(PlayerTickEvent.Post.class, ArmorEffects::onTick);
        bus.addListener(LivingIncomingDamageEvent.class, ArmorEffects::adrenaline);
        bus.addListener(LivingIncomingDamageEvent.class, ArmorEffects::wardenspine);
    }

    private static double missing(LivingEntity entity) {
        return Math.max(0.0, 1.0 - entity.getHealth() / entity.getMaxHealth());
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (player.tickCount % 10 == 0) {
            int adrenaline = ModEnchantments.ADRENALINE.level(player);
            speed.removeModifier(ADRENALINE_SPEED);
            if (adrenaline > 0 && missing(player) > 0.0) {
                speed.addTransientModifier(new AttributeModifier(ADRENALINE_SPEED, missing(player) * 0.25 * (1 + adrenaline),
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        int eSpeed = ModEnchantments.E_SPEED.level(player);
        int meter = METERS.getOrDefault(player, 0);
        meter = eSpeed > 0 && player.isSprinting() ? Math.min(E_METER_FULL, meter + 1) : Math.max(0, meter - 3);
        METERS.put(player, meter);
        speed.removeModifier(E_SPEED);
        if (eSpeed > 0 && meter > 0) {
            speed.addTransientModifier(new AttributeModifier(E_SPEED, meter / (double) E_METER_FULL * 0.2 * (1 + eSpeed),
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** The server's own E-Meter for a player, for the client's float to drain. */
    public static void drainMeter(Player player, int amount) {
        METERS.computeIfPresent(player, (p, meter) -> Math.max(0, meter - amount));
    }

    public static int meter(Player player) {
        return METERS.getOrDefault(player, 0);
    }

    /** Adrenaline: up to 25% less damage per level, in proportion to missing health. */
    private static void adrenaline(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        int level = ModEnchantments.ADRENALINE.level(entity);
        if (level > 0) {
            event.setAmount((float) (event.getAmount() * (1.0 - Math.min(0.75, missing(entity) * 0.25 * level))));
        }
    }

    /**
     * Wardenspine: a melee attacker takes 1.5 damage per level and is blinded for 2 seconds per level; a blow from behind (more
     * than 110 degrees off where the wearer faces) does 30% less per level.
     */
    private static void wardenspine(LivingIncomingDamageEvent event) {
        LivingEntity wearer = event.getEntity();
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || event.getSource().getDirectEntity() != attacker
                || attacker == wearer || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.THORNS)) {
            return;
        }
        int level = ModEnchantments.WARDENSPINE.level(wearer);
        if (level <= 0) {
            return;
        }
        Vec3 facing = wearer.getViewVector(1.0F).multiply(1, 0, 1).normalize();
        Vec3 toAttacker = attacker.position().subtract(wearer.position()).multiply(1, 0, 1).normalize();
        if (facing.dot(toAttacker) < -0.34) {
            event.setAmount(event.getAmount() * (1.0F - Math.min(0.9F, 0.3F * level)));
        }
        attacker.hurt(wearer.damageSources().thorns(wearer), 1.5F * level);
        attacker.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40 * level, 0));
        if (wearer.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SCULK_SOUL, attacker.getX(), attacker.getY(0.6), attacker.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
            server.playSound(null, wearer.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 0.6F, 1.3F);
        }
    }
}
