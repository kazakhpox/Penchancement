package net.penchancement.effect;

import java.util.Map;
import java.util.WeakHashMap;

import archives.tater.penchant.component.EnchantmentProgress;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.penchancement.ModEnchantments;

/**
 * The helmet enchantments.
 * <ul>
 * <li>Perception: night vision, and creatures within 16 blocks (32 at II) show through walls ({@code MinecraftMixin}, client side).</li>
 * <li>Veil: monsters notice you from less far away, and other players can't see your name through walls
 * ({@code LivingEntityRendererMixin}).</li>
 * <li>Assimilation: out of a fight, you eat on your own when hungry, from the off hand first, then the hotbar; and you eat
 * faster.</li>
 * </ul>
 * Perception and Veil count towards their next level once every half minute a monster is near; Assimilation once a meal.
 */
public final class HelmetEffects {
    private static final int PASSIVE_PROGRESS_TICKS = 600;
    private static final Map<Player, Long> LAST_HURT = new WeakHashMap<>();

    private HelmetEffects() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(PlayerTickEvent.Post.class, HelmetEffects::onTick);
        bus.addListener(LivingEvent.LivingVisibilityEvent.class, HelmetEffects::onVisibility);
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start.class, event -> {
            // Assimilation: eating takes 60% of the time (level II: 40%).
            if (event.getEntity() instanceof Player player && event.getItem().getFoodProperties(player) != null) {
                int level = ModEnchantments.ASSIMILATION.level(player);
                if (level > 0) {
                    event.setDuration(Math.max(1, Math.round(event.getDuration() * (level >= 2 ? 0.4F : 0.6F))));
                }
            }
        });
        bus.addListener(LivingDamageEvent.Post.class, event -> {
            if (event.getEntity() instanceof Player player) {
                LAST_HURT.put(player, player.level().getGameTime());
            }
        });
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) {
            return;
        }
        int perception = ModEnchantments.PERCEPTION.level(player);
        if (perception > 0 && player.tickCount % 20 == 0) {
            // Night vision flickers under 10 seconds; it is kept above that.
            MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
            if (current == null || current.getDuration() < 220) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, true));
            }
        }
        int assimilation = ModEnchantments.ASSIMILATION.level(player);
        if (assimilation > 0) {
            assimilate(player, assimilation);
        }
        if (player.tickCount % PASSIVE_PROGRESS_TICKS == 0 && (perception > 0 || ModEnchantments.VEIL.level(player) > 0)
                && !player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(player.blockPosition()).inflate(16),
                mob -> mob instanceof Enemy).isEmpty()) {
            EnchantmentProgress.addToProgress(player.getItemBySlot(EquipmentSlot.HEAD), 1, player);
        }
    }

    /** Veil: monsters see a player wearing it from a fraction of the usual distance. */
    private static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof Player player && event.getLookingEntity() instanceof Enemy) {
            int veil = ModEnchantments.VEIL.level(player);
            if (veil > 0) {
                event.modifyVisibility(veil >= 2 ? 0.35 : 0.6);
            }
        }
    }

    /** Assimilation: eats the food that best fills the player's hunger without waste, if they have not been hurt lately. */
    private static void assimilate(ServerPlayer player, int level) {
        long calm = player.level().getGameTime() - LAST_HURT.getOrDefault(player, Long.MIN_VALUE / 2);
        if (calm < (level >= 2 ? 60 : 120) || !player.getFoodData().needsFood()) {
            return;
        }
        int missing = 20 - player.getFoodData().getFoodLevel();
        int bestSlot = -2;
        int bestNutrition = 0;
        for (int slot = -1; slot < 9; slot++) {
            ItemStack stack = slot < 0 ? player.getOffhandItem() : player.getInventory().getItem(slot);
            FoodProperties food = stack.getFoodProperties(player);
            if (food == null || food.nutrition() > missing || food.nutrition() <= bestNutrition || harmful(food)) {
                continue;
            }
            bestSlot = slot;
            bestNutrition = food.nutrition();
            if (slot < 0) {
                break;
            }
        }
        if (bestSlot == -2) {
            return;
        }
        ItemStack stack = bestSlot < 0 ? player.getOffhandItem() : player.getInventory().getItem(bestSlot);
        ItemStack left = stack.finishUsingItem(player.level(), player);
        if (bestSlot < 0) {
            player.setItemInHand(InteractionHand.OFF_HAND, left);
        } else if (left != stack) {
            if (stack.isEmpty()) {
                player.getInventory().setItem(bestSlot, left);
            } else if (!player.getInventory().add(left)) {
                player.drop(left, false);
            }
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5F, 1.1F);
        EnchantmentProgress.addToProgress(player.getItemBySlot(EquipmentSlot.HEAD), 1, player);
    }

    private static boolean harmful(FoodProperties food) {
        return food.effects().stream().anyMatch(effect -> effect.effect().getEffect().value().getCategory() == MobEffectCategory.HARMFUL);
    }
}
