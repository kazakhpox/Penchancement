package net.penchancement.effect;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.penchancement.ModEnchantments;

/**
 * The shovel's and the fishing rod's enchantments.
 * <ul>
 * <li>Scooping (shovel): more damage, counts as Looting, and use on a creature standing on soft ground (what a shovel digs)
 * buries it up to its middle for 3 seconds per level, unable to move.</li>
 * <li>Disarm (rod): reeling in a hooked creature pulls the item out of its hand to you; a hooked player's item goes on
 * cooldown instead.</li>
 * <li>Grapple (rod): the bobber latches onto the block it hits, and reeling in pulls you to it; a hooked creature is reeled in
 * harder. No fall damage after a pull.</li>
 * </ul>
 */
public final class ShovelRodEffects {
    private static final String BURIED = "penchancement_buried";
    private static final String BURIED_AI = "penchancement_buried_ai";
    private static final String LATCHED = "penchancement_latched";
    private static final Map<Player, Boolean> GRAPPLED = new WeakHashMap<>();

    private ShovelRodEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(EnchantedEntityLootEvent.class, ShovelRodEffects::scoopingLoot);
        bus.addListener(PlayerInteractEvent.EntityInteract.class, ShovelRodEffects::bury);
        bus.addListener(LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity().getPersistentData().contains(BURIED) && event.getSource().is(DamageTypeTags.IS_FALL)
                    || event.getEntity().getPersistentData().contains(BURIED) && event.getSource().is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EntityTickEvent.Post.class, ShovelRodEffects::onTick);
        bus.addListener(PlayerInteractEvent.RightClickItem.class, ShovelRodEffects::reel);
        bus.addListener(LivingFallEvent.class, event -> {
            if (event.getEntity() instanceof Player player && GRAPPLED.remove(player) != null) {
                event.setDamageMultiplier(0.0F);
            }
        });
    }

    private static void scoopingLoot(EnchantedEntityLootEvent event) {
        if (event.getEnchantment().is(Enchantments.LOOTING) && event.getAttacker() instanceof LivingEntity attacker) {
            int level = ModEnchantments.SCOOPING.level(attacker);
            if (level > 0) {
                event.setEnchantmentLevel(event.getEnchantmentLevel() + level);
            }
        }
    }

    private static void bury(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        ItemStack shovel = event.getItemStack();
        int scooping = ModEnchantments.SCOOPING.levelOn(shovel);
        if (scooping <= 0 || !(event.getTarget() instanceof Mob mob) || mob.getType().is(Tags.EntityTypes.BOSSES)
                || mob.getPersistentData().contains(BURIED)) {
            return;
        }
        BlockPos below = BlockPos.containing(mob.getX(), mob.getY() - 0.1, mob.getZ());
        BlockState ground = mob.level().getBlockState(below);
        if (!ground.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(mob.level().isClientSide));
        if (!(mob.level() instanceof ServerLevel level)) {
            return;
        }
        mob.getPersistentData().putInt(BURIED, 60 * scooping);
        mob.getPersistentData().putBoolean(BURIED_AI, mob.isNoAi());
        mob.setNoAi(true);
        mob.teleportTo(mob.getX(), below.getY() + 1.0 - mob.getBbHeight() * 0.5, mob.getZ());
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), mob.getX(), below.getY() + 1.0, mob.getZ(), 30, 0.4, 0.1, 0.4, 0.1);
        level.playSound(null, below, ground.getSoundType(level, below, player).getPlaceSound(), SoundSource.BLOCKS, 1.0F, 0.8F);
        shovel.hurtAndBreak(1, player, event.getHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    private static void onTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (entity instanceof Mob mob && mob.getPersistentData().contains(BURIED)) {
            int left = mob.getPersistentData().getInt(BURIED) - 1;
            mob.setDeltaMovement(Vec3.ZERO);
            if (left <= 0) {
                mob.getPersistentData().remove(BURIED);
                mob.setNoAi(mob.getPersistentData().getBoolean(BURIED_AI));
                mob.getPersistentData().remove(BURIED_AI);
                mob.teleportTo(mob.getX(), Math.floor(mob.getY() + mob.getBbHeight()), mob.getZ());
            } else {
                mob.getPersistentData().putInt(BURIED, left);
            }
        }
        if (entity instanceof FishingHook hook && hook.getPlayerOwner() != null && grapple(hook.getPlayerOwner()) > 0) {
            if (hook.getPersistentData().contains(LATCHED)) {
                Vec3 at = Vec3.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, hook.getPersistentData().get(LATCHED)).result().orElse(hook.position());
                hook.setPos(at);
                hook.setDeltaMovement(Vec3.ZERO);
                hook.setNoGravity(true);
            } else if (hook.getHookedIn() == null && !hook.isInWater() && (hook.onGround() || hook.horizontalCollision || hook.verticalCollision)) {
                hook.getPersistentData().put(LATCHED, Vec3.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, hook.position()).getOrThrow());
            }
        }
    }

    private static int grapple(Player player) {
        return Math.max(ModEnchantments.GRAPPLE.levelOn(player.getMainHandItem()), ModEnchantments.GRAPPLE.levelOn(player.getOffhandItem()));
    }

    /** Reeling in: Disarm and Grapple act before the rod pulls as usual. */
    private static void reel(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack rod = event.getItemStack();
        FishingHook hook = player.fishing;
        if (!(rod.getItem() instanceof FishingRodItem) || hook == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        int disarm = ModEnchantments.DISARM.levelOn(rod);
        if (disarm > 0 && hook.getHookedIn() instanceof LivingEntity victim) {
            if (victim instanceof Player other) {
                ItemStack held = other.getMainHandItem();
                if (!held.isEmpty()) {
                    other.getCooldowns().addCooldown(held.getItem(), 100 * disarm);
                }
            } else {
                ItemStack held = victim.getMainHandItem();
                if (!held.isEmpty()) {
                    victim.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                    ItemEntity item = new ItemEntity(level, victim.getX(), victim.getEyeY(), victim.getZ(), held);
                    Vec3 toward = player.position().subtract(victim.position());
                    item.setDeltaMovement(toward.x * 0.1, toward.y * 0.1 + Math.sqrt(toward.length()) * 0.08, toward.z * 0.1);
                    level.addFreshEntity(item);
                    level.playSound(null, victim.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0F, 0.6F);
                }
            }
        }
        int grapple = ModEnchantments.GRAPPLE.levelOn(rod);
        if (grapple > 0) {
            if (hook.getPersistentData().contains(LATCHED)) {
                Vec3 pull = hook.position().subtract(player.position());
                Vec3 velocity = pull.scale(0.16 * (1.0 + 0.25 * (grapple - 1)));
                if (velocity.length() > 3.0) {
                    velocity = velocity.normalize().scale(3.0);
                }
                player.setDeltaMovement(velocity.add(0, 0.35, 0));
                player.hurtMarked = true;
                player.resetFallDistance();
                GRAPPLED.put(player, true);
                level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0F, 0.7F);
            } else if (hook.getHookedIn() instanceof LivingEntity hooked) {
                Vec3 toward = player.position().subtract(hooked.position());
                hooked.setDeltaMovement(hooked.getDeltaMovement().add(toward.scale(0.08 * grapple)));
                hooked.hurtMarked = true;
            }
        }
    }

    /** For the dev tools. */
    public static boolean buried(Entity entity) {
        return entity.getPersistentData().contains(BURIED);
    }

    public static boolean latched(Entity hook) {
        return hook.getPersistentData().contains(LATCHED);
    }
}
