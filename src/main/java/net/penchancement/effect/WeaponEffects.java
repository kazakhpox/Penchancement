package net.penchancement.effect;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.penchancement.ModEnchantments;

/**
 * The weapon enchantments, all on melee hits with the enchanted weapon in the main hand.
 * <ul>
 * <li>Berserk (sword): the more health you are missing, the harder you hit.</li>
 * <li>Frostbite (sword): hits freeze, as powder snow does; a frozen kill bursts and freezes what stands around it.</li>
 * <li>Beheading (axe): kills now and then drop their head.</li>
 * <li>Apex (hoe): a hit from out at arm's length is always critical.</li>
 * </ul>
 * Weapons level up in Penchant as they wear, as Penchant's own do.
 */
public final class WeaponEffects {
    private WeaponEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(LivingIncomingDamageEvent.class, WeaponEffects::berserk);
        bus.addListener(LivingDamageEvent.Post.class, WeaponEffects::frostbite);
        bus.addListener(LivingDeathEvent.class, WeaponEffects::frozenBurst);
        bus.addListener(LivingDropsEvent.class, WeaponEffects::beheading);
        bus.addListener(CriticalHitEvent.class, WeaponEffects::apex);
    }

    /** The player who struck this blow with their own hand, or null for anything else (arrows, explosions, thorns). */
    private static Player meleeAttacker(net.minecraft.world.damagesource.DamageSource source) {
        return source.getEntity() instanceof Player player && source.getDirectEntity() == player ? player : null;
    }

    /** Berserk: up to 2 more damage per level, in proportion to the attacker's missing health. */
    private static void berserk(LivingIncomingDamageEvent event) {
        Player player = meleeAttacker(event.getSource());
        if (player == null) {
            return;
        }
        int level = ModEnchantments.BERSERK.level(player);
        if (level > 0) {
            float missing = 1.0F - player.getHealth() / player.getMaxHealth();
            event.setAmount(event.getAmount() + 2.0F * level * missing);
        }
    }

    /** Frostbite: each hit adds three seconds of freezing per level, on top of what the target already has. */
    private static void frostbite(LivingDamageEvent.Post event) {
        Player player = meleeAttacker(event.getSource());
        LivingEntity target = event.getEntity();
        if (player == null || !target.canFreeze()) {
            return;
        }
        int level = ModEnchantments.FROSTBITE.level(player);
        if (level > 0) {
            target.setTicksFrozen(Math.min(target.getTicksFrozen() + 60 * level, target.getTicksRequiredToFreeze() + 140 * level));
            if (target.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY(0.6), target.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
            }
        }
    }

    /** A creature killed frozen with Frostbite shatters into ice that freezes everything within two blocks. */
    private static void frozenBurst(LivingDeathEvent event) {
        Player player = meleeAttacker(event.getSource());
        LivingEntity dead = event.getEntity();
        if (player == null || !dead.isFullyFrozen() || !(dead.level() instanceof ServerLevel server)) {
            return;
        }
        int level = ModEnchantments.FROSTBITE.level(player);
        if (level <= 0) {
            return;
        }
        for (LivingEntity near : server.getEntitiesOfClass(LivingEntity.class, new AABB(dead.blockPosition()).inflate(2.0),
                e -> e != dead && e != player && e.isAlive() && e.canFreeze())) {
            near.setTicksFrozen(Math.max(near.getTicksFrozen(), near.getTicksRequiredToFreeze() + 60 * level));
        }
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                dead.getX(), dead.getY(0.5), dead.getZ(), 30, 0.4, 0.5, 0.4, 0.1);
        server.playSound(null, dead.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 1.2F);
    }

    /** Beheading: a 4% chance per level that a kill drops its head; a player's head at five times that. */
    private static void beheading(LivingDropsEvent event) {
        Player player = meleeAttacker(event.getSource());
        LivingEntity dead = event.getEntity();
        if (player == null) {
            return;
        }
        int level = ModEnchantments.BEHEADING.level(player);
        ItemStack head = level > 0 ? headOf(dead) : ItemStack.EMPTY;
        if (head.isEmpty()) {
            return;
        }
        float chance = 0.04F * level * (dead instanceof Player ? 5 : 1);
        if (dead.getRandom().nextFloat() < chance) {
            event.getDrops().add(new ItemEntity(dead.level(), dead.getX(), dead.getY(), dead.getZ(), head));
        }
    }

    private static ItemStack headOf(LivingEntity entity) {
        EntityType<?> type = entity.getType();
        if (type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED || type == EntityType.ZOMBIE_VILLAGER) {
            return new ItemStack(Items.ZOMBIE_HEAD);
        }
        if (type == EntityType.SKELETON || type == EntityType.STRAY || type == EntityType.BOGGED) {
            return new ItemStack(Items.SKELETON_SKULL);
        }
        if (type == EntityType.WITHER_SKELETON) {
            return new ItemStack(Items.WITHER_SKELETON_SKULL);
        }
        if (type == EntityType.CREEPER) {
            return new ItemStack(Items.CREEPER_HEAD);
        }
        if (type == EntityType.PIGLIN || type == EntityType.PIGLIN_BRUTE || type == EntityType.ZOMBIFIED_PIGLIN) {
            return new ItemStack(Items.PIGLIN_HEAD);
        }
        if (entity instanceof Player victim) {
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            head.set(DataComponents.PROFILE, new ResolvableProfile(victim.getGameProfile()));
            return head;
        }
        return ItemStack.EMPTY;
    }

    /** Apex: from 2.5 blocks away or more, a hit is a critical one, without the jump. */
    private static void apex(CriticalHitEvent event) {
        Player player = event.getEntity();
        if (ModEnchantments.APEX.level(player) > 0 && player.distanceTo(event.getTarget()) >= 2.5F && !event.isCriticalHit()) {
            // Off the vanilla critical path NeoForge hands over a multiplier of 1: the critical one is set here.
            event.setCriticalHit(true);
            event.setDamageMultiplier(Math.max(event.getDamageMultiplier(), 1.5F));
        }
    }
}
