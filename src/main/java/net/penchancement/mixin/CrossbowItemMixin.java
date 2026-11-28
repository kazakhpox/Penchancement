package net.penchancement.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.penchancement.effect.CrossbowEffects;

/** Brimstone, Scatter and Torch: what a crossbow shoots ({@link CrossbowEffects#projectile}). */
@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {
    @Inject(method = "createProjectile", at = @At("HEAD"), cancellable = true)
    private void penchancement$shot(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean isCrit,
                                    CallbackInfoReturnable<Projectile> cir) {
        Projectile shot = CrossbowEffects.projectile(level, shooter, weapon, ammo);
        if (shot != null) {
            cir.setReturnValue(shot);
        }
    }
}
