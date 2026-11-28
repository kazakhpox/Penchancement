package net.penchancement.effect;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.penchancement.ModEnchantments;

/**
 * Frostbite: a creature killed frozen with it is left standing as an ice statue (its drops fall as usual). A statue does nothing
 * and can be pushed about; any blow (or 30 seconds) shatters it, and the shards freeze everything within three blocks.
 */
public final class IceStatues {
    private static final String STATUE = "penchancement_statue";
    private static final String LEVEL = "penchancement_statue_level";
    private static final String AGE = "penchancement_statue_age";
    private static final int LIFETIME = 600;

    private IceStatues() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(LivingDeathEvent.class, IceStatues::onDeath);
        bus.addListener(LivingIncomingDamageEvent.class, IceStatues::onHurt);
        bus.addListener(EntityTickEvent.Post.class, IceStatues::onTick);
    }

    public static boolean isStatue(Entity entity) {
        return entity.getPersistentData().getBoolean(STATUE);
    }

    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player) || event.getSource().getDirectEntity() != player
                || !(event.getEntity() instanceof Mob dead) || isStatue(dead) || !dead.isFullyFrozen()
                || dead.getType().is(Tags.EntityTypes.BOSSES) || !(dead.level() instanceof ServerLevel level)) {
            return;
        }
        int frostbite = ModEnchantments.FROSTBITE.level(player);
        if (frostbite <= 0 || !(dead.getType().create(level) instanceof Mob statue)) {
            return;
        }
        CompoundTag data = dead.saveWithoutId(new CompoundTag());
        for (String key : new String[]{"UUID", "Health", "DeathTime", "HurtTime", "HurtByTimestamp", "Passengers", "leash", "active_effects", "Fire"}) {
            data.remove(key);
        }
        statue.load(data);
        statue.setUUID(java.util.UUID.randomUUID());
        statue.moveTo(dead.getX(), dead.getY(), dead.getZ(), dead.getYRot(), dead.getXRot());
        statue.setHealth(statue.getMaxHealth());
        statue.setNoAi(true);
        statue.setSilent(true);
        statue.setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            statue.setDropChance(slot, 0.0F);
        }
        statue.getPersistentData().putBoolean(STATUE, true);
        statue.getPersistentData().putInt(LEVEL, frostbite);
        statue.setTicksFrozen(statue.getTicksRequiredToFreeze() + 2);
        level.addFreshEntity(statue);
        // The creature's own fall-over is hidden: the statue stands in its place.
        dead.setInvisible(true);
        level.sendParticles(ParticleTypes.SNOWFLAKE, dead.getX(), dead.getY(0.5), dead.getZ(), 20, 0.4, 0.5, 0.4, 0.02);
        level.playSound(null, dead.blockPosition(), SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** A blow shatters a statue; fire, sunlight and the like only melt off it. */
    private static void onHurt(LivingIncomingDamageEvent event) {
        LivingEntity statue = event.getEntity();
        if (!isStatue(statue)) {
            return;
        }
        event.setCanceled(true);
        if (event.getSource().getEntity() != null || event.getSource().is(DamageTypeTags.IS_EXPLOSION)) {
            shatter(statue);
        }
    }

    private static void onTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide || !isStatue(entity) || !(entity instanceof LivingEntity statue)) {
            return;
        }
        statue.clearFire();
        statue.setTicksFrozen(statue.getTicksRequiredToFreeze() + 2);
        int age = statue.getPersistentData().getInt(AGE) + 1;
        statue.getPersistentData().putInt(AGE, age);
        if (age >= LIFETIME) {
            shatter(statue);
        }
    }

    private static void shatter(LivingEntity statue) {
        if (!(statue.level() instanceof ServerLevel level) || statue.isRemoved()) {
            return;
        }
        int frostbite = Math.max(1, statue.getPersistentData().getInt(LEVEL));
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(statue.blockPosition()).inflate(3.0),
                e -> e != statue && e.isAlive() && e.canFreeze() && !isStatue(e))) {
            near.setTicksFrozen(Math.max(near.getTicksFrozen(), near.getTicksRequiredToFreeze() + 60 * frostbite));
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                statue.getX(), statue.getY(0.5), statue.getZ(), 40, 0.4, 0.6, 0.4, 0.1);
        level.playSound(null, statue.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        statue.discard();
    }
}
