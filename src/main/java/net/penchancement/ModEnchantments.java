package net.penchancement;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * The mod's enchantments. They are data ({@code data/penchancement/enchantment/}); their effects are code, read here by level:
 * movement in {@code ability}, helmets, weapons and tools in {@code effect}.
 */
public enum ModEnchantments {
    STRAFE(EquipmentSlot.CHEST),
    AMPHIBIOUS(EquipmentSlot.CHEST),
    DASH(EquipmentSlot.LEGS),
    SLIDE(EquipmentSlot.LEGS),
    GALE(EquipmentSlot.LEGS),
    BOUNCY(EquipmentSlot.FEET),
    BUOY(EquipmentSlot.FEET),
    STICKY(EquipmentSlot.FEET),
    PERCEPTION(EquipmentSlot.HEAD),
    VEIL(EquipmentSlot.HEAD),
    ASSIMILATION(EquipmentSlot.HEAD),
    BERSERK(EquipmentSlot.MAINHAND),
    FROSTBITE(EquipmentSlot.MAINHAND),
    BEHEADING(EquipmentSlot.MAINHAND),
    LUMBERJACK(EquipmentSlot.MAINHAND),
    BURROWING(EquipmentSlot.MAINHAND),
    EXTRACTING(EquipmentSlot.MAINHAND),
    APEX(EquipmentSlot.MAINHAND),
    ADRENALINE(EquipmentSlot.CHEST),
    WARDENSPINE(EquipmentSlot.CHEST),
    E_SPEED(EquipmentSlot.FEET),
    MOLTEN(EquipmentSlot.MAINHAND),
    CHAOS(EquipmentSlot.MAINHAND),
    DELAY(EquipmentSlot.MAINHAND),
    PHASING(EquipmentSlot.MAINHAND),
    BRIMSTONE(EquipmentSlot.MAINHAND),
    SCATTER(EquipmentSlot.MAINHAND),
    TORCH(EquipmentSlot.MAINHAND),
    LEECH(EquipmentSlot.MAINHAND),
    WARP(EquipmentSlot.MAINHAND),
    METEOR(EquipmentSlot.MAINHAND),
    THUNDERSTRUCK(EquipmentSlot.MAINHAND),
    SCOOPING(EquipmentSlot.MAINHAND),
    DISARM(EquipmentSlot.MAINHAND),
    GRAPPLE(EquipmentSlot.MAINHAND);

    public final EquipmentSlot slot;
    public final ResourceKey<Enchantment> key;

    ModEnchantments(EquipmentSlot slot) {
        this.slot = slot;
        this.key = ResourceKey.create(Registries.ENCHANTMENT, Penchancement.id(name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** The enchantment's level on what the entity wears in its slot, 0 without it. */
    public int level(LivingEntity entity) {
        return entity.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(key)
                .map(holder -> EnchantmentHelper.getEnchantmentLevel(holder, entity))
                .orElse(0);
    }

    /** The worn item carrying this enchantment, or empty. */
    public ItemStack carrier(LivingEntity entity) {
        ItemStack stack = entity.getItemBySlot(slot);
        return entity.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(key)
                .filter(holder -> stack.getEnchantmentLevel(holder) > 0)
                .map(holder -> stack)
                .orElse(ItemStack.EMPTY);
    }

    /** This enchantment's level on an item, 0 without it (no level or entity needed to find its holder). */
    public int levelOn(ItemStack stack) {
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(key)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }

    public Holder<Enchantment> holder(LivingEntity entity) {
        return entity.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
    }
}
