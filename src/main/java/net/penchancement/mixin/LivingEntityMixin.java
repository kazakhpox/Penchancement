package net.penchancement.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.penchancement.ModEnchantments;

/** Buoy: a player with it on their boots stands on water and lava, as a strider stands on lava, unless sneaking to go under. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void penchancement$buoy(FluidState fluid, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && !player.isShiftKeyDown() && (fluid.is(FluidTags.WATER) || fluid.is(FluidTags.LAVA))
                && ModEnchantments.BUOY.level(player) > 0) {
            cir.setReturnValue(true);
        }
    }
}
