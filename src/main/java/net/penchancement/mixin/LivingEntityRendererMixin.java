package net.penchancement.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.penchancement.ModEnchantments;

/** Veil: another player's name tag doesn't show while a wall stands between them and you. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void penchancement$veil(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        var viewer = Minecraft.getInstance().player;
        if (entity instanceof Player player && viewer != null && player != viewer && !viewer.hasLineOfSight(player)
                && ModEnchantments.VEIL.level(player) > 0) {
            cir.setReturnValue(false);
        }
    }
}
