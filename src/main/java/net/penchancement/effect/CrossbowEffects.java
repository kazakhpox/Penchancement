package net.penchancement.effect;

import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.penchancement.ModEnchantments;
import org.joml.Vector3f;

/**
 * The crossbow enchantments. What a crossbow carrying them loads and shoots is changed by {@code ProjectileWeaponItemMixin}
 * (ammunition) and {@code CrossbowItemMixin} (the projectile); these shots are snowballs dressed as their item, marked here.
 * <ul>
 * <li>Brimstone: a laser instead of a bolt. It goes through every creature in its way, past armour, and hits harder the further
 * it has gone; it costs the shooter health.</li>
 * <li>Scatter: loads amethyst shards (and arrows), and a shard bursts into a spray of them.</li>
 * <li>Torch: loads torches only, and charges fast. A torch sets what it hits alight; shot sneaking, it is placed where it lands.</li>
 * </ul>
 */
public final class CrossbowEffects {
    private static final String KIND = "penchancement_shot";
    private static final String LEVEL = "penchancement_shot_level";
    private static final String SNEAKING = "penchancement_shot_sneaking";
    private static final Vector3f BRIMSTONE_RED = new Vector3f(1.0F, 0.25F, 0.1F);

    private CrossbowEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(EntityJoinLevelEvent.class, CrossbowEffects::onShot);
        bus.addListener(ProjectileImpactEvent.class, CrossbowEffects::onImpact);
    }

    /** What a crossbow with these enchantments loads, from what it would. */
    public static Predicate<ItemStack> ammo(ItemStack crossbow, Predicate<ItemStack> original) {
        if (ModEnchantments.TORCH.levelOn(crossbow) > 0) {
            return stack -> stack.is(Items.TORCH);
        }
        if (ModEnchantments.SCATTER.levelOn(crossbow) > 0) {
            return original.or(stack -> stack.is(Items.AMETHYST_SHARD));
        }
        return original;
    }

    /** The shot a crossbow with these enchantments makes of its ammunition, or null for the usual one. */
    public static Projectile projectile(Level level, LivingEntity shooter, ItemStack crossbow, ItemStack ammo) {
        String kind;
        int enchantment;
        ItemStack look;
        if ((enchantment = ModEnchantments.BRIMSTONE.levelOn(crossbow)) > 0) {
            kind = "brimstone";
            look = new ItemStack(Items.FIRE_CHARGE);
        } else if ((enchantment = ModEnchantments.TORCH.levelOn(crossbow)) > 0 && ammo.is(Items.TORCH)) {
            kind = "torch";
            look = new ItemStack(Items.TORCH);
        } else if ((enchantment = ModEnchantments.SCATTER.levelOn(crossbow)) > 0 && ammo.is(Items.AMETHYST_SHARD)) {
            kind = "scatter";
            look = new ItemStack(Items.AMETHYST_SHARD);
        } else {
            return null;
        }
        Snowball shot = new Snowball(level, shooter);
        shot.setItem(look);
        shot.getPersistentData().putString(KIND, kind);
        shot.getPersistentData().putInt(LEVEL, enchantment);
        shot.getPersistentData().putBoolean(SNEAKING, shooter.isShiftKeyDown());
        return shot;
    }

    private static String kind(net.minecraft.world.entity.Entity entity) {
        return entity.getPersistentData().getString(KIND);
    }

    private static void onShot(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Snowball shot) || shot.tickCount > 0
                || shot.getPersistentData().getBoolean("penchancement_burst")) {
            return;
        }
        String kind = kind(shot);
        int enchantment = shot.getPersistentData().getInt(LEVEL);
        if (kind.equals("brimstone")) {
            event.setCanceled(true);
            if (shot.getOwner() instanceof LivingEntity shooter) {
                brimstone(level, shooter, shot.getDeltaMovement().normalize(), enchantment);
            }
        } else if (kind.equals("scatter")) {
            shot.getPersistentData().putBoolean("penchancement_burst", true);
            Vec3 velocity = shot.getDeltaMovement();
            for (int i = 0; i < 5 + 2 * enchantment; i++) {
                Snowball shard = new Snowball(level, shot.getX(), shot.getY(), shot.getZ());
                shard.setOwner(shot.getOwner());
                shard.setItem(new ItemStack(Items.AMETHYST_SHARD));
                shard.getPersistentData().putString(KIND, "scatter");
                shard.getPersistentData().putInt(LEVEL, enchantment);
                shard.getPersistentData().putBoolean("penchancement_burst", true);
                double spread = 0.12 * velocity.length();
                shard.setDeltaMovement(velocity.add(level.random.triangle(0, spread), level.random.triangle(0, spread), level.random.triangle(0, spread)));
                level.addFreshEntity(shard);
            }
            level.playSound(null, shot.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0F, 1.2F);
        }
    }

    /**
     * Brimstone's laser: 64 blocks from the shooter's eye, stopped only by blocks. 5 damage plus 2 per level, half as much again
     * at 32 blocks and twice at 64, past armour, to every creature on the way. The shooter pays 1 health plus 1 per level, never
     * the last.
     */
    private static void brimstone(ServerLevel level, LivingEntity shooter, Vec3 direction, int enchantment) {
        Vec3 from = shooter.getEyePosition();
        Vec3 to = from.add(direction.scale(64));
        BlockHitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (wall.getType() != HitResult.Type.MISS) {
            to = wall.getLocation();
        }
        final Vec3 end = to;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(1.0),
                e -> e != shooter && e.isAlive() && e.getBoundingBox().inflate(0.3).clip(from, end).isPresent())) {
            double distance = from.distanceTo(target.position());
            float damage = (float) ((5.0 + 2.0 * enchantment) * (1.0 + Math.min(distance, 64.0) / 64.0));
            target.invulnerableTime = 0;
            target.hurt(level.damageSources().indirectMagic(shooter, shooter), damage);
        }
        for (double d = 0.5; d < from.distanceTo(end); d += 0.5) {
            Vec3 at = from.add(direction.scale(d));
            level.sendParticles(new DustParticleOptions(BRIMSTONE_RED, 1.5F), at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0.0);
        }
        level.playSound(null, shooter.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.6F, 1.5F);
        float cost = Math.min(1.0F + enchantment, shooter.getHealth() - 1.0F);
        if (cost > 0) {
            shooter.hurt(level.damageSources().magic(), cost);
        }
    }

    private static void onImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof Snowball shot) || !(shot.level() instanceof ServerLevel level)) {
            return;
        }
        String kind = kind(shot);
        int enchantment = shot.getPersistentData().getInt(LEVEL);
        HitResult hit = event.getRayTraceResult();
        if (kind.equals("scatter") && hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity target) {
            target.invulnerableTime = 0;
            target.hurt(level.damageSources().thrown(shot, shot.getOwner()), 2.0F + 0.5F * enchantment);
        } else if (kind.equals("torch")) {
            if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity target) {
                target.hurt(level.damageSources().thrown(shot, shot.getOwner()), 2.0F);
                target.igniteForSeconds(3.0F * enchantment);
            } else if (hit instanceof BlockHitResult blockHit && shot.getPersistentData().getBoolean(SNEAKING)) {
                placeTorch(level, blockHit);
            }
        }
    }

    private static void placeTorch(ServerLevel level, BlockHitResult hit) {
        Direction face = hit.getDirection();
        BlockPos at = hit.getBlockPos().relative(face);
        if (!level.getBlockState(at).canBeReplaced() || face == Direction.DOWN) {
            return;
        }
        BlockState torch = face == Direction.UP ? Blocks.TORCH.defaultBlockState()
                : Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, face);
        if (torch.canSurvive(level, at)) {
            level.setBlockAndUpdate(at, torch);
            level.playSound(null, at, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
    }

    /** For the dev tools. */
    public static boolean isShot(net.minecraft.world.entity.Entity entity, String kind) {
        return kind(entity).equals(kind);
    }
}
