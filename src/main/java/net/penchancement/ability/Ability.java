package net.penchancement.ability;

import net.penchancement.ModEnchantments;

/**
 * What a player's client tells the server it did. Movement is the client's own (the server takes the player's position from
 * it), so the server's part is the rest: no fall damage after it, the slam's blow, and Penchant progress for the enchantment
 * used.
 */
public enum Ability {
    STRAFE(ModEnchantments.STRAFE, 0),
    DASH(ModEnchantments.DASH, 0),
    SLIDE(ModEnchantments.SLIDE, 10),
    SLAM(ModEnchantments.SLIDE, 0),
    AIR_JUMP(ModEnchantments.GALE, 0),
    GLIDE(ModEnchantments.GALE, 10),
    BOUNCE(ModEnchantments.BOUNCY, 0),
    CHARGED_JUMP(ModEnchantments.BOUNCY, 0),
    WALL_SLIDE(ModEnchantments.STICKY, 10),
    WALL_JUMP(ModEnchantments.STICKY, 0),
    SURFACE(ModEnchantments.BUOY, 10),
    E_FLOAT(ModEnchantments.E_SPEED, 10),
    DELAY_LAUNCH(ModEnchantments.DELAY, 0),
    METEOR_LAUNCH(ModEnchantments.METEOR, 0),
    THUNDER_LAUNCH(ModEnchantments.THUNDERSTRUCK, 0),
    THUNDER_DASH(ModEnchantments.THUNDERSTRUCK, 0);

    public final ModEnchantments enchantment;
    /** For abilities held over time: ticks between the client's reports (and between progress points). */
    public final int interval;

    Ability(ModEnchantments enchantment, int interval) {
        this.enchantment = enchantment;
        this.interval = interval;
    }
}
