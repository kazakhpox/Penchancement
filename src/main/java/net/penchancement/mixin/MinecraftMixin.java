package net.penchancement.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.penchancement.ModEnchantments;

/** Perception II: creatures within 16 blocks of the player glow, so they show through walls. Client only, the player's own sight. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void penchancement$perception(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        var player = ((Minecraft) (Object) this).player;
        if (player != null && entity != player && entity instanceof LivingEntity && !entity.isInvisible()
                && entity.distanceToSqr(player) <= 16 * 16 && ModEnchantments.PERCEPTION.level(player) >= 2) {
            cir.setReturnValue(true);
        }
    }
}
