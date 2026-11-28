package net.penchancement.mixin;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.penchancement.effect.CrossbowEffects;

/** Scatter and Torch: what a crossbow loads ({@link CrossbowEffects#ammo}). NeoForge asks per item stack. */
@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileWeaponItemMixin {
    @Inject(method = {"getSupportedHeldProjectiles(Lnet/minecraft/world/item/ItemStack;)Ljava/util/function/Predicate;",
            "getAllSupportedProjectiles(Lnet/minecraft/world/item/ItemStack;)Ljava/util/function/Predicate;"}, at = @At("RETURN"), cancellable = true)
    private void penchancement$ammo(ItemStack weapon, CallbackInfoReturnable<Predicate<ItemStack>> cir) {
        if ((Object) this instanceof CrossbowItem) {
            cir.setReturnValue(CrossbowEffects.ammo(weapon, cir.getReturnValue()));
        }
    }
}
