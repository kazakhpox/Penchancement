package net.penchancement.ability;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;

import archives.tater.penchant.component.EnchantmentProgress;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.penchancement.ModEnchantments;

/**
 * The server's side of the abilities: it trusts the client with movement, as Minecraft does, and does the rest. Every use counts
 * towards the enchantment's next level in Penchant; abilities held over time count once per {@link Ability#interval}.
 */
public final class ServerAbilities {
    private static final Map<Player, State> STATES = new WeakHashMap<>();

    private static final class State {
        final Map<Ability, Long> lastProgress = new EnumMap<>(Ability.class);
        boolean slamming;
        boolean wasInWater;
        long lastSurface;
    }

    private ServerAbilities() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(LivingFallEvent.class, ServerAbilities::onFall);
        bus.addListener(PlayerTickEvent.Post.class, ServerAbilities::onTick);
    }

    private static State state(Player player) {
        return STATES.computeIfAbsent(player, p -> new State());
    }

    public static void handle(AbilityPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        Ability ability = payload.ability();
        if (ability.enchantment.level(player) <= 0) {
            return;
        }
        State state = state(player);
        switch (ability) {
            case SLAM -> state.slamming = true;
            case SURFACE -> state.lastSurface = player.level().getGameTime();
            case E_FLOAT -> net.penchancement.effect.ArmorEffects.drainMeter(player, 20);
            case DELAY_LAUNCH -> net.penchancement.effect.BowEffects.launchAll(player);
            case METEOR_LAUNCH -> net.penchancement.effect.MaceEffects.meteorLaunch(player);
            case THUNDER_LAUNCH -> net.penchancement.effect.MaceEffects.thunder(player, false);
            case THUNDER_DASH -> net.penchancement.effect.MaceEffects.thunder(player, true);
            default -> {
            }
        }
        if (ability != Ability.SLAM && ability != Ability.SURFACE && ability != Ability.DELAY_LAUNCH && ability != Ability.THUNDER_DASH) {
            player.resetFallDistance();
        }
        progress(player, state, ability);
    }

    /** One point of Penchant progress for the item carrying the enchantment, at most once per the ability's interval. */
    private static void progress(ServerPlayer player, State state, Ability ability) {
        long now = player.level().getGameTime();
        Long last = state.lastProgress.get(ability);
        if (last != null && now - last < Math.max(ability.interval, 4)) {
            return;
        }
        state.lastProgress.put(ability, now);
        ItemStack stack = ability.enchantment.carrier(player);
        if (!stack.isEmpty()) {
            EnchantmentProgress.addToProgress(stack, 1, player);
        }
    }

    /** Bouncy takes no fall damage; a slam lands with a blow instead of a fall. */
    private static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (ModEnchantments.BOUNCY.level(player) > 0) {
            event.setDamageMultiplier(0.0F);
        }
        State state = STATES.get(player);
        if (state != null && state.slamming) {
            event.setDamageMultiplier(0.0F);
            slam(player, state);
        }
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        State state = STATES.get(player);
        if (state == null && ModEnchantments.BUOY.level(player) <= 0) {
            return;
        }
        state = state(player);
        if (state.slamming && player.onGround()) {
            slam(player, state);
        }
        // Buoy: a burst of speed on leaving the water.
        boolean inWater = player.isInWater();
        int buoy = ModEnchantments.BUOY.level(player);
        if (state.wasInWater && !inWater && buoy > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40 + 20 * buoy, buoy - 1, false, false, true));
        }
        state.wasInWater = inWater;
    }

    /** Slide's slam: everything near is thrown away from where the player landed. */
    private static void slam(ServerPlayer player, State state) {
        state.slamming = false;
        int level = ModEnchantments.SLIDE.level(player);
        ServerLevel level0 = player.serverLevel();
        double radius = 2.5 + level;
        for (LivingEntity target : level0.getEntitiesOfClass(LivingEntity.class, new AABB(player.blockPosition()).inflate(radius),
                e -> e != player && e.isAlive() && !e.isSpectator())) {
            Vec3 away = target.position().subtract(player.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1.0E-4) {
                away = new Vec3(1, 0, 0);
            }
            away = away.normalize().scale(0.6 + 0.2 * level);
            target.push(away.x, 0.35 + 0.1 * level, away.z);
            target.hurtMarked = true;
        }
        level0.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.1, player.getZ(), 2, 0.4, 0.0, 0.4, 0.0);
        level0.playSound(null, player.blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.0F, 0.9F);
    }

    /** For the dev tools: whether a slam is on its way down. */
    public static boolean slamming(Player player) {
        State state = STATES.get(player);
        return state != null && state.slamming;
    }

}
